package com.happyfamily.jichulnote.capture

import android.app.Notification
import android.provider.Telephony
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.happyfamily.jichulnote.engine.Engine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class NotiListener : NotificationListenerService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        Engine.app = applicationContext
        if (!Engine.onboarded) return
        val pkg = sbn.packageName
        if (pkg == packageName) return
        if (pkg in Engine.SMS_APPS || pkg == Telephony.Sms.getDefaultSmsPackage(this)) return // 문자는 문자 수신으로 따로 읽음
        val n = sbn.notification
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        if (n.flags and Notification.FLAG_ONGOING_EVENT != 0) return
        val ex = n.extras
        val title = ex.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = (ex.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: ex.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty()
        val body = listOf(title, text).filter { it.isNotBlank() }.joinToString("\n")
        if (body.isBlank() || !Regex("""\d""").containsMatchIn(body)) return
        val label = try { packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString() } catch (_: Exception) { null }
        val ts = sbn.postTime
        scope.launch { Engine.ingest(Engine.Incoming("APP", pkg, label ?: Engine.KNOWN_APPS[pkg], body, ts), live = true) }
    }
}
