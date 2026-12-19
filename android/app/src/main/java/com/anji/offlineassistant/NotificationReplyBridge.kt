package com.anji.offlineassistant

import android.app.PendingIntent
import android.app.RemoteInput

/**
 * Holds only the currently available in-process notification reply action.
 * It is never persisted and is cleared when the source notification is removed.
 */
object NotificationReplyBridge {
    data class Target(
        val notificationKey: String,
        val packageName: String,
        val title: String,
        val pendingIntent: PendingIntent,
        val remoteInputs: Array<RemoteInput>
    )

    @Volatile
    var target: Target? = null
        private set

    fun update(value: Target) {
        target = value
    }

    /** True only while this exact action remains the currently posted notification action. */
    fun isCurrent(value: Target): Boolean = target === value

    fun clear(notificationKey: String) {
        if (target?.notificationKey == notificationKey) target = null
    }

    fun clearAll() {
        target = null
    }
}
