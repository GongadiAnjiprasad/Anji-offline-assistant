package com.anji.offlineassistant

import android.content.SharedPreferences

/**
 * Persistent, offline assistant persona settings.
 * The spoken wake phrase remains "Hey Mitra"; changing the conversational name
 * changes how the assistant introduces itself and is addressed, not the KWS model.
 */
internal class AssistantProfileStore(private val preferences: SharedPreferences) {
    data class NameChange(val newName: String, val reply: String)

    fun assistantName(): String =
        preferences.getString(KEY_ASSISTANT_NAME, AssistantIdentity.NAME)
            ?.takeIf { it.isNotBlank() } ?: AssistantIdentity.NAME

    fun adoptNameFrom(userText: String): NameChange? {
        val patterns = listOf(
            Regex("""(?i)\b(?:from now on )?(?:your name is|your name|call yourself|i(?:'m| am) calling you|i will call you)\s+([\p{L}][\p{L}\p{N}_-]{1,23})\b"""),
            Regex("""(?i)\b(?:nee peru|ninnu)\s+([\p{L}][\p{L}\p{N}_-]{1,23})(?:\s+(?:ani pilustha|ani pilustanu|ani pilusthaanu))?\b"""),
            Regex("""(?i)\b(?:from now on|inka nunchi)\s+(?:nee peru\s+)?([\p{L}][\p{L}\p{N}_-]{1,23})\b""")
        )
        val match = patterns.firstNotNullOfOrNull { it.find(userText.trim()) } ?: return null
        val name = match.groupValues[1].trim().trim('-', '_')
        if (name.length !in 2..24 || name.equals("Mitra", true) && userText.contains("your name", true).not()) return null
        preferences.edit().putString(KEY_ASSISTANT_NAME, name).apply()
        return NameChange(name, "Okay! From now on, call me $name. The friendship stays the same! 😎")
    }

    fun resetName(): String {
        preferences.edit().remove(KEY_ASSISTANT_NAME).apply()
        return AssistantIdentity.NAME
    }

    fun personaInstructions(language: String): String =
        AssistantIdentity.personaInstructions(language, assistantName())

    companion object {
        private const val KEY_ASSISTANT_NAME = "assistant_display_name"
    }
}
