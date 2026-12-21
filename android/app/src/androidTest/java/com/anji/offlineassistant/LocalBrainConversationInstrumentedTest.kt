package com.anji.offlineassistant

import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LocalBrainConversationInstrumentedTest {
    @Test
    fun bundledOfflineModelGeneratesRepliesAcrossAContextualConversation() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val modelDirectory = BundledLocalBrainModelInstaller.ensureInstalled(context)
        val brain = LiteRtLocalBrain { context.cacheDir }

        try {
            brain.initialize(modelDirectory)
            assertEquals(LocalBrain.State.READY, brain.state)

            val persona = AssistantIdentity.personaInstructions("en-IN")
            val firstUserTurn = "Hi Mitra. I'm Anji. Say hello in one short, friendly sentence."
            val firstReply = brain.reply(firstUserTurn, emptyList(), persona)
            assertFalse("The bundled local model returned an empty greeting.", firstReply.isBlank())
            println("MITRA_CONVERSATION_QA USER: $firstUserTurn")
            Log.i("MitraConversationQA", "USER: $firstUserTurn")
            println("MITRA_CONVERSATION_QA MITRA: $firstReply")
            Log.i("MitraConversationQA", "MITRA: $firstReply")

            val secondUserTurn = "What name did I tell you, and what are we talking about?"
            val contextTurns = listOf("USER: $firstUserTurn", "ASSISTANT: $firstReply")
            val secondReply = brain.reply(secondUserTurn, contextTurns, persona)
            assertFalse("The bundled local model returned an empty contextual reply.", secondReply.isBlank())
            println("MITRA_CONVERSATION_QA USER: $secondUserTurn")
            Log.i("MitraConversationQA", "USER: $secondUserTurn")
            println("MITRA_CONVERSATION_QA MITRA: $secondReply")
            Log.i("MitraConversationQA", "MITRA: $secondReply")
        } finally {
            brain.close()
        }
    }
}
