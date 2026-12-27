package com.anji.offlineassistant

import java.util.Locale

/** Local voice/text entry point for the optional setup hub. */
internal object GuidedSetupCommands {
    private val phrases = setOf(
        "guided setup", "setup", "setup permissions", "setup & permissions", "permissions setup",
        "సెటప్", "అనుమతులు"
    )

    fun matches(raw: String): Boolean = TenglishCommandNormalizer.normalize(raw)
        .trim()
        .replace(Regex("[!?.,]+$"), "")
        .replace(Regex("\\s+"), " ")
        .lowercase(Locale.ROOT) in phrases
}
