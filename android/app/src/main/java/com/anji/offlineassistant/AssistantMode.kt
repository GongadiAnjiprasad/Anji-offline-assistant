package com.anji.offlineassistant

/** User-selectable response behaviour. Persist only the stable key, never a localized label. */
enum class AssistantMode(val key: String, val label: String, val speechEnabled: Boolean) {
    NORMAL("normal", "Normal", true),
    FAST("fast", "Fast / Direct", true),
    FOCUS("focus", "Focus", true),
    DRIVING("driving", "Driving", true),
    LEARNING("learning", "Learning", true),
    SILENT("silent", "Silent", false);

    companion object {
        fun fromStored(value: String?): AssistantMode =
            entries.firstOrNull { it.key == value?.trim()?.lowercase() } ?: NORMAL
    }
}

object AssistantModePolicy {
    fun instructions(mode: AssistantMode): String = when (mode) {
        AssistantMode.NORMAL ->
            "Mode: Normal. Be naturally conversational and helpful; use context and an appropriate level of detail."
        AssistantMode.FAST ->
            "Mode: Fast / Direct. Prioritize the requested action or answer. Be brief, skip unnecessary explanation, and ask only essential clarifying questions."
        AssistantMode.FOCUS ->
            "Mode: Focus. Keep replies concise and task-oriented. Avoid jokes, unrelated suggestions, follow-up chatter, and interruptions."
        AssistantMode.DRIVING ->
            "Mode: Driving. Use short, voice-friendly replies. Avoid long lists, complex instructions, visual-only directions, and distracting interaction. If a task needs visual attention, ask the user to stop safely first."
        AssistantMode.LEARNING ->
            "Mode: Learning. Explain concepts in clear steps, define unfamiliar terms, use a small example, and check understanding without overwhelming the user."
        AssistantMode.SILENT ->
            "Mode: Silent. Do not speak audio replies; keep responses available as text in the app. Do not announce that audio was played."
    }
}
