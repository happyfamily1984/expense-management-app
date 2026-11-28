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
}
