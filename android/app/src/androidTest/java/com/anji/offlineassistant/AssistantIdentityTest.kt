package com.anji.offlineassistant

import org.junit.Assert.assertEquals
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
    fun personaRequiresNaturalContextAwareTeluguEnglishConversation() {
        val prompt = AssistantIdentity.personaInstructions("te-IN")
        assertTrue(prompt.contains("Mitra"))
        assertTrue(prompt.contains("Anji"))
        assertTrue(prompt.contains("Tenglish"))
        assertTrue(prompt.contains("situation"))
        assertTrue(prompt.contains("canned"))
        assertTrue(prompt.contains("confirmation"))
    }
}
