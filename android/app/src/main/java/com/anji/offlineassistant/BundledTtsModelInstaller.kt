package com.anji.offlineassistant

import android.content.Context
import java.io.File

/**
 * Resolves the Telugu Sherpa-ONNX VITS voice used by the app.
 *
 * Full builds install the voice bundled in APK assets. Lite builds deliberately
 * omit those assets and use only a user-imported, validated private copy. No
 * runtime download or network access is used on-device.
 */
internal object BundledTtsModelInstaller {
    private fun targetDirectory(context: Context): File =
        File(context.filesDir, "speech-models/tts-vits")

    /** Returns a complete user-imported model directory, if one is available. */
    fun importedModelDirectory(context: Context): File? {
        val target = targetDirectory(context)
        return if (isComplete(target)) target else null
    }

    fun ensureInstalled(context: Context): File {
        val target = targetDirectory(context)
        // An imported model takes precedence in every variant. In lite it is the
        // only way to obtain bundled-style Sherpa Telugu synthesis without assets.
        if (isComplete(target)) return target
        if (!BuildConfig.BUNDLED_TELUGU_TTS_ENABLED) {
            throw IllegalStateException(
                "Lite builds do not bundle Telugu neural TTS. Import a compatible VITS voice or use an offline device voice."
            )
        }

        ModelDirectoryInstaller.install(
            target,
            populate = { staging ->
                listOf("model.onnx", "tokens.txt", "mitra-tts.properties").forEach { name ->
                    context.assets.open("speech-model/tts-vits/$name").use { input ->
                        File(staging, name).outputStream().use { output ->
                            input.copyTo(output, 64 * 1024)
                        }
                    }
                }
            },
            validate = { staging ->
                require(isComplete(staging)) { "The APK-bundled Telugu offline voice is incomplete." }
                SherpaOfflineTts().use { validator -> validator.initialize(staging, "te-IN") }
            }
        )
        check(isComplete(target)) { "The bundled Telugu offline voice was not installed correctly." }
        return target
    }

    private fun isComplete(directory: File): Boolean =
        File(directory, "model.onnx").let { it.isFile && it.length() > 1_000_000L } &&
            File(directory, "tokens.txt").let { it.isFile && it.length() > 0L } &&
            File(directory, "mitra-tts.properties").let { it.isFile && it.readText().contains("language=te") }
}
