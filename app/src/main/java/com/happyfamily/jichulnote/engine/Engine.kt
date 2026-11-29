package com.happyfamily.jichulnote.engine

import android.content.Context
import android.content.SharedPreferences
import com.happyfamily.jichulnote.capture.Notifier
import com.happyfamily.jichulnote.data.Db
import com.happyfamily.jichulnote.data.MRule
import com.happyfamily.jichulnote.data.Raw
import com.happyfamily.jichulnote.data.Rule
import com.happyfamily.jichulnote.data.Sender
import com.happyfamily.jichulnote.data.Tx
import com.happyfamily.jichulnote.parse.Categories
import com.happyfamily.jichulnote.parse.ParseResult
import com.happyfamily.jichulnote.parse.Parsed
import com.happyfamily.jichulnote.parse.Parser
import com.happyfamily.jichulnote.parse.TxType

/** 물어볼 것 */
sealed interface Q {
    val key: String
    data class Cat(val tx: Tx, val raw: Raw?, val sameCount: Int) : Q { override val key get() = "c${tx.id}" }
    data class Merge(val tx: Tx, val target: Tx, val items: List<Pair<Tx, List<Raw>>>, val combo: String, val comboLabel: String) : Q {
        override val key get() = "m${tx.id}"
    }
    data class RawQ(val raw: Raw) : Q { override val key get() = "r${raw.id}" }
    data class SenderQ(val s: Sender) : Q { override val key get() = "s${s.key}" }
}

data class SplitUndo(val original: Tx, val newTxId: Long, val movedRaws: List<Long>)

object Engine {
    lateinit var app: Context
    val db: Db get() = Db.get(app)
    val prefs: SharedPreferences get() = app.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var windowMin: Int
        get() = prefs.getInt("window", 3)
        set(v) { prefs.edit().putInt("window", v).apply(); Db.bump() }
    var budget: Long
        get() = prefs.getLong("budget", 0)
        set(v) { prefs.edit().putLong("budget", v).apply(); Db.bump() }
    /** 전체판으로 업데이트하면 문자 불러오기부터 다시 하도록 키를 나눈다 */
    private val onboardKey get() = if (com.happyfamily.jichulnote.BuildConfig.FULL) "onboarded_full" else "onboarded"
    val full get() = com.happyfamily.jichulnote.BuildConfig.FULL
    var onboarded: Boolean
        get() = prefs.getBoolean(onboardKey, false)
        set(v) { prefs.edit().putBoolean(onboardKey, v).apply(); Db.bump() }

    val KNOWN_APPS = mapOf(
        "com.kakaobank.channel" to "카카오뱅크", "viva.republica.toss" to "토스", "com.kbstar.kbbank" to "KB스타뱅킹",
        "com.shinhan.sbanking" to "신한 SOL뱅크", "com.shcard.smartpay" to "신한 SOL페이", "com.kbcard.cxh.appcard" to "KB Pay",
        "com.hyundaicard.appcard" to "현대카드", "kr.co.samsungcard.mpocket" to "삼성카드", "com.wooribank.smart.npib" to "우리WON뱅킹",
        "com.wooricard.smartapp" to "우리WON카드", "nh.smart.banking" to "NH스마트뱅킹", "nh.smart.nhallonepay" to "NH pay",
        "com.hanabank.ebk.channel.android.hananbank" to "하나원큐", "com.hanaskcard.paycla" to "하나Pay", "com.kakaopay.app" to "카카오페이",
        "com.naverfin.payapp" to "네이버페이", "com.ibk.android.ionebank" to "IBK i-ONE뱅크", "com.lcacApp" to "롯데카드",
        "com.kbankwith.smartbank" to "케이뱅크", "com.epost.psf.sdsi" to "우체국뱅킹", "com.knb.psb" to "경남은행", "kr.co.busanbank.mbp" to "부산은행",
    )
    val SMS_APPS = setOf("com.samsung.android.messaging", "com.google.android.apps.messaging", "com.android.mms", "com.android.messaging")

    data class Incoming(val kind: String, val sender: String, val senderName: String?, val body: String, val ts: Long)

    private fun hashOf(i: Incoming) =
        if (i.kind == "SMS") "S|${i.sender}|${i.ts / 1000}|${i.body.hashCode()}"
        else "A|${i.sender}|${i.body.hashCode()}|${i.ts / 600_000}"

    fun normalizeNumber(n: String): String {
        var s = n.filter { it.isDigit() || it == '+' }
        if (s.startsWith("+82")) s = "0" + s.removePrefix("+82")
        return s.ifEmpty { n }
    }

    fun isPersonal(num: String) = Regex("""^01[016789]\d{7,8}$""").matches(num)

    fun sourceLabel(sourceKey: String): String {
        val (kind, id) = sourceKey.split(":", limit = 2).let { it[0] to it.getOrElse(1) { "" } }
        val s = db.sender(sourceKey)
        return if (kind == "sms") "${s?.label ?: id} 문자" else "${s?.label ?: KNOWN_APPS[id] ?: id} 알림"
    }

    fun comboOf(keys: List<String>) = keys.sorted().joinToString("+")
    fun comboLabel(combo: String) = combo.split("+").sortedBy { if (it.startsWith("sms")) 0 else 1 }.joinToString(" + ") { sourceLabel(it) }

    // ------------------------------------------------------------------ 수집
    @Synchronized
    fun ingest(i: Incoming, live: Boolean): Long? {
        val key = "${i.kind.lowercase()}:${i.sender}"
        val s = db.sender(key)
        val parsed = Parser.parse(i.body, i.ts)
        val txLike = parsed is ParseResult.Tx || parsed is ParseResult.Unsure

        if (s == null || s.state != "ON") {
            if (!txLike || s?.state == "OFF") return null
            if (i.kind == "APP" && s == null && KNOWN_APPS.containsKey(i.sender)) {
                db.upsertSender(Sender(key, "APP", i.senderName ?: KNOWN_APPS[i.sender], "ON", 1, 1, i.body, false))
                return ingest(i, live)
            }
            db.insertRaw(i.kind, i.sender, i.senderName, i.body, i.ts, hashOf(i), "HOLD") ?: return null
            val newly = s == null || !s.asked
            db.upsertSender(
                Sender(key, i.kind, s?.label ?: i.senderName ?: Brand.labelFrom(i.body), "UNSURE", (s?.total ?: 0) + 1, (s?.hits ?: 0) + 1, i.body, true)
            )
            Db.bump()
            if (live && newly) db.sender(key)?.let { Notifier.ask(app, Q.SenderQ(it)) }
            return null
        }

        val rawId = db.insertRaw(i.kind, i.sender, i.senderName, i.body, i.ts, hashOf(i), "NEW") ?: return null
        db.upsertSender(s.copy(total = s.total + 1, hits = s.hits + if (txLike) 1 else 0, sample = if (txLike) i.body else s.sample))
        val result = when (parsed) {
            is ParseResult.Ignore -> { db.setRaw(rawId, null, "SKIP", parsed.reason); null }
            ParseResult.NotTx -> { db.setRaw(rawId, null, "SKIP", "결제 아님"); null }
            is ParseResult.Unsure -> {
                db.setRaw(rawId, null, "UNSURE", parsed.reason)
                if (live) db.raw(rawId)?.let { Notifier.ask(app, Q.RawQ(it)) }
                null
            }
            is ParseResult.Tx -> createTx(rawId, i, parsed.p, live)
        }
        Db.bump()
        return result
    }

    private fun createTx(rawId: Long, i: Incoming, p: Parsed, live: Boolean): Long {
        val ts = p.time?.let { if (kotlin.math.abs(it - i.ts) < 10 * 60_000) i.ts else it } ?: i.ts
        val transfer = p.type == TxType.OUT && Regex("""이체|송금|보냈|보냄""").containsMatchIn(i.body) && !Regex("승인").containsMatchIn(i.body)
        val c = categorize(p.merchant, p.amount, p.type, p.pg, transfer)
        val t = Tx(
            0, ts, p.amount, p.type.name, c.name ?: p.merchant, c.category, p.method ?: db.sender("${i.kind.lowercase()}:${i.sender}")?.label ?: i.senderName,
            null, c.status, c.reason, c.suggest, "NONE", null, false, p.pg,
        )
        val id = db.insertTx(t)
        db.setRaw(rawId, id, "TX")
        val merged = checkMerge(id, rawId)
        val now = db.txById(merged)
        if (live && now != null) {
            if (now.mergeWith != null) questionFor(now)?.let { Notifier.ask(app, it) }
            else if (now.status == "ASK") questionFor(now)?.let { Notifier.ask(app, it) }
        }
        return merged
    }

    data class Cat(val category: String?, val status: String, val reason: String?, val suggest: String?, val name: String? = null)

    private fun ruleFor(merchant: String, amount: Long, mode: String): Rule? {
        val n = Parser.normalize(merchant)
        return db.rules().filter { it.mode == mode && n.contains(it.keyword) && (it.minAmt < 0 || amount >= it.minAmt) && (it.maxAmt < 0 || amount <= it.maxAmt) }
            .maxByOrNull { it.keyword.length * 10 + if (it.minAmt >= 0) 1 else 0 }
    }

    private fun eun(w: String): String { val c = w.lastOrNull { it.isLetterOrDigit() } ?: return w + "은(는)"
        return if (c in '가'..'힣') w + (if ((c - '가') % 28 != 0) "은" else "는") else w + "은(는)" }

    fun categorize(merchant: String?, amount: Long, type: TxType, pg: Boolean, transfer: Boolean): Cat {
        if (type != TxType.OUT) return Cat(Categories.guess(merchant, type), "OK", null, null)
        if (merchant == null) return Cat(null, "ASK", "문자에 가게 이름이 없어요. 어디서 쓴 건가요?", null)
        if (pg) {
            val sug = ruleFor(merchant, amount, "SUGGEST")
            return Cat(null, "ASK", "${eun("'$merchant'")} 결제대행사라 어디서 쓴 건지 알 수 없어요. 무엇인가요?", sug?.category)
        }
        ruleFor(merchant, amount, "APPLY")?.let { db.hitRule(it.id); return Cat(it.category, "OK", null, null, it.merchant) }
        Categories.guess(merchant, type)?.let { return Cat(it, "OK", null, null) }
        return if (transfer) Cat(null, "ASK", "'$merchant'님께 보낸 돈은 어떤 지출인가요?", "이체")
        else Cat(null, "ASK", "${eun("'$merchant'")} 처음 보는 곳이에요. 어떤 지출인가요?", null)
    }

    // ------------------------------------------------------------------ 합치기
    private fun checkMerge(txId: Long, rawId: Long): Long {
        val t = db.txById(txId) ?: return txId
        val raw = db.raw(rawId) ?: return txId
        val win = windowMin * 60_000L
        val near = db.nearTx(t.type, t.amount, t.ts - win, t.ts + win, t.id)
        if (near.isEmpty()) return txId
        val withKeys = near.map { it to db.rawsOfTx(it.id).map { r -> r.sourceKey } }
        val cand = withKeys.sortedWith(compareBy({ raw.sourceKey in it.second }, { kotlin.math.abs(it.first.ts - t.ts) })).first()
        val combo = comboOf(cand.second + raw.sourceKey)
        val rule = db.mrule(combo)
        return if (rule?.mode == "AUTO") {
            db.hitMRule(combo)
            merge(t, cand.first, "AUTO")
        } else {
            db.updateTx(t.copy(mergeWith = cand.first.id))
            txId
        }
    }

    /** src 를 target 으로 합친다. 반환: target id */
    fun merge(src: Tx, target: Tx, how: String): Long {
        db.moveRaws(src.id, target.id)
        val useSrcMerchant = (target.merchant == null || (target.pg && !src.pg)) && src.merchant != null
        val merchant = if (useSrcMerchant) src.merchant else target.merchant
        var category = target.category; var status = target.status; var reason = target.askReason; var suggest = target.suggest
        if (target.status == "ASK" && src.status == "OK" && src.category != null) { category = src.category; status = "OK"; reason = null; suggest = null }
        else if (target.status == "ASK" && useSrcMerchant) {
            val c = categorize(merchant, target.amount, TxType.valueOf(target.type), src.pg, false)
            category = c.category; status = c.status; reason = c.reason; suggest = c.suggest
        }
        val state = if (how == "MANUAL" || target.mergeState == "MANUAL") "MANUAL" else "AUTO"
        db.updateTx(
            target.copy(
                ts = minOf(target.ts, src.ts), merchant = merchant, method = target.method ?: src.method, category = category, status = status,
                askReason = reason, suggest = suggest, pg = if (useSrcMerchant) src.pg else target.pg, mergeState = state,
                memo = listOfNotNull(target.memo, src.memo).joinToString(" ").ifBlank { null },
            )
        )
        db.deleteTx(src.id)
        db.clearMergeWith(src.id)
        return target.id
    }

    fun answerMerge(srcId: Long, doMerge: Boolean, remember: String?) = db.tx {
        val src = db.txById(srcId) ?: return@tx
        val target = src.mergeWith?.let { db.txById(it) }
        if (target == null) { db.updateTx(src.copy(mergeWith = null)); return@tx }
        val combo = comboOf(db.rawsOfTx(target.id).map { it.sourceKey } + db.rawsOfTx(src.id).map { it.sourceKey })
        if (doMerge) merge(src, target, "MANUAL") else db.updateTx(src.copy(mergeWith = null))
        if (remember != null) db.setMRule(combo, comboLabel(combo), remember)
        Db.bump()
    }

    /** 같은 묶음에서 체크한 것만 합치고 나머지는 따로 둔다 */
    fun answerMergeGroup(targetId: Long, mergeIds: Set<Long>, allIds: List<Long>, remember: String?) = db.tx {
        val target = db.txById(targetId) ?: return@tx
        for (id in allIds) {
            val t = db.txById(id) ?: continue
            if (id in mergeIds) merge(t, db.txById(targetId) ?: target, "MANUAL") else db.updateTx(t.copy(mergeWith = null))
        }
        if (remember != null) {
            val combo = comboOf(db.rawsOfTx(targetId).map { it.sourceKey })
            if (combo.contains("+")) db.setMRule(combo, comboLabel(combo), remember)
        }
        Db.bump()
    }

    /** 처음 불러오기에서 같은 조합 묶음 전체 처리 */
    fun answerCombo(combo: String, doMerge: Boolean, always: Boolean) = db.tx {
        for (q in mergeQuestions().filter { it.combo == combo }) {
            val ids = q.items.map { it.first.id }.filter { it != q.target.id }
            if (doMerge) answerMergeGroup(q.target.id, ids.toSet(), ids, null)
            else ids.forEach { id -> db.txById(id)?.let { db.updateTx(it.copy(mergeWith = null)) } }
        }
        db.setMRule(combo, comboLabel(combo), if (doMerge && always) "AUTO" else "ASK")
        Db.bump()
    }

    fun proposeSplit(txId: Long): Pair<List<Raw>, Set<Long>> {
        val raws = db.rawsOfTx(txId)
        if (raws.size <= 2) return raws to raws.drop(1).map { it.id }.toSet()
        var best = 1; var gap = -1L
        for (k in 1 until raws.size) { val g = raws[k].ts - raws[k - 1].ts; if (g > gap) { gap = g; best = k } }
        return raws to raws.drop(best).map { it.id }.toSet()
    }

    fun split(txId: Long, groupB: Set<Long>): SplitUndo? = db.tx {
        val t = db.txById(txId) ?: return@tx null
        val raws = db.rawsOfTx(txId)
        val b = raws.filter { it.id in groupB }
        if (b.isEmpty() || b.size == raws.size) return@tx null
        val main = b.firstOrNull { (Parser.parse(it.body, it.ts) as? ParseResult.Tx)?.p?.merchant != null } ?: b.first()
        val p = (Parser.parse(main.body, main.ts) as? ParseResult.Tx)?.p
        val newId = db.insertTx(
            t.copy(id = 0, ts = main.ts, merchant = p?.merchant ?: t.merchant, method = p?.method ?: t.method, mergeState = "SPLIT", mergeWith = null)
        )
        b.forEach { db.moveRaw(it.id, newId) }
        db.updateTx(t.copy(mergeState = "SPLIT"))
        Db.bump()
        SplitUndo(t, newId, b.map { it.id })
    }

    fun undoSplit(u: SplitUndo) = db.tx {
        u.movedRaws.forEach { db.moveRaw(it, u.original.id) }
        db.deleteTx(u.newTxId)
        db.updateTx(u.original)
        Db.bump()
    }

    // ------------------------------------------------------------------ 분류 답변·수정
    fun answerCategory(txId: Long, category: String, realName: String?, remember: Boolean) = db.tx {
        val t = db.txById(txId) ?: return@tx
        val name = realName?.trim()?.takeIf { it.isNotEmpty() }
        if (t.pg) {
            db.updateTx(t.copy(category = category, status = "OK", askReason = null, merchant = name ?: t.merchant,
                memo = if (name != null) listOfNotNull(t.memo, "결제대행: ${t.merchant}").joinToString(" ") else t.memo))
            if (remember && t.merchant != null) {
                val lo = t.amount / 10_000 * 10_000
                val band = if (lo == 0L) "1만원 미만" else "${lo / 10_000}만원대"
                db.addRule(Parser.normalize(t.merchant), "“${t.merchant} $band” → $category", lo, lo + 9_999, category, name, "SUGGEST", "ASK")
            }
        } else {
            val key = t.merchant?.let { Parser.normalize(it) } ?: ""
            val targets = if (key.isEmpty()) listOf(t) else db.askTx().filter { !it.pg && it.merchant != null && Parser.normalize(it.merchant) == key } + t
            targets.distinctBy { it.id }.forEach {
                db.updateTx(it.copy(category = category, status = "OK", askReason = null, merchant = name ?: it.merchant))
            }
            if (remember && key.isNotEmpty()) {
                val transfer = t.suggest == "이체"
                db.addRule(key, "“${t.merchant}${if (transfer) " 이체" else ""}” → $category", -1, -1, category, name, "APPLY", "ASK")
            }
        }
        Db.bump()
    }

    /** 내역에서 분류를 직접 고침 → 규칙으로 기록. 반환: 만든 규칙 id(취소용) */
    fun editCategory(txId: Long, category: String): Long? = db.tx {
        val t = db.txById(txId) ?: return@tx null
        db.updateTx(t.copy(category = category, status = "OK", askReason = null))
        val r = if (t.isOut && t.merchant != null && !t.pg)
            db.addRule(Parser.normalize(t.merchant), "“${t.merchant}” → $category", -1, -1, category, null, "APPLY", "EDIT") else null
        Db.bump(); r
    }

    fun updateTx(t: Tx) { db.updateTx(t); Db.bump() }

    /** 같은 이름으로 기록된 내역과 그 이름을 쓰는 규칙(내가 알려준 답)을 함께 고친다. 반환: 바뀐 내역 수 */
    fun renameMerchantAll(old: String, new: String): Int = db.tx {
        val n = db.countMerchant(old)
        db.renameMerchantAll(old, new)
        db.rules().filter { it.merchant == old || it.label.contains(old) }.forEach {
            db.setRuleMerchant(it.id, if (it.merchant == old) new else it.merchant, it.label.replace(old, new))
        }
        Db.bump(); n
    }

    /** 문자·알림에 원래 온 가게 이름 */
    fun originalName(txId: Long): String? =
        db.rawsOfTx(txId).firstNotNullOfOrNull { (Parser.parse(it.body, it.ts) as? ParseResult.Tx)?.p?.merchant }

    fun restoreName(txId: Long) { val t = db.txById(txId) ?: return; originalName(txId)?.let { db.updateTx(t.copy(merchant = it)); Db.bump() } }

    /** 내가 붙인 이름을 지우고, 그 이름의 내역은 각자 문자에 온 이름으로 되돌린다. 규칙에서도 이름을 지운다. */
    fun restoreNames(name: String): Int = db.tx {
        val list = db.allTx().filter { it.merchant == name }
        list.forEach { t -> originalName(t.id)?.let { o -> db.updateTx(t.copy(merchant = o)) } }
        db.rules().filter { it.merchant == name }.forEach { db.setRuleMerchant(it.id, null, it.label) }
        Db.bump(); list.size
    }

    fun clearRuleName(r: Rule): Int = r.merchant?.let { restoreNames(it) } ?: 0

    /** 이름이 같은 다른 내역 수 + 이 이름을 쓰는 규칙 수 */
    fun renameScope(name: String): Pair<Int, Int> =
        db.countMerchant(name) to db.rules().count { it.merchant == name || it.label.contains(name) }

    fun renameRule(r: Rule, newName: String) = db.tx {
        val nn = newName.trim()
        if (nn.isEmpty()) return@tx
        val old = r.merchant ?: r.label.substringAfter("“").substringBefore("”").removeSuffix(" 이체")
        if (r.merchant != null || db.countMerchant(old) > 0) renameMerchantAll(old, nn)
        val cur = db.rules().firstOrNull { it.id == r.id } ?: return@tx
        db.setRuleMerchant(r.id, nn, cur.label)
        Db.bump()
    }

    /** 이 기록이 어디서 와서 어떤 답(규칙) 때문에 이렇게 기록됐는지 */
    data class Why(val sources: List<String>, val rule: Rule?, val how: String, val original: String? = null)

    fun explain(t: Tx): Why {
        val raws = db.rawsOfTx(t.id)
        val sources = raws.map { r -> sourceLabel(r.sourceKey) + if (r.kind == "SMS") " · ${r.sender}" else "" }.distinct()
        if (t.manual) return Why(sources.ifEmpty { listOf("직접 입력") }, null, "직접 입력한 기록이에요")
        val names = (raws.mapNotNull { (Parser.parse(it.body, it.ts) as? ParseResult.Tx)?.p?.merchant } + listOfNotNull(t.merchant)).map { Parser.normalize(it) }
        val rules = db.rules()
        val rule = rules.firstOrNull { it.merchant != null && it.merchant == t.merchant }
            ?: rules.filter { r -> names.any { it.contains(r.keyword) } && (r.category == t.category || r.mode == "SUGGEST") }.maxByOrNull { it.keyword.length }
        val how = when {
            t.status == "ASK" -> "분류를 아직 정하지 않았어요"
            rule != null -> SimpleDateFormatHolder.md.format(rule.createdAt) + (if (rule.origin == "EDIT") " 내가 고친 규칙" else " 질문에 답한 규칙")
            t.category != null && Categories.guess(raws.firstNotNullOfOrNull { (Parser.parse(it.body, it.ts) as? ParseResult.Tx)?.p?.merchant }, TxType.valueOf(t.type)) == t.category -> "가게 이름으로 자동 분류했어요"
            else -> "직접 고친 분류예요"
        }
        return Why(sources, rule, how, originalName(t.id))
    }

    /** 결제대행사 질문에 전에 답한 가게 이름 (다음 질문에 미리 채움) */
    fun suggestName(t: Tx): String? = t.merchant?.let { m -> ruleFor(m, t.amount, "SUGGEST")?.merchant }
    fun deleteTx(t: Tx): List<Raw> = db.tx {
        val raws = db.rawsOfTx(t.id)
        raws.forEach { db.setRaw(it.id, null, "DELETED") }
        db.deleteTx(t.id); db.clearMergeWith(t.id); Db.bump(); raws
    }
    fun restoreTx(t: Tx, raws: List<Raw>) = db.tx {
        db.insertTxWithId(t); raws.forEach { db.setRaw(it.id, t.id, "TX") }; Db.bump()
    }

    fun addManual(ts: Long, amount: Long, type: String, merchant: String?, category: String?, memo: String?, fromRaw: Long?): Long {
        val id = db.insertTx(Tx(0, ts, amount, type, merchant, category, "직접 입력", memo, "OK", null, null, "NONE", null, true, false))
        if (fromRaw != null) db.setRaw(fromRaw, id, "TX")
        Db.bump(); return id
    }

    fun dismissRaw(rawId: Long) { db.setRaw(rawId, null, "SKIP", "결제 아님(내가 확인)"); Db.bump() }

    fun answerSender(key: String, accept: Boolean) {
        val s = db.sender(key) ?: return
        val (kind, id) = key.split(":", limit = 2)
        db.setSenderState(key, if (accept) "ON" else "OFF")
        val held = db.rawsOfSender(kind.uppercase(), id, "HOLD")
        held.forEach { db.setRaw(it.id, null, "DELETED") }
        if (accept) held.forEach { ingestAgain(it, s) }
        Db.bump()
    }

    private fun ingestAgain(r: Raw, s: Sender) {
        Db.get(app).writableDatabase.delete("raw", "id=?", arrayOf("${r.id}"))
        ingest(Incoming(r.kind, r.sender, r.senderName ?: s.label, r.body, r.ts), live = false)
    }

    fun setSender(key: String, on: Boolean) { db.setSenderState(key, if (on) "ON" else "OFF"); Db.bump() }

    fun addSmsSender(number: String, label: String?) {
        val n = normalizeNumber(number)
        db.upsertSender(Sender("sms:$n", "SMS", label?.ifBlank { null } ?: n, "ON", 0, 0, null, false)); Db.bump()
    }

    // ------------------------------------------------------------------ 질문 목록
    fun questionFor(t: Tx): Q? {
        if (t.mergeWith != null) {
            val target = db.txById(t.mergeWith) ?: return null
            return mergeQuestions().firstOrNull { it.target.id == target.id }
        }
        if (t.status == "ASK") return Q.Cat(t, db.rawsOfTx(t.id).firstOrNull(), 1)
        return null
    }

    fun mergeQuestions(): List<Q.Merge> {
        val pending = db.pendingMerges()
        return pending.groupBy { it.mergeWith!! }.mapNotNull { (targetId, srcs) ->
            val target = db.txById(targetId) ?: return@mapNotNull null
            val items = (listOf(target) + srcs.sortedBy { it.ts }).map { it to db.rawsOfTx(it.id) }
            val combo = comboOf(items.flatMap { it.second.map { r -> r.sourceKey } })
            Q.Merge(srcs.first(), target, items, combo, comboLabel(combo))
        }.sortedByDescending { it.target.ts }
    }

    fun questions(): List<Q> {
        val out = mutableListOf<Q>()
        out += mergeQuestions()
        val asks = db.askTx()
        val grouped = asks.groupBy { if (it.pg || it.merchant == null) "#${it.id}" else Parser.normalize(it.merchant) }
        grouped.values.sortedByDescending { g -> g.maxOf { it.ts } }.forEach { g ->
            val t = g.maxBy { it.ts }
            out += Q.Cat(t, db.rawsOfTx(t.id).firstOrNull(), g.size)
        }
        db.rawsByState("UNSURE").forEach { out += Q.RawQ(it) }
        db.askSenders().forEach { out += Q.SenderQ(it) }
        return out
    }

    fun questionCount(): Int = questions().size

    fun rules(): List<Rule> = db.rules()
    fun mrules(): List<MRule> = db.mrules()
}

object Brand {
    private val NAMES = listOf(
        "KB국민카드", "국민카드", "신한카드", "삼성카드", "현대카드", "롯데카드", "하나카드", "우리카드", "NH농협카드", "농협카드", "BC카드", "비씨카드",
        "씨티카드", "IBK", "카카오뱅크", "케이뱅크", "토스뱅크", "신한은행", "국민은행", "우리은행", "하나은행", "농협", "기업은행", "SC제일", "우체국",
        "새마을금고", "신협", "수협", "카카오페이", "네이버페이", "토스",
    )
    fun labelFrom(body: String): String? = NAMES.firstOrNull { body.contains(it) }?.let { if (it == "국민카드") "KB국민카드" else it }
}

private object SimpleDateFormatHolder { val md = java.text.SimpleDateFormat("M/d", java.util.Locale.KOREA) }
