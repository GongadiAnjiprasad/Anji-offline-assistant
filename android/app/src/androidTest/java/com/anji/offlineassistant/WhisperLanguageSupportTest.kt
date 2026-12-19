package com.anji.offlineassistant

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WhisperLanguageSupportTest {
    @Test
    fun acceptsMultilingualVocabularyWithEnglishAndTeluguTokens() {
        val tokens = """
            <|en|> 1
            <|te|> 2
            hello 3
            తెలుగు 4
        """.trimIndent()

        assertTrue(WhisperLanguageSupport.supportsTeluguEnglish(tokens))
    }

    @Test
    fun rejectsEnglishOnlyVocabulary() {
        val tokens = """
            <|en|> 1
            hello 2
        """.trimIndent()

        assertFalse(WhisperLanguageSupport.supportsTeluguEnglish(tokens))
    }

    @Test
    fun rejectsTeluguOnlyVocabulary() {
        val tokens = """
            <|te|> 1
            తెలుగు 2
        """.trimIndent()

        assertFalse(WhisperLanguageSupport.supportsTeluguEnglish(tokens))
    }

    @Test
    fun ignoresMalformedAndBlankLines() {
        val tokens = """
            
            malformed
            <|en|>
            <|te|> 4
        """.trimIndent()

        assertTrue(WhisperLanguageSupport.supportsTeluguEnglish(tokens))
    }
}
