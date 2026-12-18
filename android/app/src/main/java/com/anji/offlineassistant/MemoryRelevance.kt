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
        "pelli wedding marriage vivaham kalyanam పెళ్లి వివాహం కళ్యాణం",
        "job work employment career udhyogam udyogam pani ఉద్యోగం వృత్తి పని",
        "family kutumbam intivallu parents amma nanna కుటుంబం తల్లిదండ్రులు అమ్మ నాన్న",
        "home house illu intlo residence ఇల్లు ఇంట్లో",
        "money dabbu salary income earnings డబ్బు జీతం ఆదాయం",
        "friend snehithudu snehithuralu dosth స్నేహితుడు స్నేహితురాలు",
        "phone mobile cellphone device ఫోన్ మొబైల్",
        "food tindi bhojanam meal ఆహారం భోజనం తిండి",
        "travel trip journey yatra prayanam ప్రయాణం యాత్ర",
        "study education chaduvu learning చదువు విద్య",
        "business company vyaparam వ్యాపారం కంపెనీ",
        "health aarogyam doctor hospital",
        "video editing edit premiere montage వీడియో ఎడిటింగ్",
        "memory gurthupettuko gurthunchuko remember జ్ఞాపకం జ్ఞాపకాలు గుర్తు"
    )
    private val conceptByWord: Map<String, String> = synonymGroups.flatMapIndexed { index, group ->
        group.split(' ').map { it to "concept$index" }
    }.toMap()

    // Telugu vowel signs are Unicode combining marks (p{M}), not letters.
    // Keep them attached to their base letters or Telugu words split and fail lookup.
    fun tokens(text: String): Set<String> =
        Regex("[\\p{L}\\p{M}\\p{N}]+").findAll(text.lowercase(Locale.ROOT))
            .map { it.value }
            .filter { it.length > 1 && it !in stopWords }
            .flatMap { word -> sequenceOf(word, conceptByWord[word]).filterNotNull() }
            .toSet()

    /** Expands query terms to locally curated English/Tenglish/Telugu equivalents. */
    fun searchTerms(query: String): Set<String> {
        val raw = tokens(query)
        val concepts = raw.filter { it.startsWith("concept") }.toSet()
        val expanded = synonymGroups.flatMapIndexed { index, group ->
            if ("concept$index" in concepts) group.split(' ') else emptyList()
        }
        return (raw.filterNot { it.startsWith("concept") } + expanded)
            .filter { it.length > 1 && it !in stopWords }.toSet()
    }

    fun score(query: String, body: String): Int {
        val queryTokens = tokens(query)
        if (queryTokens.isEmpty()) return 0
        val overlap = queryTokens.intersect(tokens(body))
        return overlap.sumOf { if (it.startsWith("concept")) 2 else 5 }
    }
}
