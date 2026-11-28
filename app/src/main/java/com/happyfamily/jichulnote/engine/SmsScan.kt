package com.happyfamily.jichulnote.engine

import android.content.Context
import android.provider.Telephony
import com.happyfamily.jichulnote.data.Db
import com.happyfamily.jichulnote.data.Sender
import com.happyfamily.jichulnote.parse.ParseResult
import com.happyfamily.jichulnote.parse.Parser

/** 처음 시작할 때 받은 문자를 크게 훑고(1단계), 확정한 번호만 자세히 읽는다(3단계). */
object SmsScan {
    data class Msg(val addr: String, val body: String, val ts: Long)
    data class Progress(val done: Int, val total: Int, val senders: Int, val txLike: Int, val noise: Int, val firstTs: Long?)
    data class Stat(val num: String, var total: Int = 0, var tx: Int = 0, var noise: Int = 0, var sample: String? = null, val labels: MutableMap<String, Int> = mutableMapOf())

    fun readInbox(ctx: Context, onCount: (Int) -> Unit, each: (Int, Msg) -> Unit) {
        ctx.contentResolver.query(
            Telephony.Sms.Inbox.CONTENT_URI, arrayOf(Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE),
            null, null, "${Telephony.Sms.DATE} ASC",
        )?.use { c ->
            onCount(c.count)
            var k = 0
            while (c.moveToNext()) {
                val addr = c.getString(0) ?: continue
                val body = c.getString(1) ?: continue
                each(k++, Msg(Engine.normalizeNumber(addr), body, c.getLong(2)))
            }
        }
    }

    /** 1단계: 번호별 통계 → 번호 판단(ON 지출로 보임 / UNSURE 애매함 / OFF 제외) */
    fun survey(ctx: Context, progress: (Progress) -> Unit) {
        val stats = HashMap<String, Stat>()
        var total = 0; var txLike = 0; var noise = 0; var first: Long? = null
        readInbox(ctx, { total = it }) { k, m ->
            if (first == null) first = m.ts
            val st = stats.getOrPut(m.addr) { Stat(m.addr) }
            st.total++
            when (val r = Parser.parse(m.body, m.ts)) {
                is ParseResult.Tx, is ParseResult.Unsure -> {
                    st.tx++; txLike++; st.sample = m.body
                    Brand.labelFrom(m.body)?.let { st.labels[it] = (st.labels[it] ?: 0) + 1 }
                    if (r is ParseResult.Tx && r.p.method != null) st.labels[r.p.method.substringBefore(' ')] = (st.labels[r.p.method.substringBefore(' ')] ?: 0) + 1
                }
                is ParseResult.Ignore -> { noise++ }
                ParseResult.NotTx -> Unit
            }
            if (k % 200 == 0) progress(Progress(k, total, stats.count { it.value.tx > 0 }, txLike, noise, first))
        }
        val db = Engine.db
        db.tx {
            for (st in stats.values) {
                val key = "sms:${st.num}"
                val existing = db.sender(key)
                val state = when {
                    existing != null && existing.state == "ON" -> "ON"
                    st.tx == 0 -> "OFF"
                    Engine.isPersonal(st.num) -> "UNSURE"
                    st.tx >= 3 && st.tx * 3 >= st.total -> "ON"
                    else -> "UNSURE"
                }
                val label = existing?.label?.takeIf { it != st.num } ?: st.labels.maxByOrNull { it.value }?.key ?: if (Engine.isPersonal(st.num)) "개인번호" else null
                db.upsertSender(Sender(key, "SMS", label, state, st.total, st.tx, st.sample, false))
            }
        }
        progress(Progress(total, total, stats.count { it.value.tx > 0 }, txLike, noise, first))
        Db.bump()
    }

    /** 3단계: 확정한 번호의 문자만 자세히 읽어 기록 */
    fun deepRead(ctx: Context, progress: (Int, Int, Int) -> Unit) {
        val on = Engine.db.senders("SMS").filter { it.state == "ON" }.map { it.key.substringAfter(':') }.toSet()
        var total = 0; var found = 0
        readInbox(ctx, { total = it }) { k, m ->
            if (m.addr in on) {
                val label = Engine.db.sender("sms:${m.addr}")?.label
                if (Engine.ingest(Engine.Incoming("SMS", m.addr, label, m.body, m.ts), live = false) != null) found++
            }
            if (k % 100 == 0) progress(k, total, found)
        }
        progress(total, total, found)
        Db.bump()
    }
}
