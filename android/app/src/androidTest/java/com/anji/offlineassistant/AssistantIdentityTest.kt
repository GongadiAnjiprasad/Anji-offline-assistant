package com.anji.offlineassistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test

class AssistantIdentityTest {
    @Test
    fun assistantUsesAgreedNameAndWakePhrase() {
        assertEquals("Mitra", AssistantIdentity.NAME)
        assertEquals("mitra", AssistantIdentity.WAKE_PHRASE)
    }

    @Test
    fun wakeResponseUsesAgreedPhraseInBothLanguageModes() {
        assertEquals("Cheppu, em kavali?", AssistantIdentity.wakeResponse("en-IN"))
        assertEquals("చెప్పు, ఏం కావాలి?", AssistantIdentity.wakeResponse("te-IN"))
    }

    @Test
    fun sherpaWakeWordLabelsMatchSingleWordMitraWithoutFalsePositive() {
        assertTrue(AssistantIdentity.matchesWakeWordLabel("MITRA"))
        assertTrue(AssistantIdentity.matchesWakeWordLabel("@MITRA"))
        assertTrue(AssistantIdentity.matchesWakeWordLabel("mitra"))
        assertFalse(AssistantIdentity.matchesWakeWordLabel("hello"))
        assertTrue(AssistantIdentity.matchesWakeWordLabel("HEY_MITRA"))
        assertTrue(AssistantIdentity.matchesWakeWordLabel("hey mitra"))
    }

    @Test
    fun personaRequiresNaturalContextAwareTeluguEnglishConversation() {
        val prompt = AssistantIdentity.personaInstructions("te-IN")
        assertTrue(prompt.contains("Mitra"))
        assertTrue(prompt.contains("user"))
        assertFalse(prompt.contains("Anji"))
        assertTrue(prompt.contains("Tenglish"))
        assertTrue(prompt.contains("situation"))
        assertTrue(prompt.contains("canned"))
        assertTrue(prompt.contains("confirmation"))
        assertTrue(prompt.contains("playful teasing"))
        assertTrue(prompt.contains("distressed"))
        assertTrue(prompt.contains("saved memories"))
        assertTrue(prompt.contains("driving mode"))
    }

    @Test
    fun selectedTenglishStyleIsUsedForNeutralFollowupTurns() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val preferences = context.getSharedPreferences("assistant_profile_style_test", 0)
        preferences.edit().clear().putString("reply_style", "tenglish").commit()
        try {
            val prompt = AssistantProfileStore(preferences).personaInstructions("en-IN", "hello")
            assertTrue(prompt.contains("do not switch to formal Telugu script"))
        } finally {
            preferences.edit().clear().commit()
        }
    }

    @Test
    fun assistantDisplayNameCanBeChangedAndPersistsAcrossStoreInstances() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val preferences = context.getSharedPreferences("assistant_profile_test", 0)
        preferences.edit().clear().commit()

        val firstStore = AssistantProfileStore(preferences)
        val change = firstStore.adoptNameFrom("From now on your name is Alex")
        assertEquals("Alex", change?.newName)
        assertEquals("Alex", firstStore.assistantName())
        assertTrue(firstStore.personaInstructions("en-IN").contains("You are Alex"))

        val recreatedStore = AssistantProfileStore(preferences)
        assertEquals("Alex", recreatedStore.assistantName())
        assertEquals("Mitra", recreatedStore.resetName())
        assertEquals("Mitra", AssistantProfileStore(preferences).assistantName())

        val teluguChange = firstStore.adoptNameFrom("Inka nunchi nee peru Bujji")
        assertEquals("Bujji", teluguChange?.newName)
        firstStore.resetName()
        assertEquals(null, firstStore.adoptNameFrom("Inka nunchi coffee tagudam"))
        assertEquals("Mitra", firstStore.assistantName())
    }
}
