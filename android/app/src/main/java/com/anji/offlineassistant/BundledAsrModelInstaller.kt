package com.anji.offlineassistant

import android.content.Context
import java.io.File

/**
 * Installs the multilingual Whisper model shipped in the APK into private app storage.
 * This is a local asset copy: no network access, picker, or user-supplied folder is used.
 */
internal object BundledAsrModelInstaller {
    fun ensureInstalled(context: Context): File {
        val target = File(context.filesDir, "speech-models/whisper-multilingual")
        if (isValid(target)) return target

        ModelDirectoryInstaller.install(
            target,
            populate = { staging ->
                listOf("encoder.onnx", "decoder.onnx", "tokens.txt").forEach { name ->
                    context.assets.open("speech-model/whisper-multilingual/$name").use { input ->
                        File(staging, name).outputStream().use { output ->
                            input.copyTo(output, 64 * 1024)
                        }
                    }
                }
            },
            validate = { staging ->
                require(isValid(staging)) {
                    "The APK-bundled Whisper model is incomplete or does not support Telugu and English."
                }
                SherpaOfflineAsr(context, staging).use { validator ->
                    require(validator.initialize("en-IN", autoDetect = true)) {
                        "The APK-bundled multilingual Whisper model could not be initialized."
                    }
                }
            }
        )
        check(isValid(target)) { "The bundled Whisper model was not installed correctly." }
        return target
    }

    private fun isValid(directory: File): Boolean {
        if (!listOf("encoder.onnx", "decoder.onnx", "tokens.txt")
                .all { File(directory, it).isFile && File(directory, it).length() > 0L }) return false
        return try {
            WhisperLanguageSupport.isOfficialMultilingualWhisperTinyVocabulary(File(directory, "tokens.txt").readText())
        } catch (_: Exception) {
            false
        }
    }
}
