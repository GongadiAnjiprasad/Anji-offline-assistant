package com.anji.offlineassistant

import android.content.Context
import java.io.File

/**
 * Installs the Telugu Sherpa-ONNX VITS voice bundled in the APK.
 * No folder picker, runtime download, or network access is used on-device.
 */
internal object BundledTtsModelInstaller {
    fun ensureInstalled(context: Context): File {
        val target = File(context.filesDir, "speech-models/tts-vits")
        if (isComplete(target)) return target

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
