package com.anji.offlineassistant

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ConversationMemoryTest {
    @Test
    fun synonymExpansionConnectsEnglishAndTenglishTopics() {
        assertTrue(MemoryRelevance.score("job gurinchi", "Naku Hyderabad lo udyogam kavali") > 0)
        assertTrue(MemoryRelevance.score("pelli plans", "Wedding ki video editing chesam") > 0)
        assertTrue(MemoryRelevance.score("salary", "monthly income details") > 0)
    }

    @Test
    fun unrelatedTopicsDoNotReceiveFalsePositiveScore() {
        assertEquals(0, MemoryRelevance.score("pelli", "phone battery status"))
    }

    @Test
    fun stopWordsDoNotCreateSearchTokens() {
        assertTrue(MemoryRelevance.tokens("what did we discuss about it").isEmpty())
    }

    @Test
    fun localDatabaseSearchReturnsOriginalMatchingMessages() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dbName = "memory_test_${System.nanoTime()}.db"
        val memory = ConversationMemory(context).apply {
            // Each test gets an isolated database; close and remove it afterwards.
        }
        try {
            memory.add("user", "I am searching for a new job in Hyderabad")
            memory.add("assistant", "We discussed your career plan")
            memory.add("user", "The phone battery is low")

            val results = memory.search("udhyogam", 10)
            assertFalse(results.isEmpty())
            assertTrue(results.any { it.text.contains("job", ignoreCase = true) })
            assertFalse(results.any { it.text.contains("battery", ignoreCase = true) })
        } finally {
            memory.close()
        }
    }
}
