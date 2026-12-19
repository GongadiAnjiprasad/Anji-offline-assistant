package com.anji.offlineassistant

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WhisperLanguageSupportTest {
    @Test
    fun acceptsOfficialMultilingualWhisperTinyVocabularyFormat() {
        val tokens = (0 until 50_257).joinToString("\n") { id ->
            "${if (id == 0) "IQ==" else "YQ=="} $id"
        }
        assertTrue(WhisperLanguageSupport.isOfficialMultilingualWhisperTinyVocabulary(tokens))
    }

    @Test
    fun rejectsIncompleteOrEnglishOnlyVocabulary() {
        val tokens = """
            IQ== 0
            YQ== 1
            <|en|> 2
        """.trimIndent()
        assertFalse(WhisperLanguageSupport.isOfficialMultilingualWhisperTinyVocabulary(tokens))
    }

    @Test
    fun rejectsMalformedRowsAndNonSequentialIds() {
        val malformed = (0 until 50_257).joinToString("\n") { id ->
            "${if (id == 0) "IQ==" else "YQ=="} ${if (id == 100) 99999 else id}"
        }
        assertFalse(WhisperLanguageSupport.isOfficialMultilingualWhisperTinyVocabulary(malformed))
    }
}
