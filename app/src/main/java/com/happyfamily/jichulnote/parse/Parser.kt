package com.happyfamily.jichulnote.parse

import java.util.Calendar

enum class TxType { OUT, IN, REFUND }

data class Parsed(
    val amount: Long,
    val type: TxType,
    val merchant: String?,
    val method: String?,
    val time: Long?,
    val pg: Boolean,
)

sealed interface ParseResult {
    data class Tx(val p: Parsed) : ParseResult
    /** 결제 문자 같은데 금액 등을 확실히 못 읽음 → 사용자에게 물어봄 */
    data class Unsure(val reason: String) : ParseResult
    /** 인증번호·광고·청구 안내 등 기록하지 않는 문자 */
    data class Ignore(val reason: String) : ParseResult
    data object NotTx : ParseResult
}

/**
 * 카드 승인 문자, 은행 입출금 문자, 은행·카드·페이 앱 알림 문장을 읽어 거래로 바꾼다.
 * 확실하지 않은 부분은 null 로 남기고, 판단은 Engine 이 질문으로 넘긴다.
 */
object Parser {
    private val HEADER = Regex("""\[?\s*(Web발신|웹발신|국외발신|국제발신|해외발신)\s*]?""")
    private val AUTH = Regex("""인증\s*번호|본인\s*확인|OTP|비밀\s*번호|보안\s*코드""")
    private val AD = Regex("""\(광고\)|무료\s*수신\s*거부|수신\s*거부|이벤트\s*참여|쿠폰\s*지급""")
    private val BILL = Regex("""청구\s*(예정)?\s*금액|결제\s*예정|결제일|납부\s*(하실|예정)\s*금액|명세서|이용\s*대금|출금\s*예정|이체\s*예정|예정\s*금액|미납|연체""")
    private val REFUND = Regex("""취소""")
    private val IN_RX = Regex("""입금|받았|받으셨|받음|환급|급여|월급|이자\s*지급""")
    private val OUT_RX = Regex("""승인|결제|출금|이체|사용|보냈|보냄|송금|자동\s*납부|구매|체크카드""")
    private val AMOUNT = Regex("""(\d{1,3}(?:,\d{3})+|\d+)\s*원""")
    private val AMOUNT_NO_WON = Regex("""(출금|입금|이체|송금|결제|승인|지급|금액)\s*:?\s*(\d{1,3}(?:,\d{3})+|\d+)(?!\s*[\d/:])""")
    private val SKIP_BEFORE = listOf("누적", "잔액", "잔고", "한도", "포인트", "가능", "합계", "총액", "적립", "할인", "캐시백", "청구", "결제예정")
    private val BALANCE_TAIL = Regex("""(누적|잔액|잔고|사용\s*가능|이용\s*가능|가능\s*금액|한도|포인트|적립)\s*:?.*$""")
    private val DATE_TIME = Regex("""(\d{1,2})\s*[/.\-]\s*(\d{1,2})\s*(\d{1,2}):(\d{2})""")
    private val DATE_TIME_KR = Regex("""(\d{1,2})\s*월\s*(\d{1,2})\s*일\s*(\d{1,2}):(\d{2})""")
    private val TIME = Regex("""(?<!\d)(\d{1,2}):(\d{2})(?::\d{2})?(?!\d)""")
    private val TIME_TAIL = Regex("""(?<!\d)\d{1,2}:\d{2}(?::\d{2})?\s*(.*)$""")
    private val TO_PERSON = Regex("""([가-힣A-Za-z0-9*()]{2,20}?)\s*님?\s*(?:에게|께)\s""")
    private const val BRANDS =
        "KB국민|국민|신한|삼성|현대|롯데|하나|우리|NH농협|농협|NH|BC|비씨|씨티|IBK기업|IBK|기업|카카오뱅크|케이뱅크|토스뱅크|토스페이|토스|SC제일|수협|광주|전북|경남|부산|대구|iM|DGB|BNK|우체국|새마을|신협|카카오페이|네이버페이|KB"
    private val BRAND_FULL = Regex("""($BRANDS)\s*(체크카드|신용카드|카드|체크|은행|뱅크|페이|Pay)?\s*(\(\s*[\d*]{3,4}\s*\)|[\d*]{3,4})?\s*(승인취소|취소|승인|결제)?""")

    private val PG = listOf(
        "케이에스넷", "ksnet", "나이스페이", "나이스정보통신", "nice", "이니시스", "inicis", "모빌리언스", "토스페이먼츠",
        "다날", "kicc", "한국정보통신", "페이레터", "스마트로", "갤럭시아", "헥토", "세틀뱅크", "kcp", "한국사이버결제",
        "엔에이치엔", "페이코", "payco", "카카오페이", "네이버페이", "nhnkcp", "kg이니시스", "케이지",
    )

    fun normalize(s: String): String =
        s.lowercase()
            .replace("(주)", "").replace("㈜", "").replace("주식회사", "").replace("(유)", "")
            .replace(Regex("""[\s()\[\]{}.,·:;'"\-_/|]"""), "")

    fun isPg(merchant: String?): Boolean {
        if (merchant == null) return false
        val n = normalize(merchant)
        return PG.any { n.contains(it) }
    }

    fun parse(text: String, fallbackTs: Long): ParseResult {
        val raw = text.replace("\r", "").replace(HEADER, " ")
        if (AUTH.containsMatchIn(raw)) return ParseResult.Ignore("인증")
        if (AD.containsMatchIn(raw)) return ParseResult.Ignore("광고")
        if (BILL.containsMatchIn(raw) && !Regex("승인").containsMatchIn(raw)) return ParseResult.Ignore("청구 안내")

        val forType = raw.replace("입출금", "").replace(Regex("""(사용|이용|출금)\s*가능"""), "")
        val type = detectType(forType) ?: return ParseResult.NotTx
        val amount = findAmount(raw)
            ?: return if (Regex("""USD|EUR|JPY|CNY|달러|\$""").containsMatchIn(raw)) ParseResult.Unsure("해외 결제라 원화 금액을 알 수 없어요")
            else ParseResult.Unsure("금액을 읽지 못했어요")
        if (amount <= 0) return ParseResult.Unsure("금액을 읽지 못했어요")

        val merchant = extractMerchant(raw)
        val method = extractMethod(raw)
        val time = extractTime(raw, fallbackTs)
        return ParseResult.Tx(Parsed(amount, type, merchant, method, time, isPg(merchant)))
    }

    private fun detectType(s: String): TxType? {
        if (REFUND.containsMatchIn(s) && Regex("승인|결제|취소").containsMatchIn(s)) return TxType.REFUND
        val i = IN_RX.find(s)?.range?.first ?: Int.MAX_VALUE
        val o = OUT_RX.find(s)?.range?.first ?: Int.MAX_VALUE
        if (i == Int.MAX_VALUE && o == Int.MAX_VALUE) return null
        return if (i < o) TxType.IN else TxType.OUT
    }

    fun findAmount(s: String): Long? {
        for (m in AMOUNT.findAll(s)) {
            val before = s.substring(maxOf(0, m.range.first - 8), m.range.first)
            if (SKIP_BEFORE.any { before.contains(it) }) continue
            val v = m.groupValues[1].replace(",", "").toLongOrNull() ?: continue
            if (v > 0) return v
        }
        for (m in AMOUNT_NO_WON.findAll(s)) {
            val v = m.groupValues[2].replace(",", "").toLongOrNull() ?: continue
            if (v > 0) return v
        }
        return null
    }

    fun extractMethod(s: String): String? {
        val m = BRAND_FULL.findAll(s).firstOrNull { it.groupValues[2].isNotEmpty() || it.groupValues[3].isNotEmpty() || it.groupValues[4].isNotEmpty() }
            ?: return null
        var brand = m.groupValues[1]
        brand = when (brand) {
            "국민", "KB" -> "KB국민"; "농협", "NH" -> "NH농협"; "비씨" -> "BC"; "기업", "IBK" -> "IBK기업"; else -> brand
        }
        val suf = m.groupValues[2]
        val kind = when {
            brand.endsWith("뱅크") || brand.endsWith("페이") -> ""
            suf.contains("체크") -> "체크카드"
            suf.contains("은행") || suf.contains("뱅크") -> "은행"
            suf.contains("페이") || suf.contains("Pay") -> "페이"
            suf.contains("카드") -> "카드"
            m.groupValues[4].isNotEmpty() -> "카드"
            else -> ""
        }
        val digits = m.groupValues[3].filter { it.isDigit() }
        val label = brand + kind
        return if (digits.length == 4) "$label $digits" else label
    }

    fun extractTime(s: String, fallback: Long): Long? {
        val m = DATE_TIME.find(s) ?: DATE_TIME_KR.find(s)
        val cal = Calendar.getInstance().apply { timeInMillis = fallback }
        if (m != null) {
            val (mo, d, h, mi) = m.destructured
            val month = mo.toInt(); val day = d.toInt(); val hour = h.toInt(); val min = mi.toInt()
            if (month !in 1..12 || day !in 1..31 || hour > 23 || min > 59) return null
            val c = Calendar.getInstance().apply {
                timeInMillis = fallback
                set(Calendar.MONTH, month - 1); set(Calendar.DAY_OF_MONTH, day)
                set(Calendar.HOUR_OF_DAY, hour); set(Calendar.MINUTE, min); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            }
            if (c.timeInMillis > fallback + 2L * 86_400_000) c.add(Calendar.YEAR, -1)
            if (kotlin.math.abs(c.timeInMillis - fallback) > 40L * 86_400_000) return null
            return c.timeInMillis
        }
        return null.also { cal.timeInMillis }
    }

    private val STOP = setOf(
        "승인", "취소", "승인취소", "결제", "출금", "입금", "이체", "사용", "완료", "일시불", "할부", "체크", "신용", "해외", "국내",
        "원", "금액", "잔액", "누적", "님", "고객님", "카드", "체크카드", "신용카드", "결제완료", "승인완료", "알림", "내역", "거래",
        "보냈어요", "받았어요", "입금되었습니다", "출금되었습니다", "보냄", "받음", "송금", "자동이체", "이용", "안내",
    )

    fun clean(seg: String): String {
        var s = seg
        s = s.replace(BALANCE_TAIL, " ")
        s = s.replace(BRAND_FULL) { m ->
            if (m.groupValues[2].isNotEmpty() || m.groupValues[3].isNotEmpty() || m.groupValues[4].isNotEmpty()) " " else m.value
        }
        s = s.replace(Regex("""\d{2,6}-[\d*]{2,8}-[\d*]{2,8}"""), " ")
        s = s.replace(DATE_TIME, " ").replace(DATE_TIME_KR, " ")
        s = s.replace(Regex("""\d{1,2}\s*[/.]\s*\d{1,2}(?!\d)"""), " ")
        s = s.replace(TIME, " ")
        s = s.replace(Regex("""(\d{1,3}(?:,\d{3})+|\d+)\s*원(을|이|가)?"""), " ")
        s = s.replace(Regex("""\(?\s*(일시불|할부|\d+\s*개월)\s*\)?"""), " ")
        s = s.replace(Regex("""[가-힣A-Za-z]\*[가-힣A-Za-z*]*\s*님?"""), " ")
        s = s.replace(Regex("""(?<![가-힣])[가-힣]{2,4}님"""), " ")
        s = s.replace(Regex("""[|:·•→>]"""), " ")
        s = s.replace(Regex("""(?<![가-힣A-Za-z])[\d,]+(?![가-힣A-Za-z])"""), " ")
        val words = s.split(Regex("""\s+""")).filter { it.isNotBlank() && it !in STOP }
        var out = words.joinToString(" ").trim().trim('[', ']', '-', ',', '.', ' ')
        // 짝이 맞지 않는 괄호만 떼어낸다 → "(주)케이에스넷" 은 그대로
        while (out.startsWith("(") && out.count { it == '(' } > out.count { it == ')' }) out = out.drop(1).trim()
        while (out.endsWith(")") && out.count { it == ')' } > out.count { it == '(' }) out = out.dropLast(1).trim()
        while (out.startsWith(")")) out = out.drop(1).trim()
        while (out.endsWith("(")) out = out.dropLast(1).trim()
        return out
    }

    private fun valid(c: String): Boolean =
        c.length >= 2 && Regex("""[가-힣A-Za-z]""").containsMatchIn(c) && c !in STOP

    fun extractMerchant(text: String): String? {
        val lines = text.split('\n').map { it.trim() }.filter { it.isNotEmpty() }
        TO_PERSON.find(text)?.let { m ->
            val n = m.groupValues[1].trim()
            if (valid(n)) return n
        }
        // 1) 시간 뒤에 같은 줄로 붙은 가게 이름
        for ((idx, line) in lines.withIndex()) {
            val tm = TIME_TAIL.find(line) ?: continue
            val tail = clean(tm.groupValues[1])
            if (valid(tail)) return tail
            // 2) 시간으로 끝나는 줄이면 다음 줄들에서 찾기
            for (j in idx + 1 until lines.size) {
                val c = clean(lines[j])
                if (valid(c)) return c
            }
        }
        // 3) 남는 조각 중 마지막 것
        val cands = lines.map { clean(it) }.filter { valid(it) }
        return cands.lastOrNull()
    }
}
