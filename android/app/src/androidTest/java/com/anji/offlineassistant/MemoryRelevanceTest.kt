package com.anji.offlineassistant

import org.junit.Assert.assertTrue
import org.junit.Test

class MemoryRelevanceTest {
    @Test
    fun teluguScriptQueryFindsEnglishAndTenglishJobNotes() {
        assertTrue(MemoryRelevance.score("ఉద్యోగం", "I was searching for a job in Hyderabad") > 0)
        assertTrue(MemoryRelevance.score("పని", "My career and work plans") > 0)
    }

    @Test
    fun englishQueryFindsTeluguScriptNotes() {
        assertTrue(MemoryRelevance.score("wedding", "మన పెళ్లి వీడియో ప్రాజెక్ట్") > 0)
        assertTrue(MemoryRelevance.score("salary", "నా జీతం మరియు ఆదాయం") > 0)
    }

    @Test
    fun unrelatedConceptsDoNotMatch() {
        assertTrue(MemoryRelevance.score("ఉద్యోగం", "phone battery status") == 0)
    }
}
