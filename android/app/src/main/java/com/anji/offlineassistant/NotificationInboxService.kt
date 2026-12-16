package com.anji.offlineassistant

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/**
 * User-enabled notification listener. Captures a small local snapshot only;
 * it never forwards notification content to the model or sends replies.
 */
class NotificationInboxService : NotificationListenerService() {
    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val item = sbn ?: return
        if (item.packageName == packageName) return
        val extras = item.notification.extras
        val title = extras.getCharSequence("android.title")?.toString().orEmpty()
        val body = extras.getCharSequence("android.text")?.toString().orEmpty()
        if (title.isBlank() && body.isBlank()) return
        getSharedPreferences("notification_inbox", MODE_PRIVATE).edit()
            .putString("latest_package", item.packageName)
            .putString("latest_title", title.take(160))
            .putString("latest_text", body.take(500))
            .putLong("latest_time", item.postTime)
            .apply()
    }
}
