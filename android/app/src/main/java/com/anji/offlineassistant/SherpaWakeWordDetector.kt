package com.anji.offlineassistant

import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import com.k2fsa.sherpa.onnx.KeywordSpotter
import com.k2fsa.sherpa.onnx.KeywordSpotterConfig
import com.k2fsa.sherpa.onnx.OnlineModelConfig
import com.k2fsa.sherpa.onnx.OnlineTransducerModelConfig
import com.k2fsa.sherpa.onnx.getFeatureConfig
import java.io.File
import kotlin.concurrent.thread

internal object WakeWordModelFiles {
    private const val MODEL_SUFFIX = "-epoch-12-avg-2-chunk-16-left-64"

    fun candidates(stem: String): List<String> = listOf(
        "$stem$MODEL_SUFFIX.int8.onnx",
        "$stem$MODEL_SUFFIX.onnx"
    )

    fun resolve(directory: File, stem: String): File? =
        candidates(stem).asSequence()
            .map { File(directory, it) }
            .firstOrNull { it.isFile && it.length() > 0L }

    fun isComplete(directory: File): Boolean =
        listOf("encoder", "decoder", "joiner").all { resolve(directory, it) != null } &&
            listOf("tokens.txt", "keywords.txt").all {
                File(directory, it).let { file -> file.isFile && file.length() > 0L }
            }
}

internal object WakeWordKeywordSupport {
    /** Reject a Hey Mitra tag whose token sequence cannot be resolved by this model tokenizer. */
    fun containsValidHeyMitraKeyword(keywordsText: String, tokensText: String): Boolean {
        val vocabulary = tokensText.lineSequence()
            .mapNotNull { it.trim().split(Regex("\\s+")).firstOrNull()?.takeIf(String::isNotBlank) }
            .toSet()
        if (vocabulary.isEmpty()) return false
        return keywordsText.lineSequence().any { line ->
            val parts = line.trim().split(Regex("\\s+")).filter(String::isNotBlank)
            val tagIndex = parts.indexOfLast { it.startsWith("@") }
            tagIndex > 0 &&
                parts[tagIndex].equals("@HEY_MITRA", ignoreCase = true) &&
                parts.take(tagIndex).all { it in vocabulary }
        }
    }
}

/**
 * Local wake-word detector used by the user-started hands-free foreground service.
 */
class SherpaWakeWordDetector(private val modelDirectory: File) : AutoCloseable {
    companion object {
        private const val SAMPLE_RATE = 16000
        private const val WAKE_PHRASE = AssistantIdentity.WAKE_PHRASE
    }

    @Volatile private var running = false
    private var recorder: AudioRecord? = null
    private var spotter: KeywordSpotter? = null
    private var stream: com.k2fsa.sherpa.onnx.OnlineStream? = null
    private var worker: Thread? = null

    val isModelInstalled: Boolean
        get() {
            if (!WakeWordModelFiles.isComplete(modelDirectory)) return false
            // Sherpa returns the original @tag from the keyword file. Do not accept
            // a stock "hello" model that would silently never trigger Hey Mitra.
            return try {
                WakeWordKeywordSupport.containsValidHeyMitraKeyword(
                    File(modelDirectory, "keywords.txt").readText(),
                    File(modelDirectory, "tokens.txt").readText()
                )
            } catch (_: Exception) { false }
        }

    private fun createSpotter(): KeywordSpotter {
        val config = KeywordSpotterConfig(
            featConfig = getFeatureConfig(sampleRate = SAMPLE_RATE, featureDim = 80),
            modelConfig = OnlineModelConfig(
                transducer = OnlineTransducerModelConfig(
                    encoder = requireNotNull(WakeWordModelFiles.resolve(modelDirectory, "encoder")).absolutePath,
                    decoder = requireNotNull(WakeWordModelFiles.resolve(modelDirectory, "decoder")).absolutePath,
                    joiner = requireNotNull(WakeWordModelFiles.resolve(modelDirectory, "joiner")).absolutePath
                ),
                tokens = File(modelDirectory, "tokens.txt").absolutePath,
                numThreads = 2,
                provider = "cpu",
                modelType = "zipformer2"
            ),
            keywordsFile = File(modelDirectory, "keywords.txt").absolutePath
        )
        return KeywordSpotter(config = config)
    }

    /**
     * Load the native KWS graph and create a stream without opening the microphone.
     * Import uses this to reject incompatible/corrupt model files before replacing
     * the last known-good model directory.
     */
    @Synchronized
    fun validateModel() {
        check(isModelInstalled) {
            "Wake-word model files are incomplete or do not contain the Hey Mitra keyword."
        }
        val candidate = createSpotter()
        try {
            candidate.createStream().release()
        } finally {
            candidate.release()
        }
    }

    @Synchronized
    fun start(onWakeWord: () -> Unit, onError: (String) -> Unit = {}) {
        if (running) return
        if (!isModelInstalled) {
            onError("Wake-word model files are incomplete. Import the sherpa-onnx English KWS model folder.")
            return
        }
        try {
            spotter = createSpotter()
            stream = spotter!!.createStream()
            val minBytes = AudioRecord.getMinBufferSize(
                SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT
            )
            require(minBytes > 0) { "Microphone buffer unavailable" }
            recorder = AudioRecord(
                MediaRecorder.AudioSource.MIC, SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT,
                maxOf(minBytes * 2, SAMPLE_RATE / 5 * 2)
            )
            require(recorder?.state == AudioRecord.STATE_INITIALIZED) { "Microphone could not be initialized" }
            recorder?.startRecording()
            running = true
            worker = thread(name = "MitraWakeWord", start = true) {
                var detected = false
                var failure: String? = null
                try {
                    val audio = ShortArray(SAMPLE_RATE / 10)
                    while (running) {
                        val count = recorder?.read(audio, 0, audio.size) ?: -1
                        AudioRecordReadPolicy.requireValidCount(count)
                        if (count == 0) continue
                        val samples = FloatArray(count) { audio[it] / 32768.0f }
                        val activeStream = stream ?: break
                        val activeSpotter = spotter ?: break
                        activeStream.acceptWaveform(samples, SAMPLE_RATE)
                        while (activeSpotter.isReady(activeStream)) {
                            activeSpotter.decode(activeStream)
                            val keyword = activeSpotter.getResult(activeStream).keyword
                            if (keyword.isNotBlank()) {
                                activeSpotter.reset(activeStream)
                                if (AssistantIdentity.matchesWakeWordLabel(keyword)) {
                                    detected = true
                                    running = false
                                    break
                                }
                            }
                        }
                    }
                } catch (t: Throwable) {
                    failure = t.message ?: t.javaClass.simpleName
                } finally {
                    // Release resources before notifying the service; it may restart immediately.
                    releaseAudio()
                    releaseSpotter()
                    if (detected) onWakeWord() else failure?.let(onError)
                }
            }
        } catch (t: Throwable) {
            running = false
            releaseAll()
            onError(t.message ?: t.javaClass.simpleName)
        }
    }

    @Synchronized
    fun stop() {
        running = false
        // Stop the blocking microphone read first, but keep the native stream and
        // spotter alive until the decode worker exits. Releasing either while
        // acceptWaveform/decode is in progress can race native Sherpa resources.
        try { recorder?.stop() } catch (_: Exception) { }
        val activeWorker = worker
        if (activeWorker != null && activeWorker !== Thread.currentThread()) {
            try {
                activeWorker.join(1_500)
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
            }
        }
        if (activeWorker == null || !activeWorker.isAlive) {
            // The worker's finally block normally owns cleanup. This is also
            // safe for a detector stopped before its worker was created.
            releaseAudio()
            releaseSpotter()
            worker = null
        }
        // If native decoding is still finishing, its finally block releases
        // the recorder, stream and spotter when it exits.
    }

    private fun releaseAudio() {
        try { recorder?.stop() } catch (_: Exception) { }
        try { recorder?.release() } catch (_: Exception) { }
        recorder = null
        try { stream?.release() } catch (_: Exception) { }
        stream = null
    }

    private fun releaseSpotter() {
        try { spotter?.release() } catch (_: Exception) { }
        spotter = null
    }

    private fun releaseAll() {
        releaseAudio()
        releaseSpotter()
    }

    override fun close() = stop()
}
