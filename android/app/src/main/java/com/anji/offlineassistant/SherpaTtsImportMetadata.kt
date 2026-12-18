package com.anji.offlineassistant

import java.io.File

/** Writes a language declaration only after the user explicitly confirms a Telugu voice. */
internal object SherpaTtsImportMetadata {
    fun ensureTeluguDeclaration(directory: File, userConfirmed: Boolean) {
        val manifest = File(directory, "mitra-tts.properties")
        if (manifest.exists()) return
        require(userConfirmed) {
            "Confirm that the selected Sherpa-ONNX VITS model is Telugu before importing it."
        }
        manifest.writeText("language=te\nengine=sherpa-onnx-vits\n")
    }
}