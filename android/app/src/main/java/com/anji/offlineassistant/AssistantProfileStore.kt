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
            Regex("""(?i)\binka nunchi\s+nee peru\s+([\p{L}][\p{L}\p{N}_-]{1,23})\b""")
        )
        val match = patterns.firstNotNullOfOrNull { it.find(userText.trim()) } ?: return null
        val name = match.groupValues[1].trim().trim('-', '_')
        if (name.length !in 2..24) return null
        preferences.edit().putString(KEY_ASSISTANT_NAME, name).apply()
        return NameChange(name, "Okay! From now on, call me $name. The friendship stays the same! 😎")
    }

    fun resetName(): String {
        preferences.edit().remove(KEY_ASSISTANT_NAME).apply()
        return AssistantIdentity.NAME
    }

    fun personaInstructions(language: String, userText: String? = null): String {
        val base = AssistantIdentity.personaInstructions(
            language,
            assistantName(),
            preferences.getString("user_display_name", null)
        )
        if (userText.isNullOrBlank()) return base
        val preferredStyle = preferences.getString("reply_style", null)
        val routingLanguage = when {
            language.startsWith("te", ignoreCase = true) -> "te-IN"
            preferredStyle == "tenglish" -> "teng-IN"
            preferredStyle == "telugu" -> "te-IN"
            preferredStyle == "english" -> "en-IN"
            else -> language
        }
        return base + "\n" + ConversationLanguageRouter.replyInstruction(userText, routingLanguage)
    }

    companion object {
        private const val KEY_ASSISTANT_NAME = "assistant_display_name"
    }
}
