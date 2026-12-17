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
        "old messages search chey" to "search memory",
        "agent tasks chupinchu" to "agent tasks",
        "agent tasklu chupinchu" to "agent tasks",
        "automation tasks chupinchu" to "agent tasks",
        "agent run chey" to "agent run",
        "approved task run chey" to "agent run",
    )


    /** Commands that must bypass conversational AI and reach deterministic task controls. */
    fun isAgentControlCommand(raw: String): Boolean {
        val value = normalize(raw).lowercase(Locale.ROOT)
        return value.startsWith("agent plan ") ||
            Regex("^agent (?:approve|cancel|retry) #?\\d+$", RegexOption.IGNORE_CASE).matches(value) ||
            Regex("^agent (?:status|run) #?\\d+$", RegexOption.IGNORE_CASE).matches(value) ||
            value in setOf("agent tasks", "show agent tasks", "automation tasks", "agent run", "run agent task", "execute approved task")
    }

    fun normalize(raw: String): String {
        val trimmed = raw.trim()
        val key = trimmed.lowercase(Locale.ROOT)
            .replace(Regex("[!?.,]+$"), "")
            .replace(Regex("\\s+"), " ")

        val statusControl = Regex(
            "^(?:agent\\s+)?(?:task\\s+)?status\\s+(?:cheppu\\s+)?#?(\\d+)$",
            RegexOption.IGNORE_CASE
        ).find(key)
        if (statusControl != null) return "agent status #${statusControl.groupValues[1]}"

        val runControl = Regex(
            "^(?:agent\\s+)?(?:approved\\s+)?(?:task\\s+)?run(?:\\s+chey)?\\s+#?(\\d+)$",
            RegexOption.IGNORE_CASE
        ).find(key)
        if (runControl != null) return "agent run #${runControl.groupValues[1]}"

        val taskControl = Regex(
            "^(?:agent\\s+)?(?:task\\s+)?(approve|cancel|retry)\\s+(?:chey|che|chesi)\\s*#?(\\d+)$",
            RegexOption.IGNORE_CASE
        ).find(key)
        if (taskControl != null) {
            val action = taskControl.groupValues[1].lowercase(Locale.ROOT)
            val id = taskControl.groupValues[2]
            return "agent $action #$id"
        }
        return aliases[key] ?: trimmed
    }
}
