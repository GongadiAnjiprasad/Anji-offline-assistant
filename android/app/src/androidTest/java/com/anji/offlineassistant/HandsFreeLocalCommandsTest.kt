package com.anji.offlineassistant

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class HandsFreeLocalCommandsTest {
    @Test
    fun rememberSearchAndClearWorkInHandsFreeMode() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val prefs = context.getSharedPreferences("local_assistant", 0)
        prefs.edit().remove("notes").apply()
        val dbName = "handsfree_memory_test.db"
        context.deleteDatabase(dbName)
        ConversationMemory(context, dbName).use { memory ->
            assertEquals("Saved on this phone.", HandsFreeLocalCommands.handle(context, "remember MAP132 is my project", "en-IN", memory))
            assertTrue(HandsFreeLocalCommands.handle(context, "show memories", "en-IN", memory)!!.contains("MAP132 is my project"))
            memory.add("user", "We discussed Mitra offline voice assistant")
            assertTrue(HandsFreeLocalCommands.handle(context, "search memory Mitra", "en-IN", memory)!!.contains("Mitra offline voice assistant"))
            assertEquals("Local memories and conversation history cleared.", HandsFreeLocalCommands.handle(context, "clear memories", "en-IN", memory))
            assertEquals("No saved conversations yet.", HandsFreeLocalCommands.handle(context, "show memories", "en-IN", memory))
        }
        context.deleteDatabase(dbName)
        prefs.edit().remove("notes").apply()
    }


    @Test
    fun replyStatusDetectsReplyActionEvenWhenHistoryCaptureIsOff() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val pending = android.app.PendingIntent.getBroadcast(
            context, 99123, android.content.Intent(context, ReminderReceiver::class.java),
            android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE
        )
        NotificationReplyBridge.update(
            NotificationReplyBridge.Target(
                notificationKey = "test-notification",
                packageName = "com.example.messaging",
                title = "Anji's chat",
                pendingIntent = pending,
                remoteInputs = arrayOf(android.app.RemoteInput.Builder("reply").build())
            )
        )
        try {
            val reply = HandsFreeLocalCommands.handle(context, "reply vachinda", "en-IN", null)
            assertEquals("A reply-capable notification is available from Anji's chat.", reply)
        } finally {
            NotificationReplyBridge.clearAll()
            pending.cancel()
        }
    }

    @Test
    fun removingOrUpdatingNotificationClearsOnlyItsReplyAction() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        fun target(key: String, request: Int) = NotificationReplyBridge.Target(
            notificationKey = key,
            packageName = "com.example.messaging",
            title = key,
            pendingIntent = android.app.PendingIntent.getBroadcast(
                context, request, android.content.Intent(context, ReminderReceiver::class.java),
                android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE
            ),
            remoteInputs = arrayOf(android.app.RemoteInput.Builder("reply").build())
        )
        val first = target("first", 99124)
        val second = target("second", 99125)
        try {
            NotificationReplyBridge.update(first)
            NotificationReplyBridge.update(second)
            NotificationReplyBridge.clear("first")
            assertEquals("second", NotificationReplyBridge.target?.notificationKey)
            NotificationReplyBridge.clear("second")
            assertEquals(null, NotificationReplyBridge.target)
        } finally {
            NotificationReplyBridge.clearAll()
            first.pendingIntent.cancel()
            second.pendingIntent.cancel()
        }
    }

    @Test
    fun notificationPrivacyPreventsHandsFreeReadoutOfMessageBodies() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val inbox = context.getSharedPreferences("notification_inbox", 0)
        inbox.edit().putString("latest_title", "Private sender").putString("latest_text", "secret message")
            .putBoolean("hide_content", true).apply()
        try {
            val reply = HandsFreeLocalCommands.handle(context, "read notifications aloud", "en-IN", null)
            assertEquals("Private sender", reply)
            assertTrue(!reply!!.contains("secret message"))
        } finally {
            inbox.edit().remove("latest_title").remove("latest_text").putBoolean("hide_content", false).apply()
        }
    }
}
