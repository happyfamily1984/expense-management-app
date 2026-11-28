package com.happyfamily.jichulnote.capture

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import com.happyfamily.jichulnote.engine.Engine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class SmsReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        Engine.app = ctx.applicationContext
        if (!Engine.onboarded) return
        val msgs = Telephony.Sms.Intents.getMessagesFromIntent(intent) ?: return
        val byAddr = msgs.groupBy { it.originatingAddress ?: "" }
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                for ((addr, parts) in byAddr) {
                    val body = parts.joinToString("") { it.messageBody ?: "" }
                    val ts = parts.first().timestampMillis.takeIf { it > 0 } ?: System.currentTimeMillis()
                    val num = Engine.normalizeNumber(addr)
                    Engine.ingest(Engine.Incoming("SMS", num, null, body, ts), live = true)
                }
            } finally { pending.finish() }
        }
    }
}
