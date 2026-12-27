package com.anji.offlineassistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AssistantLanguageCommandTest {
    @Test
    fun recognizesTeluguEnglishAndTenglishVoiceCommands() {
        assertEquals("te-IN", AssistantLanguageCommand.parse("Telugu lo matladu")?.localeTag)
        assertEquals("en-IN", AssistantLanguageCommand.parse("speak in English")?.localeTag)
        assertEquals("Tenglish", AssistantLanguageCommand.parse("Tenglish lo cheppu")?.label)
        assertEquals("tenglish", AssistantLanguageCommand.parse("Tenglish lo cheppu")?.replyStyle)
    }

    @Test
    fun supportsTeluguScriptAndDoesNotCaptureOrdinaryConversation() {
        assertEquals("te-IN", AssistantLanguageCommand.parse("తెలుగులో మాట్లాడు")?.localeTag)
        assertNull(AssistantLanguageCommand.parse("I like speaking Telugu"))
        assertNull(AssistantLanguageCommand.parse("Tenglish is interesting"))
    }
}
