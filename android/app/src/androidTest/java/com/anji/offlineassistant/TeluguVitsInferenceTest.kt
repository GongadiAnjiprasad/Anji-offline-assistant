package com.anji.offlineassistant

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Runs the real pinned Sherpa-ONNX JNI runtime against the published Telugu VITS model. */
@RunWith(AndroidJUnit4::class)
class TeluguVitsInferenceTest {
    @Test
    fun sherpaRuntimeGeneratesTeluguAudioFromSyspinModel() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val modelDirectory = File(context.getExternalFilesDir(null), "mitra-test-tts")
        check(modelDirectory.isDirectory) {
            "CI must stage the pinned Telugu model in " + modelDirectory.absolutePath
        }
        check(File(modelDirectory, "model.onnx").length() > 1_000_000L) {
            "Telugu VITS ONNX model download is missing or truncated."
        }
        check(File(modelDirectory, "tokens.txt").length() > 0L) {
            "Telugu VITS tokens.txt is missing."
        }
        File(modelDirectory, "mitra-tts.properties").writeText(
            "language=te\nengine=sherpa-onnx-vits\n"
        )
        val files = SherpaVitsModelCompatibility.resolve(modelDirectory, "te")
        val tts = OfflineTts(
            config = OfflineTtsConfig(
                model = OfflineTtsModelConfig(
                    vits = OfflineTtsVitsModelConfig(
                        model = files.model.absolutePath,
                        tokens = files.tokens.absolutePath,
                        lexicon = files.lexicon?.absolutePath.orEmpty()
                    ),
                    numThreads = 2,
                    provider = "cpu",
                    debug = true
                )
            )
        )
        try {
            assertTrue("Expected a usable VITS speaker", tts.numSpeakers() > 0)
            val audio = tts.generate("నమస్కారం. మీరు ఎలా ఉన్నారు?", sid = 0, speed = 1.0f)
            assertTrue("Telugu inference returned no audio samples", audio.samples.isNotEmpty())
            assertTrue("Telugu inference returned invalid sample rate", audio.sampleRate in 8_000..192_000)
            assertTrue("Telugu inference returned non-finite audio", audio.samples.all { it.isFinite() })
            assertTrue("Generated audio is silent", audio.samples.any { kotlin.math.abs(it) > 1.0e-5f })
        } finally {
            tts.release()
        }
    }
}
