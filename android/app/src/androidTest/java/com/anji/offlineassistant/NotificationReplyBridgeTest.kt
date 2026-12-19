package com.anji.offlineassistant

import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Intent
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationReplyBridgeTest {
    @Test
    fun removedNotificationInvalidatesPreviouslyPreviewedReplyTarget() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val pendingIntent = PendingIntent.getBroadcast(
            context, 991, Intent("com.anji.offlineassistant.TEST_REPLY"),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val target = NotificationReplyBridge.Target(
            notificationKey = "test-notification-key",
            packageName = "example.messaging",
            title = "Test message",
            pendingIntent = pendingIntent,
            remoteInputs = arrayOf(RemoteInput.Builder("reply").build())
        )
        try {
            NotificationReplyBridge.update(target)
            assertTrue(NotificationReplyBridge.isCurrent(target))

            NotificationReplyBridge.clear(target.notificationKey)

            assertFalse(NotificationReplyBridge.isCurrent(target))
        } finally {
            NotificationReplyBridge.clearAll()
            pendingIntent.cancel()
        }
    }

    @Test
    fun removingNewestNotificationRestoresMostRecentRemainingReplyTarget() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val firstIntent = PendingIntent.getBroadcast(
            context, 994, Intent("com.anji.offlineassistant.TEST_REPLY_FALLBACK_FIRST"),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val secondIntent = PendingIntent.getBroadcast(
            context, 995, Intent("com.anji.offlineassistant.TEST_REPLY_FALLBACK_SECOND"),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val first = NotificationReplyBridge.Target(
            "older-key", "example.messaging", "Older message",
            firstIntent, arrayOf(RemoteInput.Builder("reply").build()), 100L
        )
        val second = NotificationReplyBridge.Target(
            "newer-key", "example.messaging", "Newer message",
            secondIntent, arrayOf(RemoteInput.Builder("reply").build()), 200L
        )
        try {
            NotificationReplyBridge.update(first)
            NotificationReplyBridge.update(second)
            assertTrue(NotificationReplyBridge.target === second)

            NotificationReplyBridge.clear(second.notificationKey)

            assertTrue(NotificationReplyBridge.target === first)
            assertTrue(NotificationReplyBridge.isCurrent(first))
            assertFalse(NotificationReplyBridge.isCurrent(second))
        } finally {
            NotificationReplyBridge.clearAll()
            firstIntent.cancel()
            secondIntent.cancel()
        }
    }

    @Test
    fun outOfOrderNotificationUpdatesDoNotReplaceNewerReplyTarget() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val newerIntent = PendingIntent.getBroadcast(
            context, 996, Intent("com.anji.offlineassistant.TEST_REPLY_ORDER_NEWER"),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val olderIntent = PendingIntent.getBroadcast(
            context, 997, Intent("com.anji.offlineassistant.TEST_REPLY_ORDER_OLDER"),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val newer = NotificationReplyBridge.Target(
            "newer-time-key", "example.messaging", "Newer",
            newerIntent, arrayOf(RemoteInput.Builder("reply").build()), 300L
        )
        val older = NotificationReplyBridge.Target(
            "older-time-key", "example.messaging", "Older",
            olderIntent, arrayOf(RemoteInput.Builder("reply").build()), 250L
        )
        try {
            NotificationReplyBridge.update(newer)
            NotificationReplyBridge.update(older)

            assertTrue(NotificationReplyBridge.target === newer)
        } finally {
            NotificationReplyBridge.clearAll()
            newerIntent.cancel()
            olderIntent.cancel()
        }
    }

    @Test
    fun listenerDisconnectInvalidationClearsEveryCachedReplyTarget() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val pendingIntent = PendingIntent.getBroadcast(
            context, 993, Intent("com.anji.offlineassistant.TEST_REPLY_DISCONNECTED"),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val target = NotificationReplyBridge.Target(
            "disconnect-key", "example.messaging", "Pending message",
            pendingIntent, arrayOf(RemoteInput.Builder("reply").build())
        )
        try {
            NotificationReplyBridge.update(target)
            assertTrue(NotificationReplyBridge.isCurrent(target))

            // Mirrors NotificationInboxService.onListenerDisconnected().
            NotificationReplyBridge.clearAll()

            assertFalse(NotificationReplyBridge.isCurrent(target))
        } finally {
            NotificationReplyBridge.clearAll()
            pendingIntent.cancel()
        }
    }

    @Test
    fun updatedNotificationInvalidatesOlderReplyActionEvenWhenKeyIsUnchanged() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val pendingIntent = PendingIntent.getBroadcast(
            context, 992, Intent("com.anji.offlineassistant.TEST_REPLY_UPDATED"),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val oldTarget = NotificationReplyBridge.Target(
            "same-key", "example.messaging", "Old message",
            pendingIntent, arrayOf(RemoteInput.Builder("reply").build())
        )
        val newTarget = oldTarget.copy(title = "Updated message")
        try {
            NotificationReplyBridge.update(oldTarget)
            NotificationReplyBridge.update(newTarget)

            assertFalse(NotificationReplyBridge.isCurrent(oldTarget))
            assertTrue(NotificationReplyBridge.isCurrent(newTarget))
        } finally {
            NotificationReplyBridge.clearAll()
            pendingIntent.cancel()
        }
    }
}
