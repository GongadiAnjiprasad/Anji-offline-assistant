package com.anji.offlineassistant

import android.content.Context
import java.io.File

/** Installs the English Piper VITS voice and its phonemizer from APK assets. */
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
                copyAssetTree(context, "speech-model/tts-vits-en/espeak-ng-data", File(staging, "espeak-ng-data"))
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

    private fun copyAssetTree(context: Context, assetPath: String, target: File) {
        val children = context.assets.list(assetPath).orEmpty()
        check(children.isNotEmpty()) { "English phonemizer asset directory is empty: $assetPath" }
        check(target.mkdirs() || target.isDirectory) { "Could not create phonemizer directory." }
        children.forEach { child ->
            val childAsset = "$assetPath/$child"
            val nested = context.assets.list(childAsset).orEmpty()
            if (nested.isNotEmpty()) copyAssetTree(context, childAsset, File(target, child))
            else context.assets.open(childAsset).use { input ->
                File(target, child).outputStream().use { input.copyTo(it, 64 * 1024) }
            }
        }
    }

    private fun isComplete(directory: File): Boolean =
        File(directory, "model.onnx").let { it.isFile && it.length() > 1_000_000L } &&
        File(directory, "tokens.txt").let { it.isFile && it.length() > 100L } &&
        File(directory, "lexicon.txt").let { it.isFile && it.length() > 1_000_000L } &&
        File(directory, "espeak-ng-data").isDirectory &&
        File(directory, "mitra-tts.properties").let { it.isFile && it.readText().contains("language=en") }
}
