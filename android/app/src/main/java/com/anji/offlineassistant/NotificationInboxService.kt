package com.anji.offlineassistant

import android.content.ComponentName
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/**
 * User-enabled notification listener. Captures a small local snapshot only;
 * it never forwards notification content to the model. Reply actions are only exposed
 * to the foreground UI for explicit review and confirmation.
 */
class NotificationInboxService : NotificationListenerService() {
    override fun onListenerConnected() {
        super.onListenerConnected()
        // A listener can reconnect after Android temporarily disconnects it. Rebuild
        // reply availability from currently posted notifications; never revive a
        // cached PendingIntent from before the disconnect.
        try {
            activeNotifications?.sortedBy { it.postTime }?.forEach { refreshReplyTarget(it) }
        } catch (_: SecurityException) {
            NotificationReplyBridge.clearAll()
        }
    }

    override fun onListenerDisconnected() {
        // Invalidate every cached action before asking Android to rebind. Any voice
        // reply preview held by the foreground service will now fail isCurrent().
        NotificationReplyBridge.clearAll()
        try {
            requestRebind(ComponentName(this, NotificationInboxService::class.java))
        } catch (_: RuntimeException) {
            // The user may have revoked notification access; stale actions are still cleared.
        }
        super.onListenerDisconnected()
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        sbn?.let { NotificationReplyBridge.clear(it.key) }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val item = sbn ?: return
        if (item.packageName == packageName) return
        refreshReplyTarget(item)

        val prefs = getSharedPreferences("notification_inbox", MODE_PRIVATE)
        val blockedPackages = prefs.getStringSet("blocked_packages", emptySet()).orEmpty()
        if (item.packageName in blockedPackages) return
        if (!prefs.getBoolean("capture_enabled", false)) return
        val extras = item.notification.extras
        val title = extras.getCharSequence("android.title")?.toString().orEmpty()
        val body = extras.getCharSequence("android.text")?.toString().orEmpty()
        if (title.isBlank() && body.isBlank()) return
        val safeTitle = title.take(160)
        val safeBody = if (prefs.getBoolean("hide_content", false)) "" else body.take(500)
        // Keep a bounded, on-device history. Newest item is index 0.
        val previousTime = prefs.getLong("latest_time", -1L)
        val previousPackage = prefs.getString("latest_package", "").orEmpty()
        val previousTitle = prefs.getString("latest_title", "").orEmpty()
        if (previousTime == item.postTime && previousPackage == item.packageName && previousTitle == safeTitle) return
        val editor = prefs.edit()
        val oldCount = prefs.getInt("history_count", 0).coerceIn(0, 30)
        for (index in minOf(oldCount, 29) downTo 1) {
            editor.putString("history_${index}_package", prefs.getString("history_${index - 1}_package", "").orEmpty())
            editor.putString("history_${index}_title", prefs.getString("history_${index - 1}_title", "").orEmpty())
            editor.putString("history_${index}_text", prefs.getString("history_${index - 1}_text", "").orEmpty())
            editor.putLong("history_${index}_time", prefs.getLong("history_${index - 1}_time", 0L))
        }
        editor.putString("history_0_package", item.packageName)
            .putString("history_0_title", safeTitle)
            .putString("history_0_text", safeBody)
            .putLong("history_0_time", item.postTime)
            .putInt("history_count", minOf(oldCount + 1, 30))
            .putString("latest_package", item.packageName)
            .putString("latest_title", safeTitle)
            .putString("latest_text", safeBody)
            .putLong("latest_time", item.postTime)
            .apply()
    }

    private fun refreshReplyTarget(item: StatusBarNotification) {
        if (item.packageName == packageName) return
        val prefs = getSharedPreferences("notification_inbox", MODE_PRIVATE)
        val blockedPackages = prefs.getStringSet("blocked_packages", emptySet()).orEmpty()
        if (item.packageName in blockedPackages) {
            NotificationReplyBridge.clear(item.key)
            return
        }
        val replyAction = item.notification.actions.orEmpty().firstOrNull { action ->
            action.actionIntent != null && action.remoteInputs.orEmpty().any { it.allowFreeFormInput }
        }
        val remoteInputs = replyAction?.remoteInputs.orEmpty()
            .filter { it.allowFreeFormInput }.toTypedArray()
        if (replyAction != null && remoteInputs.isNotEmpty()) {
            NotificationReplyBridge.update(
                NotificationReplyBridge.Target(
                    notificationKey = item.key,
                    packageName = item.packageName,
                    title = item.notification.extras.getCharSequence("android.title")?.toString().orEmpty().take(160),
                    pendingIntent = replyAction.actionIntent,
                    remoteInputs = remoteInputs,
                    postTime = item.postTime
                )
            )
        } else {
            // An update can remove inline reply while retaining the same notification key.
            NotificationReplyBridge.clear(item.key)
        }
    }
}
