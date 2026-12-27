package com.anji.offlineassistant

import java.util.Locale

/** The language style Mitra should use for the current conversational turn. */
internal enum class ConversationStyle { TELUGU, ENGLISH, TENGLISH }

/**
 * Small, deterministic language-style router for Telugu script, English and
 * Romanized Telugu/English code-mix. It does not rewrite the user's message.
 * The selected language remains the fallback when there is no explicit cue.
 */
internal object ConversationLanguageRouter {
    private val teluguScript = Regex("[\\u0C00-\\u0C7F]")

    // Word boundaries are ASCII-only deliberately: these markers are Latin-script
    // cues, and this avoids treating an English word containing "ni" as Telugu.
    private val markers = listOf(
        "ni", "ki", "lo", "loki", "ga", "unda", "undi", "undhi", "untundi", "untadhi",
        "chey", "cheyyu", "cheyyandi", "cheppu", "cheppandi", "chesanu", "chestha",
        "naaku", "nenaku", "nenu", "nuvvu", "nee", "naa", "manam", "manaku",
        "em", "enta", "ela", "eppudu", "ikkada", "kkada", "appudu", "ippudu",
        "repu", "nedu", "mawa", "rey", "saradaga", "navvinchu", "matladu",
        "matladatha", "kavali", "undali", "cheyyadam", "cheyyali", "vachindi",
        "vachindhi", "unnanu", "unnaru", "unna", "namaskaram"
    )
    private val strongMarkers = setOf(
        "cheyyandi", "cheppu", "cheppandi", "naaku", "nenaku", "nenu", "nuvvu",
        "em", "enta", "ela", "mawa", "rey", "saradaga", "navvinchu", "matladu",
        "kavali", "undali", "vachindi", "vachindhi", "repu", "nedu", "namaskaram"
    )
    private val markerRegex = markers.joinToString("|") { Regex.escape(it) }.let { alternatives ->
        Regex("(?i)(?<![A-Za-z0-9])(?:$alternatives)(?![A-Za-z0-9])")
    }

    fun detect(raw: String, preferredLanguage: String = "en-IN"): ConversationStyle {
        val text = raw.trim()
        if (text.isEmpty()) return fallback(preferredLanguage)
        if (teluguScript.containsMatchIn(text)) return ConversationStyle.TELUGU

        val found = markerRegex.findAll(text).map { it.value.lowercase(Locale.ROOT) }.toList()
        if (found.any { it in strongMarkers } || found.size >= 2) {
            return ConversationStyle.TENGLISH
        }
        return fallback(preferredLanguage)
    }

    fun replyInstruction(raw: String, preferredLanguage: String = "en-IN"): String =
        when (detect(raw, preferredLanguage)) {
            ConversationStyle.TELUGU ->
                "Reply in natural Telugu script, matching the user's language. Use English loanwords only when they fit naturally."
            ConversationStyle.TENGLISH ->
                "Reply in natural Romanized Telugu/English code-mix (Tenglish), matching the user's casual style. Keep it conversational and do not switch to formal Telugu script unless asked."
            ConversationStyle.ENGLISH ->
                "Reply in natural English, matching the user's language."
        }

    private fun fallback(preferredLanguage: String): ConversationStyle = when {
        // Check the longer Tenglish tag before the generic Telugu "te" prefix:
        // "teng-IN" also starts with "te" and must not be classified as Telugu.
        preferredLanguage.substringBefore('-').equals("teng", ignoreCase = true) ||
            preferredLanguage.substringBefore('-').equals("tenglish", ignoreCase = true) -> ConversationStyle.TENGLISH
        preferredLanguage.startsWith("te", ignoreCase = true) -> ConversationStyle.TELUGU
        else -> ConversationStyle.ENGLISH
    }
}
