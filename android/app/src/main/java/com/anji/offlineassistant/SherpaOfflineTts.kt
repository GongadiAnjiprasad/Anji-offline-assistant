package com.anji.offlineassistant
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig
import java.io.File

/** Fully-local Sherpa-ONNX VITS speech output. Full builds install bundled Telugu/English voices; lite uses English and imported Telugu voices. */
class SherpaOfflineTts : AutoCloseable {
    private var engine: OfflineTts? = null
    private var speakerId = 0
    @Volatile private var activeTrack: AudioTrack? = null
    private val playbackGate = SpeechPlaybackGate()
    @Volatile private var modelError: String? = null
    val isReady: Boolean get() = engine != null
    val lastError: String? get() = modelError

    @Synchronized fun initialize(modelDirectory: File, requiredLanguage: String? = null) {
        close()
        val files = SherpaVitsModelCompatibility.resolve(modelDirectory, requiredLanguage)
        speakerId = files.speakerId
        try {
            engine = OfflineTts(config = OfflineTtsConfig(model = OfflineTtsModelConfig(
                vits = OfflineTtsVitsModelConfig(
                    model = files.model.absolutePath,
                    tokens = files.tokens.absolutePath,
                    lexicon = files.lexicon?.absolutePath.orEmpty(),
                    dataDir = files.dataDir?.absolutePath.orEmpty()
                ),
                numThreads = 2, provider = "cpu"
            )))
            modelError = null
            playbackGate.resume()
        } catch (t: Throwable) {
            engine = null
            modelError = t.message ?: t.javaClass.simpleName
            throw t
        }
    }

    /** Generate local PCM without playback so instrumentation can feed speech to the real wake-word model. */
    internal fun generateSamplesForTest(text: String): Pair<FloatArray, Int> {
        val active = checkNotNull(engine) { "No offline Sherpa TTS model is installed." }
        val clean = text.trim()
        require(clean.isNotEmpty()) { "Speech text is empty." }
        val generationStarted = System.nanoTime()
        val generated = active.generate(clean, sid = speakerId)
        require(generated.samples.isNotEmpty()) { "The offline TTS model returned no audio." }
        require(generated.sampleRate in 8_000..192_000) { "The TTS model returned an unsupported sample rate." }
        MitraLatencyLogger.log("tts_generate_test", generationStarted, "samples" to generated.samples.size)
        return generated.samples to generated.sampleRate
    }

    /** Generates and plays speech locally. Call from a worker thread. */
    fun speak(text: String, onAudioLevel: ((Float) -> Unit)? = null) {
        val active = checkNotNull(engine) { "No offline Sherpa TTS model is installed." }
        val clean = text.trim()
        if (clean.isEmpty()) return
        val ticket = playbackGate.begin() ?: return
        val generationStarted = System.nanoTime()
        val generated = active.generate(clean, sid = speakerId)
        MitraLatencyLogger.log("tts_generate", generationStarted, "samples" to generated.samples.size)
        if (!playbackGate.isActive(ticket)) return
        require(generated.samples.isNotEmpty()) { "The offline TTS model returned no audio." }
        require(generated.sampleRate in 8_000..192_000) { "The TTS model returned an unsupported sample rate." }
        val playbackStarted = System.nanoTime()
        val minBuffer = AudioTrack.getMinBufferSize(generated.sampleRate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_FLOAT)
        require(minBuffer > 0) { "Audio output is not available." }
        val track = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            .setAudioFormat(AudioFormat.Builder().setSampleRate(generated.sampleRate)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).setEncoding(AudioFormat.ENCODING_PCM_FLOAT).build())
            .setTransferMode(AudioTrack.MODE_STREAM)
            .setBufferSizeInBytes(maxOf(minBuffer, 16 * 1024))
            .build()
        activeTrack = track
        try {
            check(track.state == AudioTrack.STATE_INITIALIZED) { "Android could not initialize audio output." }
            if (!playbackGate.isActive(ticket)) return
            track.play()
            var offset = 0
            while (offset < generated.samples.size && playbackGate.isActive(ticket)) {
                val count = minOf(4_096, generated.samples.size - offset)
                // Measure the exact PCM chunk being sent to AudioTrack so the UI follows speech dynamics.
                var energy = 0.0
                for (index in offset until offset + count) {
                    val sample = generated.samples[index].toDouble()
                    energy += sample * sample
                }
                val rms = kotlin.math.sqrt(energy / count).toFloat()
                onAudioLevel?.invoke((rms * 0.72f).coerceIn(0f, 0.22f))
                val written = track.write(generated.samples, offset, count, AudioTrack.WRITE_BLOCKING)
                check(written > 0) { "Audio output stopped while writing speech (code $written)." }
                offset += written
            }
            val deadline = System.currentTimeMillis() + 120_000L
            while (playbackGate.isActive(ticket) && track.playbackHeadPosition.toLong() < offset.toLong() &&
                track.playState == AudioTrack.PLAYSTATE_PLAYING && System.currentTimeMillis() < deadline) Thread.sleep(20L)
            if (playbackGate.isActive(ticket)) check(track.playbackHeadPosition.toLong() >= offset.toLong()) {
                "Audio playback ended before the full reply was played."
            }
            MitraLatencyLogger.log("tts_playback", playbackStarted, "samples" to generated.samples.size)
        } finally {
            if (activeTrack === track) activeTrack = null
            try { track.pause() } catch (_: Exception) { }
            try { track.flush() } catch (_: Exception) { }
            try { track.stop() } catch (_: Exception) { }
            track.release()
        }
    }

    /** Cancel the current utterance without disabling future speech. */
    fun stop() {
        playbackGate.cancel()
        try { activeTrack?.stop() } catch (_: Exception) { }
    }
    /** Pause speech across a cellular call, including synthesis not yet playing. */
    fun pause() {
        playbackGate.pause()
        try { activeTrack?.stop() } catch (_: Exception) { }
    }
    /** Resume speech after a cellular call ends. */
    fun resume() { playbackGate.resume() }

    @Synchronized override fun close() {
        pause()
        try { engine?.release() } catch (_: Exception) { }
        engine = null
    }
}