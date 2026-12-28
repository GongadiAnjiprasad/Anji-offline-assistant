package com.anji.offlineassistant

import android.content.Context
import java.io.File

/** Installs the English Piper VITS voice and its sherpa-onnx 2.x pronunciation lexicon. */
internal object BundledEnglishTtsModelInstaller {
    fun ensureInstalled(context: Context): File {
        val target = File(context.filesDir, "speech-models/tts-vits-en")
        if (isComplete(target)) return target
        ModelDirectoryInstaller.install(
            target,
            populate = { staging ->
                context.assets.open("speech-model/tts-vits-en/model.onnx").use { input ->
                    File(staging, "model.onnx").outputStream().use { input.copyTo(it, 64 * 1024) }
                }
                context.assets.open("speech-model/tts-vits-en/tokens.txt").use { input ->
                    File(staging, "tokens.txt").outputStream().use { input.copyTo(it, 64 * 1024) }
                }
                context.assets.open("speech-model/tts-vits-en/lexicon.txt").use { input ->
                    File(staging, "lexicon.txt").outputStream().use { input.copyTo(it, 64 * 1024) }
                }
                context.assets.open("speech-model/tts-vits-en/mitra-tts.properties").use { input ->
                    File(staging, "mitra-tts.properties").outputStream().use { input.copyTo(it) }
                }
            },
            validate = { staging ->
                require(isComplete(staging)) { "The bundled English offline voice is incomplete." }
                SherpaOfflineTts().use { validator ->
                    validator.initialize(staging, "en-IN")
                    require(validator.isReady) { "The bundled English offline voice did not initialize." }
                    val generated = validator.generateSamplesForTest("Hello Mitra")
                    require(generated.first.isNotEmpty()) { "The bundled English offline voice initialized but generated no audio." }
                }
            }
        )
        check(isComplete(target)) { "The bundled English offline voice was not installed." }
        return target
    }

    private fun isComplete(directory: File): Boolean =
        File(directory, "model.onnx").let { it.isFile && it.length() > 1_000_000L } &&
        File(directory, "tokens.txt").let { it.isFile && it.length() > 100L } &&
        File(directory, "lexicon.txt").let { it.isFile && it.length() > 1_000_000L } &&
        File(directory, "mitra-tts.properties").let {
            it.isFile && it.readText().contains("language=en") && it.readText().contains("speakerId=351")
        }
}
