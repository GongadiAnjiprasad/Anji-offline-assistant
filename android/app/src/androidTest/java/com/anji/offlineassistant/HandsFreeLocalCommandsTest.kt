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
