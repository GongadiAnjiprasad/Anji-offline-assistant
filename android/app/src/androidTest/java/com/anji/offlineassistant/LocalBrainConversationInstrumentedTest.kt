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
    fun bundledOfflineModelGeneratesRepliesAcrossAContextualConversation() {
        runBlocking<Unit> {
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

            val streamedPartials = mutableListOf<String>()
            val streamedReply = brain.replyStream(
                "Reply in one short friendly sentence: say hello to me.",
                emptyList(),
                persona
            ) { partial -> streamedPartials.add(partial) }
            assertFalse("The streaming local model returned an empty reply.", streamedReply.isBlank())
            assertFalse("LiteRT-LM did not emit any partial response chunks.", streamedPartials.isEmpty())
            assertEquals("The final streamed text must match the accumulated final response.", streamedReply, streamedPartials.last())
            Log.i("MitraConversationQA", "STREAM_CHUNKS: ${streamedPartials.size}")

            val secondUserTurn = "What name did I tell you, and what are we talking about?"
            val contextTurns = listOf("USER: $firstUserTurn", "ASSISTANT: $firstReply")
            val secondReply = brain.reply(secondUserTurn, contextTurns, persona)
            assertFalse("The bundled local model returned an empty contextual reply.", secondReply.isBlank())
            println("MITRA_CONVERSATION_QA USER: $secondUserTurn")
            Log.i("MitraConversationQA", "USER: $secondUserTurn")
            println("MITRA_CONVERSATION_QA MITRA: $secondReply")
            Log.i("MitraConversationQA", "MITRA: $secondReply")

            val teluguPrompt = "హాయ్ మిత్రా, నాతో తెలుగులో ఒక చిన్న friendly reply చెప్పు."
            val teluguReply = brain.reply(
                teluguPrompt,
                contextTurns + listOf("ASSISTANT: $secondReply"),
                AssistantIdentity.personaInstructions("te-IN")
            )
            assertFalse("The bundled local model returned an empty Telugu reply.", teluguReply.isBlank())
            println("MITRA_CONVERSATION_QA USER_TE: $teluguPrompt")
            println("MITRA_CONVERSATION_QA MITRA_TE: $teluguReply")
            Log.i("MitraConversationQA", "MITRA_TE: $teluguReply")

            val tenglishPrompt = "Mitra, nenu konchem tired ga unna. Natho friendly ga Tenglish lo matladu."
            val tenglishReply = brain.reply(
                tenglishPrompt,
                contextTurns + listOf("ASSISTANT: $secondReply"),
                AssistantIdentity.personaInstructions("en-IN")
            )
            assertFalse("The bundled local model returned an empty Tenglish reply.", tenglishReply.isBlank())
            println("MITRA_CONVERSATION_QA USER_TENGLISH: $tenglishPrompt")
            println("MITRA_CONVERSATION_QA MITRA_TENGLISH: $tenglishReply")
            Log.i("MitraConversationQA", "MITRA_TENGLISH: $tenglishReply")
        } finally {
            brain.close()
        }
        }
    }
}
