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
 * Local sherpa-onnx multilingual Whisper adapter.
 * The APK-bundled model is copied into filesDir/speech-models/whisper-multilingual
 * by BundledAsrModelInstaller before initialization. No runtime download or
 * network fallback is performed by this class.
 */
class SherpaOfflineAsr(
    context: Context,
    private val modelDir: File = File(context.filesDir, "speech-models/whisper-multilingual")
) : AutoCloseable {
    private data class Initialization(
        val modelDirectory: String,
        val modelSignature: String,
        val language: String,
        val autoDetect: Boolean
    )

    private var recognizer: OfflineRecognizer? = null
    private var activeInitialization: Initialization? = null
    private var requestedLanguage = "en-IN"
    private var requestedAutoDetect = false
    @Volatile private var validatedModelSignature: String? = null

    /** Number of native recognizer constructions; useful for regression diagnostics. */
    internal var initializationCount: Int = 0
        private set

    val isModelInstalled: Boolean
        get() {
            val signature = modelSignature() ?: return false
            if (validatedModelSignature == signature) return true
            return try {
                val valid = WhisperLanguageSupport.isOfficialMultilingualWhisperTinyVocabulary(
                    File(modelDir, "tokens.txt").readText()
                )
                validatedModelSignature = if (valid) signature else null
                valid
            } catch (_: Exception) {
                validatedModelSignature = null
                false
            }
        }

    private fun modelFiles(): List<File> =
        listOf("encoder.onnx", "decoder.onnx", "tokens.txt").map { File(modelDir, it) }

    /** Cheap metadata check; hashing large ONNX files on every utterance would be slower. */
    private fun modelSignature(): String? {
        val files = modelFiles()
        if (files.any { !it.isFile || it.length() <= 0L }) return null
        return files.joinToString(";") { "${it.name}:${it.length()}:${it.lastModified()}" }
    }

    private fun clearRecognizer() {
        recognizer?.release()
        recognizer = null
        activeInitialization = null
    }

    @Synchronized
    fun initialize(language: String, autoDetect: Boolean = false): Boolean {
        val normalizedLanguage = if (language.startsWith("te")) "te" else "en"
        requestedLanguage = language
        requestedAutoDetect = autoDetect
        val signature = modelSignature()
        if (signature == null) {
            clearRecognizer()
            return false
        }
        val next = Initialization(modelDir.absolutePath, signature, normalizedLanguage, autoDetect)
        val initializationStarted = System.nanoTime()
        if (recognizer != null && activeInitialization == next) {
            MitraLatencyLogger.log("asr_initialize", initializationStarted, "reused" to true)
            return true
        }

        // Validate the complete vocabulary only when constructing a new native
        // recognizer. The signature cache avoids reparsing tokens on later calls.
        if (!isModelInstalled) {
            clearRecognizer()
            return false
        }

        clearRecognizer()
        try {
            val model = OfflineModelConfig(
                whisper = OfflineWhisperModelConfig(
                    encoder = File(modelDir, "encoder.onnx").absolutePath,
                    decoder = File(modelDir, "decoder.onnx").absolutePath,
                    // Empty language enables Whisper's built-in language auto-detection
                    // for multilingual models. Callers can opt into a fixed language for
                    // compatible English-only/Telugu-only models if required.
                    language = if (autoDetect) "" else normalizedLanguage,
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
            activeInitialization = next
            initializationCount += 1
            MitraLatencyLogger.log(
                "asr_initialize",
                initializationStarted,
                "reused" to false,
                "constructions" to initializationCount
            )
            return true
        } catch (failure: Throwable) {
            clearRecognizer()
            throw failure
        }
    }

    @Synchronized
    fun transcribe(samples: FloatArray, sampleRate: Int = 16000): String {
        require(samples.isNotEmpty()) { "No audio samples supplied" }
        require(sampleRate > 0) { "Invalid audio sample rate" }
        // ModelDirectoryInstaller can replace files between utterances. Reload
        // only when the cheap metadata signature no longer matches the native
        // recognizer; ordinary repeated utterances reuse the loaded model.
        if (recognizer != null && activeInitialization?.modelSignature != modelSignature()) {
            initialize(requestedLanguage, requestedAutoDetect)
        }
        val engine = checkNotNull(recognizer) { "Sherpa-ONNX model is not initialized" }
        val transcriptionStarted = System.nanoTime()
        val stream = engine.createStream()
        return try {
            stream.acceptWaveform(samples, sampleRate)
            engine.decode(stream)
            val transcript = engine.getResult(stream).text.trim()
            MitraLatencyLogger.log(
                "asr_transcribe",
                transcriptionStarted,
                "samples" to samples.size,
                "sampleRate" to sampleRate
            )
            transcript
        } finally {
            stream.release()
        }
    }

    @Synchronized
    override fun close() {
        clearRecognizer()
    }
}
