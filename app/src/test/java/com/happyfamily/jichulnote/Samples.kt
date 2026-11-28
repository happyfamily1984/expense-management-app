package com.happyfamily.jichulnote

import com.happyfamily.jichulnote.data.Sender
import com.happyfamily.jichulnote.engine.Engine
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/** 테스트·화면 캡처용 예시 데이터 (실제 사용자 데이터 아님) */
object Samples {
    const val SHINHAN = "15447200"; const val KB = "15881688"; const val SAMSUNG = "15888900"; const val BANK = "15778000"
    const val SOLPAY = "com.shcard.smartpay"; const val KBPAY = "com.kbcard.cxh.appcard"; const val TOSS = "viva.republica.toss"

    fun senders() {
        val db = Engine.db
        db.upsertSender(Sender("sms:$SHINHAN", "SMS", "신한카드", "ON", 0, 0, null, false))
        db.upsertSender(Sender("sms:$KB", "SMS", "KB국민카드", "ON", 0, 0, null, false))
        db.upsertSender(Sender("sms:$SAMSUNG", "SMS", "삼성카드", "ON", 0, 0, null, false))
        db.upsertSender(Sender("sms:$BANK", "SMS", "신한은행", "ON", 0, 0, null, false))
        db.upsertSender(Sender("app:$SOLPAY", "APP", "신한 SOL페이", "ON", 0, 0, null, false))
        db.upsertSender(Sender("app:$KBPAY", "APP", "KB Pay", "ON", 0, 0, null, false))
        db.upsertSender(Sender("app:$TOSS", "APP", "토스", "ON", 0, 0, null, false))
    }

    private val md = SimpleDateFormat("MM/dd HH:mm", Locale.KOREA)
    fun at(daysAgo: Int, h: Int, m: Int, s: Int = 0): Long = Calendar.getInstance().apply {
        add(Calendar.DAY_OF_YEAR, -daysAgo); set(Calendar.HOUR_OF_DAY, h); set(Calendar.MINUTE, m); set(Calendar.SECOND, s); set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    fun shinhan(ts: Long, amt: String, shop: String) =
        Engine.Incoming("SMS", SHINHAN, "신한카드", "[Web발신]\n신한카드(1234)승인 홍*동 ${amt}원(일시불)${md.format(ts)} $shop 누적1,234,560원", ts)
    fun kb(ts: Long, amt: String, shop: String) =
        Engine.Incoming("SMS", KB, "KB국민카드", "[Web발신]\nKB국민카드1*2*승인\n홍*동님\n${amt}원 일시불\n${md.format(ts)}\n$shop\n누적812,000원", ts)
    fun samsung(ts: Long, amt: String, shop: String) =
        Engine.Incoming("SMS", SAMSUNG, "삼성카드", "삼성1234승인 홍*동 ${amt}원 일시불 ${md.format(ts)} $shop", ts)
    fun solpay(ts: Long, amt: String, shop: String) = Engine.Incoming("APP", SOLPAY, "신한 SOL페이", "결제 완료\n${amt}원 결제 · $shop", ts)
    fun kbpay(ts: Long, amt: String, shop: String) = Engine.Incoming("APP", KBPAY, "KB Pay", "KB국민카드\n홍*동님 ${amt}원 승인 $shop", ts)
    fun toss(ts: Long, amt: String, who: String) = Engine.Incoming("APP", TOSS, "토스", "토스\n${who}님에게 ${amt}원을 보냈어요", ts)
    fun salary(ts: Long) = Engine.Incoming("APP", TOSS, "토스", "토스뱅크 입금 3,200,000원\n(주)해피컴퍼니 급여", ts)

    fun seedMonth() {
        senders()
        Engine.budget = 2_000_000
        Engine.onboarded = true
        Engine.db.setMRule("app:${SOLPAY}+sms:${SHINHAN}", "", "AUTO")
        val e = Engine
        // 지난달
        listOf(31 to "배달의민족", 33 to "스타벅스강남점", 36 to "이마트역삼점", 40 to "카카오T택시", 44 to "배달의민족", 50 to "올리브영강남").forEachIndexed { i, (d, s) ->
            e.ingest(kb(at(d, 12 + i % 6, 10), listOf("24,000", "6,500", "58,300", "12,800", "31,500", "27,000")[i], s), false)
        }
        // 이번 달
        val shops = listOf("배달의민족", "GS25역삼점", "카카오T택시", "올리브영강남", "메가커피역삼", "이마트역삼점", "배달의민족", "CGV강남", "쿠팡", "배달의민족", "교보문고", "SK에너지역삼", "배달의민족", "다이소역삼")
        val amts = listOf("28,600", "8,900", "14,200", "32,000", "4,500", "64,300", "21,900", "15,000", "39,800", "26,500", "18,000", "70,000", "19,800", "12,000")
        for (d in 27 downTo 1) {
            val k = d % shops.size
            e.ingest(kb(at(d, 11 + d % 9, 7 + d), amts[k], shops[k]), false)
            if (d % 3 == 0) e.ingest(shinhan(at(d, 9, 20, 4), "6,500", "스타벅스강남점"), false)
            if (d % 3 == 0) e.ingest(solpay(at(d, 9, 20, 9), "6,500", "스타벅스"), false)
        }
        e.ingest(toss(at(1, 21, 3), "35,000", "김민수"), false)
        e.ingest(salary(at(3, 9, 0)), false)
        e.ingest(kb(at(0, 8, 12), "8,900", "GS25역삼점"), false)
        e.ingest(shinhan(at(0, 12, 31, 4), "12,500", "스타벅스강남점"), false)
        e.ingest(solpay(at(0, 12, 31, 6), "12,500", "스타벅스"), false)
        // 물어볼 것: 결제대행사, 처음 보는 곳, 새 조합의 같은 결제
        e.ingest(samsung(at(0, 14, 5), "53,500", "(주)케이에스넷"), true)
        e.ingest(kb(at(0, 13, 40, 2), "9,000", "메가커피역삼"), true)
        e.ingest(kbpay(at(0, 13, 40, 5), "9,000", "메가커피"), true)
    }

}
