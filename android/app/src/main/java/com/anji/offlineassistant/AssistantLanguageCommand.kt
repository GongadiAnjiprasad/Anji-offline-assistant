package com.anji.offlineassistant

import java.util.Locale

/** Explicit voice commands for switching the offline reply language without a visible selector. */
internal object AssistantLanguageCommand {
    data class Selection(val localeTag: String, val label: String, val reply: String, val replyStyle: String)

    private val choices = listOf(
        Selection("te-IN", "Telugu", "ఇక నుంచి తెలుగులో మాట్లాడతాను.", "telugu"),
        Selection("en-IN", "English", "I’ll speak in English from now on.", "english"),
        Selection("en-IN", "Tenglish", "Okay, Tenglish lo natural ga matladta.", "tenglish")
    )

    fun parse(raw: String): Selection? {
        val value = raw.trim().lowercase(Locale.ROOT)
            .replace(Regex("[!?.,]+$"), "")
            .replace(Regex("\\s+"), " ")
        return when (value) {
            "telugu", "speak in telugu", "switch to telugu", "language telugu",
            "telugu lo matladu", "telugu lo maatlaadu", "తెలుగులో మాట్లాడు", "తెలుగు లో మాట్లాడు" -> choices[0]
            "english", "speak in english", "switch to english", "language english",
            "english lo matladu", "english lo cheppu", "ఇంగ్లీషులో మాట్లాడు" -> choices[1]
            "tenglish", "speak in tenglish", "switch to tenglish", "language tenglish",
            "tenglish lo matladu", "tenglish lo cheppu" -> choices[2]
            else -> null
        }
    }
}
