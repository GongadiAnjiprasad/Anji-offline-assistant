package com.anji.offlineassistant

import android.content.Context
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineWhisperModelConfig
import java.io.File

internal object WhisperLanguageSupport {
    /**
     * sherpa-onnx's official Whisper token file stores byte-BPE symbols as
     * Base64 plus an integer ID. Language control tokens such as <|en|> and
     * <|te|> are built into Whisper's multilingual tokenizer, not listed as
     * literal rows in this vocabulary file.
     *
     * The pinned upstream sherpa-onnx-whisper-tiny release is the multilingual
     * model (not tiny.en). Validate its complete 50,257-row vocabulary shape.
     */
    fun isOfficialMultilingualWhisperTinyVocabulary(tokensText: String): Boolean {
        val rows = tokensText.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .map { it.split(Regex("\\s+")) }
            .toList()
        if (rows.size != 50_257) return false
        if (rows.first().size != 2 || rows.first()[0] != "IQ==" || rows.first()[1] != "0") return false
        return rows.withIndex().all { (index, columns) ->
            columns.size == 2 &&
                columns[0].matches(Regex("[A-Za-z0-9+/=]+")) &&
                columns[1].toIntOrNull() == index
        }
    }
}

/**
 * Local sherpa-onnx Whisper adapter. Model weights are deliberately not bundled.
 * Expected files in filesDir/speech-models/whisper-multilingual:
 * encoder.onnx, decoder.onnx, tokens.txt
 *
 * No model downloads or network fallback are performed by this class.
 */
class SherpaOfflineAsr(
    context: Context,
    private val modelDir: File = File(context.filesDir, "speech-models/whisper-multilingual")
) : AutoCloseable {
    private var recognizer: OfflineRecognizer? = null

    val isModelInstalled: Boolean
        get() {
            if (!listOf("encoder.onnx", "decoder.onnx", "tokens.txt")
                    .all { File(modelDir, it).isFile && File(modelDir, it).length() > 0L }) return false
            return try {
                WhisperLanguageSupport.isOfficialMultilingualWhisperTinyVocabulary(File(modelDir, "tokens.txt").readText())
            } catch (_: Exception) {
                false
            }
        }

    @Synchronized
    fun initialize(language: String, autoDetect: Boolean = true): Boolean {
        if (!isModelInstalled) return false
        recognizer?.release()
        val model = OfflineModelConfig(
            whisper = OfflineWhisperModelConfig(
                encoder = File(modelDir, "encoder.onnx").absolutePath,
                decoder = File(modelDir, "decoder.onnx").absolutePath,
                // Empty language enables Whisper's built-in language auto-detection
                // for multilingual models. Callers can opt into a fixed language for
                // compatible English-only/Telugu-only models if required.
                language = if (autoDetect) "" else if (language.startsWith("te")) "te" else "en",
                task = "transcribe"
            ),
            tokens = File(modelDir, "tokens.txt").absolutePath,
            modelType = "whisper",
            numThreads = 2,
            provider = "cpu"
        )
        recognizer = OfflineRecognizer(
            config = OfflineRecognizerConfig(modelConfig = model, decodingMethod = "greedy_search")
        )
        return true
    }

    @Synchronized
    fun transcribe(samples: FloatArray, sampleRate: Int = 16000): String {
        require(samples.isNotEmpty()) { "No audio samples supplied" }
        require(sampleRate > 0) { "Invalid audio sample rate" }
        val engine = checkNotNull(recognizer) { "Sherpa-ONNX model is not initialized" }
        val stream = engine.createStream()
        return try {
            stream.acceptWaveform(samples, sampleRate)
            engine.decode(stream)
            engine.getResult(stream).text.trim()
        } finally {
            stream.release()
        }
    }

    @Synchronized
    override fun close() {
        recognizer?.release()
        recognizer = null
    }
}
