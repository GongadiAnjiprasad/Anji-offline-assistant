package com.anji.offlineassistant

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig
import java.io.File
import java.util.Properties

/**
 * Optional fully-local Sherpa-ONNX VITS speech output.
 *
 * Import a compatible VITS model directory containing one .onnx model,
 * tokens.txt and (when required by that model) lexicon.txt. Model weights
 * are user-supplied and are never downloaded or bundled by this app.
 */
class SherpaOfflineTts : AutoCloseable {
    private var engine: OfflineTts? = null
    @Volatile private var activeTrack: AudioTrack? = null
    @Volatile private var interrupted = false
    @Volatile private var modelError: String? = null

    val isReady: Boolean get() = engine != null
    val lastError: String? get() = modelError

    @Synchronized
    fun initialize(modelDirectory: File, requiredLanguage: String? = null) {
        close()
        require(modelDirectory.isDirectory) { "Select a TTS model folder." }
        val models = modelDirectory.listFiles()
            ?.filter { it.isFile && it.extension.equals("onnx", true) }
            .orEmpty()
        require(models.size == 1) { "TTS folder must contain exactly one VITS .onnx model; found ${models.size}." }
        val model = models.single()
        if (requiredLanguage?.substringBefore("-") == "te") {
            val metadata = File(modelDirectory, "mitra-tts.properties")
            require(metadata.isFile) {
                "Telugu TTS needs mitra-tts.properties declaring language=te and engine=sherpa-onnx-vits."
            }
            val properties = Properties().apply { metadata.inputStream().use { load(it) } }
            require(properties.getProperty("language")?.trim()?.equals("te", true) == true) {
                "The imported VITS model is not declared as Telugu (language=te)."
            }
            require(properties.getProperty("engine")?.trim()?.equals("sherpa-onnx-vits", true) == true) {
                "The Telugu model must declare engine=sherpa-onnx-vits."
            }
        }
        val tokens = File(modelDirectory, "tokens.txt")
        require(tokens.isFile && tokens.length() > 0L) { "TTS folder must contain tokens.txt." }
        val lexicon = File(modelDirectory, "lexicon.txt").takeIf { it.isFile && it.length() > 0L }?.absolutePath.orEmpty()
        try {
            engine = OfflineTts(
                config = OfflineTtsConfig(
                    model = OfflineTtsModelConfig(
                        vits = OfflineTtsVitsModelConfig(
                            model = model.absolutePath,
                            tokens = tokens.absolutePath,
                            lexicon = lexicon
                        ),
                        numThreads = 2,
                        provider = "cpu"
                    )
                )
            )
            modelError = null
        } catch (t: Throwable) {
            engine = null
            modelError = t.message ?: t.javaClass.simpleName
            throw t
        }
    }

    /** Generates and plays speech locally. Call from a worker thread. */
    fun speak(text: String) {
        val active = checkNotNull(engine) { "No offline Sherpa TTS model is installed." }
        val clean = text.trim()
        if (clean.isEmpty()) return
        interrupted = false
        val generated = active.generate(clean)
        if (interrupted) return
        require(generated.samples.isNotEmpty()) { "The offline TTS model returned no audio." }
        require(generated.sampleRate in 8_000..192_000) { "The TTS model returned an unsupported sample rate." }
        val minBuffer = AudioTrack.getMinBufferSize(
            generated.sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_FLOAT
        )
        require(minBuffer > 0) { "Audio output is not available." }
        // Stream in bounded chunks rather than allocating one potentially huge
        // static AudioTrack buffer for the entire generated utterance.
        val bufferBytes = maxOf(minBuffer, 16 * 1024)
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setSampleRate(generated.sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                    .build()
            )
            .setTransferMode(AudioTrack.MODE_STREAM)
            .setBufferSizeInBytes(bufferBytes)
            .build()
        activeTrack = track
        try {
            check(track.state == AudioTrack.STATE_INITIALIZED) { "Android could not initialize audio output." }
            if (interrupted) return
            track.play()
            var offset = 0
            while (offset < generated.samples.size && !interrupted) {
                val count = minOf(4_096, generated.samples.size - offset)
                val written = track.write(generated.samples, offset, count, AudioTrack.WRITE_BLOCKING)
                check(written > 0) { "Audio output stopped while writing speech (code $written)." }
                offset += written
            }
            val deadline = System.currentTimeMillis() + 120_000L
            while (!interrupted && track.playbackHeadPosition.toLong() < offset.toLong() &&
                track.playState == AudioTrack.PLAYSTATE_PLAYING && System.currentTimeMillis() < deadline) {
                Thread.sleep(20L)
            }
            if (!interrupted) {
                check(track.playbackHeadPosition.toLong() >= offset.toLong()) {
                    "Audio playback ended before the full reply was played."
                }
            }
        } finally {
            if (activeTrack === track) activeTrack = null
            try { track.pause() } catch (_: Exception) { }
            try { track.flush() } catch (_: Exception) { }
            try { track.stop() } catch (_: Exception) { }
            track.release()
        }
    }

    fun stop() {
        interrupted = true
        try { activeTrack?.stop() } catch (_: Exception) { }
    }

    @Synchronized
    override fun close() {
        stop()
        try { engine?.release() } catch (_: Exception) { }
        engine = null
    }
}
