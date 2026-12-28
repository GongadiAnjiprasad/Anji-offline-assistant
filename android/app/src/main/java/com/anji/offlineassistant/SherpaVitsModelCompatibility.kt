package com.anji.offlineassistant

import java.io.File
import java.util.Locale
import java.util.Properties

/** File-layout and declared-language gate for user-imported Sherpa VITS models. */
internal object SherpaVitsModelCompatibility {
    data class Files(
        val model: File,
        val tokens: File,
        val lexicon: File?,
        val dataDir: File?,
        val speakerId: Int = 0
    )

    fun resolve(modelDirectory: File, requiredLanguage: String? = null): Files {
        require(modelDirectory.isDirectory) { "Select a TTS model folder." }
        val models = modelDirectory.listFiles()
            ?.filter { it.isFile && it.extension.equals("onnx", true) }
            .orEmpty()
        require(models.size == 1) { "TTS folder must contain exactly one VITS .onnx model; found ${models.size}." }

        val requestedLanguage = requiredLanguage?.substringBefore("-")?.lowercase(Locale.ROOT)
        val metadata = File(modelDirectory, "mitra-tts.properties")
        val properties = Properties().apply {
            if (metadata.isFile) metadata.inputStream().use { load(it) }
        }
        if (requestedLanguage == "te") {
            require(metadata.isFile) {
                "Telugu TTS needs mitra-tts.properties declaring language=te and engine=sherpa-onnx-vits."
            }
        }
        if (metadata.isFile) {
            val declaredLanguage = properties.getProperty("language")?.trim()?.lowercase(Locale.ROOT)
            require(declaredLanguage in setOf("te", "en")) {
                "TTS metadata must declare a supported language: language=te or language=en."
            }
            if (requestedLanguage != null) {
                require(declaredLanguage == requestedLanguage) {
                    "This TTS model declares language=$declaredLanguage but the app is set to $requestedLanguage."
                }
            }
            require(properties.getProperty("engine")?.trim()?.equals("sherpa-onnx-vits", true) == true) {
                "The TTS model must declare engine=sherpa-onnx-vits."
            }
        }

        val speakerIdValue = properties.getProperty("speakerId")?.trim()
        val speakerId = speakerIdValue?.toIntOrNull()
        require(speakerIdValue == null || speakerId != null && speakerId >= 0) {
            "TTS speakerId must be a non-negative integer when provided."
        }

        val tokens = File(modelDirectory, "tokens.txt")
        require(tokens.isFile && tokens.length() > 0L) { "TTS folder must contain tokens.txt." }
        val lexicon = File(modelDirectory, "lexicon.txt").takeIf { it.isFile && it.length() > 0L }
        val dataDir = File(modelDirectory, "espeak-ng-data").takeIf { it.isDirectory }
        return Files(models.single(), tokens, lexicon, dataDir, speakerId ?: 0)
    }
}
