package com.happyfamily.jichulnote.ui

import com.happyfamily.jichulnote.data.Tx
import com.happyfamily.jichulnote.engine.Engine
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

object Stats {
    private val zone = ZoneId.systemDefault()
    fun startOf(d: LocalDate) = d.atStartOfDay(zone).toInstant().toEpochMilli()
    fun range(m: YearMonth) = startOf(m.atDay(1)) to startOf(m.plusMonths(1).atDay(1))

    fun counted(list: List<Tx>) = list.filter { it.mergeWith == null }
    fun spend(list: List<Tx>) = list.filter { it.type == "OUT" }.sumOf { it.amount } - list.filter { it.type == "REFUND" }.sumOf { it.amount }

    data class Home(val month: Long, val prevSame: Long, val today: Long, val week: Long, val recent: List<Tx>, val asks: Int, val sources: Map<Long, String>)

    fun home(): Home {
        val now = LocalDate.now()
        val (a, b) = range(YearMonth.now())
        val cur = counted(Engine.db.txBetween(a, b))
        val pm = YearMonth.now().minusMonths(1)
        val pStart = startOf(pm.atDay(1))
        val pEnd = startOf(pm.atDay(minOf(now.dayOfMonth, pm.lengthOfMonth())).plusDays(1))
        val prev = counted(Engine.db.txBetween(pStart, pEnd))
        val today = spend(cur.filter { it.ts >= startOf(now) })
        val weekStart = startOf(now.minusDays((now.dayOfWeek.value - 1).toLong()))
        val week = spend(counted(Engine.db.txBetween(weekStart, startOf(now.plusDays(1)))))
        val recent = Engine.db.recentTx(5)
        return Home(spend(cur), spend(prev), today, week, recent, Engine.questionCount(), recent.associate { it.id to sourceTag(it) })
    }

    fun sourceTag(t: Tx): String {
        if (t.manual) return "직접"
        val raws = Engine.db.rawsOfTx(t.id)
        val kinds = raws.map { it.kind }.distinct()
        return when {
            raws.size > 1 -> "${raws.size}곳 합침"
            kinds == listOf("SMS") -> "문자"
            else -> "앱알림"
        }
    }

    data class Month(
        val spend: Long, val income: Long, val byCat: List<Pair<String, Long>>, val daily: List<Long>, val todayIndex: Int,
        val top: List<Triple<String, Int, Long>>, val insight: Pair<String, String>?,
    )

    fun month(m: YearMonth): Month {
        val (a, b) = range(m)
        val list = counted(Engine.db.txBetween(a, b))
        val outs = list.filter { it.type == "OUT" }
        val byCat = outs.groupBy { it.category ?: "미분류" }.mapValues { e -> e.value.sumOf { it.amount } }.entries.sortedByDescending { it.value }.map { it.key to it.value }
        val daily = MutableList(m.lengthOfMonth()) { 0L }
        outs.forEach { val d = java.time.Instant.ofEpochMilli(it.ts).atZone(zone).dayOfMonth; daily[d - 1] += it.amount }
        val top = outs.filter { it.merchant != null }.groupBy { it.merchant!! }.map { (k, v) -> Triple(k, v.size, v.sumOf { it.amount }) }
            .sortedByDescending { it.third }.take(3)
        val now = LocalDate.now()
        val todayIndex = if (YearMonth.from(now) == m) now.dayOfMonth - 1 else -1
        // 지난달 같은 기간과 비교
        val pm = m.minusMonths(1)
        val upto = if (todayIndex >= 0) now.dayOfMonth else m.lengthOfMonth()
        val prev = counted(Engine.db.txBetween(startOf(pm.atDay(1)), startOf(pm.atDay(minOf(upto, pm.lengthOfMonth())).plusDays(1)))).filter { it.type == "OUT" }
        val curUpto = outs
        val insight = insight(curUpto, prev)
        return Month(spend(list), list.filter { it.type == "IN" }.sumOf { it.amount }, byCat, daily, todayIndex, top, insight)
    }

    private fun insight(cur: List<Tx>, prev: List<Tx>): Pair<String, String>? {
        if (cur.isEmpty() || prev.isEmpty()) return null
        val c = cur.groupBy { it.category ?: "미분류" }; val p = prev.groupBy { it.category ?: "미분류" }
        val diffs = c.keys.mapNotNull { k ->
            val cs = c[k]!!.sumOf { it.amount }; val ps = p[k]?.sumOf { it.amount } ?: 0
            if (ps <= 0 || cs < 30_000) null else Triple(k, cs, ps)
        }
        val up = diffs.filter { it.second > it.third * 11 / 10 }.maxByOrNull { (it.second - it.third).toDouble() / it.third }
        if (up != null) {
            val pct = ((up.second - up.third) * 100 / up.third)
            val cm = c[up.first]!!.groupBy { it.merchant ?: "" }.mapValues { it.value.size }
            val pmc = p[up.first]!!.groupBy { it.merchant ?: "" }.mapValues { it.value.size }
            val why = cm.entries.filter { it.key.isNotEmpty() }.map { it.key to it.value - (pmc[it.key] ?: 0) }.maxByOrNull { it.second }
            val l2 = if (why != null && why.second > 0) "${josa(why.first, "을", "를")} ${why.second}회 더 이용한 영향이 커요." else "지난달 같은 기간보다 ${won(up.second - up.third)} 더 썼어요."
            val how = if (pct >= 200) "${(up.second / up.third)}배로 늘었어요" else "$pct% 늘었어요"
            return "${josa(up.first, "이", "가")} 지난달보다 $how." to l2
        }
        val tc = cur.sumOf { it.amount }; val tp = prev.sumOf { it.amount }
        return if (tc < tp) "지난달 같은 기간보다 ${won(tp - tc)} 덜 썼어요." to "이대로면 이번 달은 지난달보다 아낄 수 있어요."
        else "지난달 같은 기간보다 ${won(tc - tp)} 더 썼어요." to "크게 늘어난 분류는 없어요."
    }
}
