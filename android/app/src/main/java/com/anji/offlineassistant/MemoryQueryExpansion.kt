package com.anji.offlineassistant

import org.json.JSONArray
import java.util.Locale

/**
 * Strictly bounds local-model memory query suggestions before they reach SQLite.
 * The original query is always retained; model output can only add search terms.
 */
internal object MemoryQueryExpansion {
    fun parse(raw: String, originalQuery: String): List<String> {
        val original = originalQuery.trim().take(240)
        if (original.isBlank()) return emptyList()
        val cleaned = raw.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val suggestions = try {
            val values = JSONArray(cleaned)
            (0 until values.length()).mapNotNull { index ->
                values.optString(index).trim().takeIf { it.isNotBlank() && it.length <= 120 }
            }
        } catch (_: Exception) {
            emptyList()
        }
        val seen = mutableSetOf(original.lowercase(Locale.ROOT))
        val result = mutableListOf(original)
        suggestions.forEach { item ->
            val normalized = item.lowercase(Locale.ROOT)
            if (normalized !in seen && result.size < 8) {
                seen += normalized
                result += item
            }
        }
        return result
    }
}
