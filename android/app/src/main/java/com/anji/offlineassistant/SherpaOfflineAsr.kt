package com.anji.offlineassistant

import android.content.Context
import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineWhisperModelConfig
import java.io.File

internal object WhisperLanguageSupport {
    fun supportsTeluguEnglish(tokensText: String): Boolean {
        val symbols = tokensText.lineSequence()
            .mapNotNull { line -> line.trim().split(Regex("\\s+")).firstOrNull() }
            .toSet()
        return "<|en|>" in symbols && "<|te|>" in symbols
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
                WhisperLanguageSupport.supportsTeluguEnglish(File(modelDir, "tokens.txt").readText())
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
