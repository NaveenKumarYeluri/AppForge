package dev.appforge.manager.diagnostics

import android.app.Notification
import android.os.Build
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/**
 * Records posted notifications while the user has enabled diagnostic capture
 * and granted notification access. Helps identify which package is posting
 * Play-services or Play Store prompts without ADB.
 */
class AppForgeNotificationListener : NotificationListenerService() {

    override fun onListenerConnected() {
        DiagnosticsLog.log(applicationContext, "NOTIF", "listener connected")
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        val ctx = applicationContext
        if (!DiagnosticsLog.isEnabled(ctx)) return

        val notification = sbn.notification
        val extras = notification?.extras
        val title = extras?.getCharSequence(Notification.EXTRA_TITLE)
            ?.toString()?.take(160).orEmpty()
        val text = extras?.getCharSequence(Notification.EXTRA_TEXT)
            ?.toString()?.take(320).orEmpty()
        val channel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            notification?.channelId
        } else {
            null
        }
        DiagnosticsLog.log(
            ctx,
            "NOTIF",
            "pkg=${sbn.packageName} channel=$channel title=$title text=$text"
        )
    }
}