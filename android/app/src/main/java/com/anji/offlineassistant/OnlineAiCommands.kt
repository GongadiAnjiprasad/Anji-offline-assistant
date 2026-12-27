package com.anji.offlineassistant

import java.util.Locale

/** Voice/text commands for the optional online settings surface. */
internal object OnlineAiCommands {
    private val settingsPhrases = setOf(
        "ai settings", "online ai", "online ai settings", "online settings",
        "online ai setup", "cloud ai settings", "cloud settings"
    )
    private val disablePhrases = setOf(
        "offline ai", "ai offline", "local only", "disable online ai",
        "offline mode", "ఆఫ్లైన్ ai"
    )

    fun isSettings(raw: String): Boolean = normalize(raw) in settingsPhrases
    fun isDisable(raw: String): Boolean = normalize(raw) in disablePhrases

    private fun normalize(raw: String): String = raw.trim()
        .replace(Regex("[!?.,]+$"), "")
        .replace(Regex("\\s+"), " ")
        .lowercase(Locale.ROOT)
}
