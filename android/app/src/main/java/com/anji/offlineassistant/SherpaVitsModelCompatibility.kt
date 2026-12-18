package com.anji.offlineassistant

import java.io.File
import java.util.Locale
import java.util.Properties

/** File-layout and declared-language gate for user-imported Sherpa VITS models. */
internal object SherpaVitsModelCompatibility {
    data class Files(val model: File, val tokens: File, val lexicon: File?)

    fun resolve(modelDirectory: File, requiredLanguage: String? = null): Files {
        require(modelDirectory.isDirectory) { "Select a TTS model folder." }
        val models = modelDirectory.listFiles()
            ?.filter { it.isFile && it.extension.equals("onnx", true) }
            .orEmpty()
        require(models.size == 1) { "TTS folder must contain exactly one VITS .onnx model; found ${models.size}." }

        if (requiredLanguage?.substringBefore("-")?.lowercase(Locale.ROOT) == "te") {
            val metadata = File(modelDirectory, "mitra-tts.properties")
            require(metadata.isFile) {
                "Telugu TTS needs mitra-tts.properties declaring language=te and engine=sherpa-onnx-vits."
            }
            val properties = Properties().apply { metadata.inputStream().use { load(it) } }
            require(properties.getProperty("language")?.trim()?.equals("te", true) == true) {
                "The imported VITS model is not declared as Telugu (language=te)."
            }
            require(properties.getProperty("engine")?.trim()?.equals("sherpa-onnx-vits", true) == true) {
                "The Telugu model must declare engine=sherpa-onnx-vits."
            }
        }

        val tokens = File(modelDirectory, "tokens.txt")
        require(tokens.isFile && tokens.length() > 0L) { "TTS folder must contain tokens.txt." }
        val lexicon = File(modelDirectory, "lexicon.txt").takeIf { it.isFile && it.length() > 0L }
        return Files(models.single(), tokens, lexicon)
    }
}
