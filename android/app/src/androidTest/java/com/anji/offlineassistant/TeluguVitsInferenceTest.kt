package com.anji.offlineassistant

import android.os.ParcelFileDescriptor
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig
import java.io.File
import java.io.FileOutputStream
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

        // Read staged files as the adb shell user through UiAutomation's pipe,
        // then write them from the instrumentation process into app-private storage.
        // This avoids run-as/SELinux access differences between emulator images.
        fun stageFromShell(sourcePath: String, destination: File) {
            val descriptor = instrumentation.uiAutomation.executeShellCommand("cat $sourcePath")
            ParcelFileDescriptor.AutoCloseInputStream(descriptor).use { input ->
                FileOutputStream(destination).use { output -> input.copyTo(output) }
            }
            check(destination.length() > 0L) {
                "Shell staging produced an empty file: source=$sourcePath, destination=${destination.absolutePath}"
            }
        }

        stageFromShell(
            "/data/local/tmp/mitra-test-tts/model.onnx",
            File(modelDirectory, "model.onnx")
        )
        stageFromShell(
            "/data/local/tmp/mitra-test-tts/tokens.txt",
            File(modelDirectory, "tokens.txt")
        )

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
            val welcome = tts.generate(FirstRunWelcome.greeting("te-IN"), sid = 0, speed = 1.0f)
            assertTrue("First-run Telugu welcome returned no audio samples", welcome.samples.isNotEmpty())
            assertTrue("First-run Telugu welcome returned invalid sample rate", welcome.sampleRate in 8_000..192_000)
            assertTrue("First-run Telugu welcome generated silent audio", welcome.samples.any { kotlin.math.abs(it) > 1.0e-5f })
        } finally {
            tts.release()
        }
    }
}
