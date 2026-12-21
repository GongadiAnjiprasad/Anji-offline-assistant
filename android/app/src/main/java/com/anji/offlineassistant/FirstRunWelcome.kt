package com.anji.offlineassistant

import java.util.Locale

/** First-run onboarding copy and conservative local name extraction. */
internal object FirstRunWelcome {
    fun greeting(language: String): String =
        if (language.startsWith("te")) {
            "నమస్కారం! నేను మిత్రా. నీ కొత్త ఏఐ స్నేహితుడిని… లేదా నీ కొత్త బాస్ అనుకోవచ్చా? సరే, బాస్ నువ్వే! మరి నీ పేరు ఏంటి? నీ పేరు ఈ ఫోన్‌లోనే గుర్తుపెట్టుకుంటాను."
        } else {
            "Welcome! I'm Mitra, your new AI buddy… or should I say your new boss? 😄 Just kidding — you're the Boss! What's your name? I'll remember it only on this device."
        }

    fun confirmation(name: String, language: String): String =
        if (language.startsWith("te")) {
            "నిన్ను కలవడం సంతోషంగా ఉంది, $name! ఇక నుంచి మనం తెలుగు, ఇంగ్లీష్ లేదా టెంగ్లిష్‌లో మాట్లాడుకుందాం. సిద్ధమా?"
        } else {
            "Nice to meet you, $name! We can chat in Telugu, English or Tenglish from now on. Ready?"
        }

    /** Accept a clearly introduced name or a short standalone name; reject common non-answers. */
    fun extractName(raw: String): String? {
        val value = raw.trim().trim('.', '!', '?', ',')
        if (value.isBlank()) return null
        val rawNormalized = value.lowercase(Locale.ROOT)
        if (rawNormalized in setOf("i don't know", "don't know", "i do not know", "not sure", "no idea", "yes", "yeah", "yep", "okay", "ok", "sure", "fine", "good", "ready", "boss", "skip", "unknown", "not now", "later")) return null
        val explicitPatterns = listOf(
            Regex("""(?i)^(?:my name is|i am|i'm|call me)\s+(.+)$"""),
            Regex("""(?i)^(?:naa peru|na peru|naperu|nenu)\s+(.+)$"""),
            Regex("""^(?:నా పేరు)\s*(.+)$""")
        )
        val candidate = explicitPatterns.firstNotNullOfOrNull { it.find(value)?.groupValues?.get(1) }
            ?: value.takeIf { it.split(Regex("""\s+""")).size <= 2 }
            ?: return null
        val name = candidate.trim().trim('.', '!', '?', ',')
            .replace(Regex("""(?i)\s+(please|andi|anna|bro)$"""), "")
            .split(Regex("""\s+""")).take(2).joinToString(" ")
        val normalized = name.lowercase(Locale.ROOT)
        if (normalized in setOf("skip", "unknown", "no", "none", "don't know", "i don't know", "not now", "later")) return null
        if (name.length !in 2..40) return null
        if (!Regex("""^[\p{L}\p{M}][\p{L}\p{M}'’.-]*(?:\s+[\p{L}\p{M}][\p{L}\p{M}'’.-]*)?$""").matches(name)) return null
        return name
    }
}
