package com.anji.offlineassistant

import java.util.Locale

/**
 * Lightweight offline concept expansion for Telugu/Tenglish and English recall.
 * This is synonym-assisted lexical retrieval, not a neural embedding model.
 */
internal object MemoryRelevance {
    private val stopWords = setOf(
        "a", "an", "the", "is", "are", "was", "were", "do", "does", "did", "what", "when",
        "where", "which", "who", "how", "to", "of", "for", "in", "on", "and", "or", "it",
        "that", "this", "about", "with", "from", "my", "me", "i", "you", "your", "we",
        "manam", "nenu", "na", "naaku", "nee", "ni", "cheppu", "gurthu", "gurthunda",
        "appudu", "matladam", "em", "enti", "undhi", "undi", "unna", "chesam", "chesanu"
    )
    private val synonymGroups = listOf(
        "pelli wedding marriage vivaham kalyanam",
        "job work employment career udhyogam udyogam pani",
        "family kutumbam intivallu parents amma nanna",
        "home house illu intlo residence",
        "money dabbu salary income earnings",
        "friend snehithudu snehithuralu dosth",
        "phone mobile cellphone device",
        "food tindi bhojanam meal",
        "travel trip journey yatra prayanam",
        "study education chaduvu learning",
        "business company vyaparam",
        "health aarogyam doctor hospital",
        "video editing edit premiere montage",
        "memory gurthupettuko gurthunchuko remember"
    )
    private val conceptByWord: Map<String, String> = synonymGroups.flatMapIndexed { index, group ->
        group.split(' ').map { it to "concept$index" }
    }.toMap()

    fun tokens(text: String): Set<String> =
        Regex("[\\p{L}\\p{N}]+").findAll(text.lowercase(Locale.ROOT))
            .map { it.value }
            .filter { it.length > 1 && it !in stopWords }
            .flatMap { word -> sequenceOf(word, conceptByWord[word]).filterNotNull() }
            .toSet()

    fun score(query: String, body: String): Int {
        val queryTokens = tokens(query)
        if (queryTokens.isEmpty()) return 0
        val overlap = queryTokens.intersect(tokens(body))
        return overlap.sumOf { if (it.startsWith("concept")) 2 else 5 }
    }
}
