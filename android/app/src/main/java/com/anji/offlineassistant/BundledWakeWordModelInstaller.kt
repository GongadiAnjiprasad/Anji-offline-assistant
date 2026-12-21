package com.anji.offlineassistant

import android.content.Context
import com.anji.offlineassistant.semantic.sentencepiece.SentencePieceTokenizer
import java.io.File
import java.io.FileOutputStream

/**
 * Installs the wake-word model shipped inside the APK. This never uses the network
 * and atomically preserves an existing working model if validation fails.
 */
internal object BundledWakeWordModelInstaller {
    private const val ASSET_ROOT = "wake-word"
    private const val KEYWORD_SCORE = ":3.5"
    private const val KEYWORD_THRESHOLD = "#0.05"
    private val requiredAssets = listOf(
        "encoder-epoch-12-avg-2-chunk-16-left-64.int8.onnx",
        "decoder-epoch-12-avg-2-chunk-16-left-64.onnx",
        "joiner-epoch-12-avg-2-chunk-16-left-64.int8.onnx",
        "tokens.txt"
    )

    fun ensureInstalled(context: Context): File {
        val target = File(context.filesDir, "wake-word/english-kws")
        if (isCurrentModel(target)) return target

        ModelDirectoryInstaller.install(
            target,
            populate = { staging ->
                requiredAssets.forEach { name ->
                    context.assets.open("$ASSET_ROOT/$name").use { input ->
                        FileOutputStream(File(staging, name)).use { output ->
                            input.copyTo(output, 64 * 1024)
                        }
                    }
                }
                val tokenizer = context.assets.open("$ASSET_ROOT/bpe.model").use(SentencePieceTokenizer::load)
                val keywordLines = listOf("MITRA", "HEY MITRA", "MEETRA", "MEET RA", "HEY MEETRA", "HEY MEET RA").map { phrase ->
                    val pieces = tokenizer.encode(phrase).map { it.piece() }
                    require(pieces.isNotEmpty() && pieces.none { it.isBlank() }) {
                        "The bundled tokenizer could not encode wake phrase: $phrase"
                    }
                    pieces.joinToString(" ") + " $KEYWORD_SCORE $KEYWORD_THRESHOLD @MITRA"
                }
                File(staging, "keywords.txt").writeText(
                    keywordLines.joinToString("\n", postfix = "\n"),
                    Charsets.UTF_8
                )
            },
            validate = { staging ->
                require(WakeWordModelFiles.isComplete(staging)) {
                    "The bundled wake-word model is incomplete."
                }
                require(WakeWordKeywordSupport.containsValidMitraKeyword(
                    File(staging, "keywords.txt").readText(Charsets.UTF_8),
                    File(staging, "tokens.txt").readText(Charsets.UTF_8)
                )) { "The bundled model could not create a valid Mitra keyword." }
                SherpaWakeWordDetector(staging).validateModel()
            }
        )
        return target
    }

    private fun isCurrentModel(directory: File): Boolean {
        if (!SherpaWakeWordDetector(directory).isModelInstalled) return false
        val keywords = try {
            File(directory, "keywords.txt").readText(Charsets.UTF_8)
        } catch (_: Exception) {
            return false
        }
        return keywords.lineSequence().all { line ->
            line.isBlank() || (line.contains(KEYWORD_SCORE) && line.contains(KEYWORD_THRESHOLD))
        }
    }
}
