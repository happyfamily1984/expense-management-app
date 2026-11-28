package com.happyfamily.jichulnote.capture

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.happyfamily.jichulnote.engine.Engine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class ActionReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, i: Intent) {
        Engine.app = ctx.applicationContext
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                when (i.getStringExtra("do")) {
                    "cat" -> Engine.answerCategory(i.getStringExtra("tx")!!.toLong(), i.getStringExtra("cat")!!, null, remember = true)
                    "merge" -> Engine.answerMerge(i.getStringExtra("tx")!!.toLong(), true, if (i.getStringExtra("mode") == "always") "AUTO" else null)
                    "apart" -> Engine.answerMerge(i.getStringExtra("tx")!!.toLong(), false, null)
                    "notpay" -> Engine.dismissRaw(i.getStringExtra("raw")!!.toLong())
                    "sender" -> Engine.answerSender(i.getStringExtra("key")!!, i.getStringExtra("on") == "1")
                }
                Notifier.cancel(ctx, i.getIntExtra("nid", 0))
            } finally { pending.finish() }
        }
    }
}
