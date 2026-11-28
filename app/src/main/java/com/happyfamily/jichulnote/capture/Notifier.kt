package com.happyfamily.jichulnote.capture

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.happyfamily.jichulnote.R
import com.happyfamily.jichulnote.engine.Engine
import com.happyfamily.jichulnote.engine.Q
import com.happyfamily.jichulnote.ui.MainActivity
import java.text.NumberFormat

object Notifier {
    private const val CH = "ask"
    fun won(v: Long): String = NumberFormat.getInstance().format(v) + "원"

    fun createChannel(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH, "질문", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "애매한 결제를 바로 물어봐요"
        })
    }

    fun idFor(q: Q) = when (q) {
        is Q.Cat -> 100_000 + q.tx.id.toInt()
        is Q.Merge -> 300_000 + q.target.id.toInt()
        is Q.RawQ -> 500_000 + q.raw.id.toInt()
        is Q.SenderQ -> 700_000 + q.s.key.hashCode() % 100_000
    }

    private fun action(ctx: Context, id: Int, label: String, vararg extras: Pair<String, String>): NotificationCompat.Action {
        val i = Intent(ctx, ActionReceiver::class.java).apply {
            action = "jichul.${extras.joinToString("&") { "${it.first}=${it.second}" }}"
            extras.forEach { putExtra(it.first, it.second) }
            putExtra("nid", id)
        }
        val pi = PendingIntent.getBroadcast(ctx, (id.toString() + label).hashCode(), i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        return NotificationCompat.Action(0, label, pi)
    }

    fun ask(ctx: Context, q: Q) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val id = idFor(q)
        val open = PendingIntent.getActivity(ctx, id, Intent(ctx, MainActivity::class.java).apply {
            putExtra("tab", "ask"); flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val b = NotificationCompat.Builder(ctx, CH).setSmallIcon(R.drawable.ic_stat).setContentIntent(open).setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH).setColor(0xFF1E8A57.toInt())
        when (q) {
            is Q.Cat -> {
                val t = q.tx
                b.setContentTitle("${won(t.amount)} ${t.merchant ?: ""} — 어디서 썼나요?".trim())
                b.setContentText(q.tx.askReason ?: "어떤 지출인지 알려주세요")
                b.setStyle(NotificationCompat.BigTextStyle().bigText(q.tx.askReason))
                val picks = (listOfNotNull(t.suggest) + topCategories()).distinct().take(2)
                picks.forEach { b.addAction(action(ctx, id, it, "do" to "cat", "tx" to "${t.id}", "cat" to it)) }
                b.addAction(action(ctx, id, "나중에", "do" to "later"))
            }
            is Q.Merge -> {
                b.setContentTitle("${won(q.target.amount)} 같은 결제인가요?")
                b.setContentText("${q.comboLabel}에서 같은 금액이 왔어요")
                b.setStyle(NotificationCompat.BigTextStyle().bigText("${q.comboLabel}에서 ${won(q.target.amount)}이(가) 같은 시간에 왔어요. 1건으로 합칠까요?"))
                b.addAction(action(ctx, id, "합치기", "do" to "merge", "tx" to "${q.tx.id}", "mode" to "once"))
                b.addAction(action(ctx, id, "항상 합치기", "do" to "merge", "tx" to "${q.tx.id}", "mode" to "always"))
                b.addAction(action(ctx, id, "따로", "do" to "apart", "tx" to "${q.tx.id}"))
            }
            is Q.RawQ -> {
                b.setContentTitle("이 문자는 결제인가요?")
                b.setContentText(q.raw.note ?: q.raw.body.take(60))
                b.setStyle(NotificationCompat.BigTextStyle().bigText("${q.raw.note ?: ""}\n${q.raw.body}"))
                b.addAction(action(ctx, id, "결제 아님", "do" to "notpay", "raw" to "${q.raw.id}"))
            }
            is Q.SenderQ -> {
                val kind = if (q.s.kind == "SMS") "번호" else "앱"
                b.setContentTitle("새 $kind 에서 결제 내용이 왔어요")
                b.setContentText("${q.s.label ?: q.s.key.substringAfter(':')} · 앞으로 이 ${kind}도 기록할까요?")
                b.setStyle(NotificationCompat.BigTextStyle().bigText("${q.s.label ?: q.s.key.substringAfter(':')}\n${q.s.sample ?: ""}"))
                b.addAction(action(ctx, id, "기록하기", "do" to "sender", "key" to q.s.key, "on" to "1"))
                b.addAction(action(ctx, id, "무시", "do" to "sender", "key" to q.s.key, "on" to "0"))
            }
        }
        try { NotificationManagerCompat.from(ctx).notify(id, b.build()) } catch (_: SecurityException) {}
    }

    private fun topCategories(): List<String> {
        val used = Engine.db.allTx().filter { it.isOut && it.category != null }.groupingBy { it.category!! }.eachCount()
        return (used.entries.sortedByDescending { it.value }.map { it.key } + listOf("식비", "쇼핑", "생활"))
    }

    fun cancel(ctx: Context, id: Int) = NotificationManagerCompat.from(ctx).cancel(id)
}
