package com.anji.offlineassistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MemoryQueryExpansionTest {
    @Test
    fun alwaysKeepsOriginalQueryAndAcceptsMultilingualSuggestions() {
        val result = MemoryQueryExpansion.parse(
            """["job in Telugu","ఉద్యోగం","udyogam"]""",
            "career"
        )
        assertEquals(listOf("career", "job in Telugu", "ఉద్యోగం", "udyogam"), result)
    }

    @Test
    fun malformedModelOutputFallsBackToOriginalQuery() {
        assertEquals(listOf("my old project"), MemoryQueryExpansion.parse("not JSON", "my old project"))
    }

    @Test
    fun removesDuplicatesAndBoundsNumberAndLengthOfSuggestions() {
        val long = "x".repeat(121)
        val raw = """["Career","career","${long}","job","work","employment","ఉద్యోగం","udyogam","career plan"]"""
        val result = MemoryQueryExpansion.parse(raw, "career")
        assertEquals("career", result.first())
        assertEquals(7, result.size)
        assertTrue(result.none { it.length > 120 })
    }

    @Test
    fun blankOriginalQueryReturnsNoSuggestions() {
        assertTrue(MemoryQueryExpansion.parse("""["job"]""", "  ").isEmpty())
    }
}
