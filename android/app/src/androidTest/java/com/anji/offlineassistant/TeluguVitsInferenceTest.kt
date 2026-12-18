package com.anji.offlineassistant

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig
import java.io.File
import java.io.FileInputStream
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Runs the real pinned Sherpa-ONNX JNI runtime against the published Telugu VITS model. */
@RunWith(AndroidJUnit4::class)
class TeluguVitsInferenceTest {
    @Test
    fun sherpaRuntimeGeneratesTeluguAudioFromSyspinModel() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val modelDirectory = File(context.filesDir, "mitra-test-tts")
        check(modelDirectory.mkdirs() || modelDirectory.isDirectory) {
            "Cannot create Telugu VITS test directory: ${modelDirectory.absolutePath}"
        }

        // run-as copies the large CI-only weights into this app's private files
        // directory; this avoids relying on scoped external-storage path guesses.
        val stagedDirectory = "/data/local/tmp/mitra-test-tts"
        val modelPath = File(modelDirectory, "model.onnx").absolutePath
        val tokensPath = File(modelDirectory, "tokens.txt").absolutePath
        // Execute the copy as one run-as shell so both stdout and stderr, plus
        // the actual exit status, are visible to the instrumentation test.
        val shell = "run-as ${context.packageName} sh -c " +
            "'mkdir -p ${modelDirectory.absolutePath} && " +
            "cp $stagedDirectory/model.onnx $modelPath && " +
            "cp $stagedDirectory/tokens.txt $tokensPath' 2>&1; " +
            "echo __MITRA_EXIT:\$?"
        val shellOutput = instrumentation.uiAutomation.executeShellCommand(shell).use { descriptor ->
            FileInputStream(descriptor.fileDescriptor).bufferedReader().use { it.readText() }
        }
        val exitMarker = Regex("__MITRA_EXIT:(\\d+)").find(shellOutput)
        check(exitMarker?.groupValues?.get(1) == "0") {
            "Could not stage Telugu VITS model into app private files; shell output: $shellOutput"
        }

        val modelFile = File(modelDirectory, "model.onnx")
        check(modelFile.length() > 1_000_000L) {
            "Telugu VITS ONNX model missing/truncated after private staging: package=${context.packageName}, path=${modelFile.absolutePath}, exists=${modelFile.exists()}, bytes=${modelFile.length()}, directoryFiles=${modelDirectory.list()?.toList()}"
        }
        check(File(modelDirectory, "tokens.txt").length() > 0L) {
            "Telugu VITS tokens.txt is missing: ${File(modelDirectory, "tokens.txt").absolutePath}"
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
