package com.anji.offlineassistant

import java.util.Locale

/**
 * Small deterministic alias layer for common Telugu written in Latin script.
 * It normalizes only explicit command phrases; free-form text is left untouched
 * for the local language model or conversation history.
 */
object TenglishCommandNormalizer {
    private val aliases = mapOf(
        "files chupinchu" to "list files",
        "filelu chupinchu" to "list files",
        "files open chey" to "browse files",
        "files folder select chey" to "browse files",
        "settings open chey" to "open settings",
        "wifi settings open chey" to "open wifi settings",
        "bluetooth settings open chey" to "open bluetooth settings",
        "notifications chupinchu" to "show notifications",
        "notification history chupinchu" to "show notification history",
        "notification history clear chey" to "clear notification history",
        "memory chupinchu" to "show memories",
        "memories chupinchu" to "show memories",
        "reminders chupinchu" to "show reminders",
        "battery entha undi" to "battery status",
        "battery entha undhi" to "battery status",
        "time entha" to "time",
        "ippudu time entha" to "time",
        "date entha" to "date",
        "na old conversations chupinchu" to "show memories",
        "old messages search chey" to "search memory"
    )

    fun normalize(raw: String): String {
        val trimmed = raw.trim()
        val key = trimmed.lowercase(Locale.ROOT)
            .replace(Regex("[!?.,]+$"), "")
            .replace(Regex("\\s+"), " ")
        return aliases[key] ?: trimmed
    }
}
