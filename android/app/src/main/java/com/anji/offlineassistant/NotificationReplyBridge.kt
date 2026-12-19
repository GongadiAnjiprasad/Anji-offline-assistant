package com.anji.offlineassistant

import android.app.PendingIntent
import android.app.RemoteInput

/**
 * Tracks currently posted inline-reply actions in-process only.
 * The newest still-active notification is exposed as the voice reply target.
 */
object NotificationReplyBridge {
    data class Target(
        val notificationKey: String,
        val packageName: String,
        val title: String,
        val pendingIntent: PendingIntent,
        val remoteInputs: Array<RemoteInput>,
        val postTime: Long = 0L
    )

    private data class Entry(val target: Target, val sequence: Long)

    private val targets = LinkedHashMap<String, Entry>()
    private var nextSequence = 0L

    @Volatile
    var target: Target? = null
        private set

    @Synchronized
    fun update(value: Target) {
        targets.remove(value.notificationKey)
        targets[value.notificationKey] = Entry(value, ++nextSequence)
        refreshCurrent()
    }

    /** True only while this exact action remains the selected live notification action. */
    @Synchronized
    fun isCurrent(value: Target): Boolean = target === value

    @Synchronized
    fun clear(notificationKey: String) {
        targets.remove(notificationKey)
        refreshCurrent()
    }

    @Synchronized
    fun clearAll() {
        targets.clear()
        target = null
    }

    private fun refreshCurrent() {
        target = targets.values.maxWithOrNull(
            compareBy<Entry> { it.target.postTime }.thenBy { it.sequence }
        )?.target
    }
}
