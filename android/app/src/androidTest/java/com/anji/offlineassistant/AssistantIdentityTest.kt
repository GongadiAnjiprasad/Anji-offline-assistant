package com.anji.offlineassistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AssistantIdentityTest {
    @Test
    fun assistantUsesAgreedNameAndWakePhrase() {
        assertEquals("Mitra", AssistantIdentity.NAME)
        assertEquals("hey mitra", AssistantIdentity.WAKE_PHRASE)
        assertEquals("Anji", AssistantIdentity.USER_NAME)
    }

    @Test
    fun wakeResponseUsesAgreedPhraseInBothLanguageModes() {
        assertEquals("Cheppu Anji, em kavali?", AssistantIdentity.wakeResponse("en-IN"))
        assertEquals("చెప్పు Anji, ఏం కావాలి?", AssistantIdentity.wakeResponse("te-IN"))
    }

    @Test
    fun sherpaWakeWordLabelsMatchPhraseWithoutFalsePositive() {
        assertTrue(AssistantIdentity.matchesWakeWordLabel("HEY_MITRA"))
        assertTrue(AssistantIdentity.matchesWakeWordLabel("@HEY_MITRA"))
        assertTrue(AssistantIdentity.matchesWakeWordLabel("hey mitra"))
        assertFalse(AssistantIdentity.matchesWakeWordLabel("hello"))
        assertFalse(AssistantIdentity.matchesWakeWordLabel("mitra"))
    }

    @Test
    fun personaRequiresNaturalContextAwareTeluguEnglishConversation() {
        val prompt = AssistantIdentity.personaInstructions("te-IN")
        assertTrue(prompt.contains("Mitra"))
        assertTrue(prompt.contains("Anji"))
        assertTrue(prompt.contains("Tenglish"))
        assertTrue(prompt.contains("situation"))
        assertTrue(prompt.contains("canned"))
        assertTrue(prompt.contains("confirmation"))
        assertTrue(prompt.contains("playful teasing"))
        assertTrue(prompt.contains("distressed"))
        assertTrue(prompt.contains("saved memories"))
        assertTrue(prompt.contains("driving mode"))
    }
}
