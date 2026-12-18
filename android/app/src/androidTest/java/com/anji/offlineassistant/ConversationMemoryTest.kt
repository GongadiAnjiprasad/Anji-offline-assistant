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
        assertTrue(MemoryRelevance.tokens("what did we do about it").isEmpty())
    }

    @Test
    fun ftsIndexFindsTeluguAndTenglishSynonymMatches() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dbName = "memory_fts_${System.nanoTime()}.db"
        val memory = ConversationMemory(context, dbName)
        try {
            memory.add("user", "I am looking for a job in Hyderabad")
            memory.add("user", "పెళ్లి వీడియో కోసం plan చేద్దాం")
            memory.add("user", "My phone battery is low")
            assertTrue(memory.search("ఉద్యోగం", 10).any { it.text.contains("job", ignoreCase = true) })
            assertTrue(memory.search("wedding", 10).any { it.text.contains("పెళ్లి") })
            assertFalse(memory.search("wedding", 10).any { it.text.contains("battery", ignoreCase = true) })
        } finally {
            memory.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun ftsIndexRemainsConsistentAfterClear() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dbName = "memory_clear_${System.nanoTime()}.db"
        val memory = ConversationMemory(context, dbName)
        try {
            memory.add("user", "Remember my career plan")
            assertTrue(memory.search("career").isNotEmpty())
            memory.clear()
            assertTrue(memory.search("career").isEmpty())
        } finally {
            memory.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun semanticIndexRanksNearestVectorAndKeepsModelVersionsSeparate() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dbName = "memory_vector_${System.nanoTime()}.db"
        val memory = ConversationMemory(context, dbName)
        try {
            val jobId = memory.add("user", "I am looking for a job in Hyderabad")
            val weddingId = memory.add("user", "My wedding video project")
            assertEquals(2, memory.missingEmbeddings("multilingual-v1").size)
            memory.saveEmbedding(jobId, "multilingual-v1", floatArrayOf(0.98f, 0.2f))
            memory.saveEmbedding(weddingId, "multilingual-v1", floatArrayOf(0.1f, 0.99f))

            val results = memory.semanticSearch(floatArrayOf(1f, 0f), "multilingual-v1", 10)
            assertEquals(jobId, results.first().id)
            assertTrue(results.any { it.id == weddingId }.not())
            assertTrue(memory.semanticSearch(floatArrayOf(1f, 0f), "other-model", 10).isEmpty())
            // Both messages were indexed above, so no rows remain missing for this model.
            assertEquals(0, memory.missingEmbeddings("multilingual-v1").size)
            memory.clear()
            assertTrue(memory.semanticSearch(floatArrayOf(1f, 0f), "multilingual-v1").isEmpty())
        } finally {
            memory.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun localDatabaseSearchReturnsOriginalMatchingMessages() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dbName = "memory_test_${System.nanoTime()}.db"
        val memory = ConversationMemory(context, dbName)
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
            context.deleteDatabase(dbName)
        }
    }
}
