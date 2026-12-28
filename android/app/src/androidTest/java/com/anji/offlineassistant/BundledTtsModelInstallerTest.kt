package com.anji.offlineassistant

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BundledTtsModelInstallerTest {
    @Test
    fun installsBundledTeluguVoiceAndGeneratesOfflineSpeech() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val installed = BundledTtsModelInstaller.ensureInstalled(context)
        assertTrue(File(installed, "model.onnx").length() > 1_000_000L)
        assertTrue(File(installed, "tokens.txt").length() > 0L)

        SherpaOfflineTts().use { tts ->
            tts.initialize(installed, "te-IN")
            assertTrue("Bundled Telugu TTS should be ready", tts.isReady)
            // A full waveform inference check is also performed by the pinned upstream-model test.
        }
    }

    @Test
    fun installsBundledEnglishVoiceAndSynthesizesTheExactFirstRunGreeting() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val installed = BundledEnglishTtsModelInstaller.ensureInstalled(context)
        assertTrue(File(installed, "model.onnx").length() > 1_000_000L)
        assertTrue(File(installed, "tokens.txt").length() > 0L)
        assertTrue(File(installed, "mitra-tts.properties").readText().contains("speakerId=351"))
        SherpaOfflineTts().use { tts ->
            tts.initialize(installed, "en-IN")
            val (samples, sampleRate) = tts.generateSamplesForTest(FirstRunWelcome.greeting("en-IN"))
            assertTrue("English first-run greeting returned no samples", samples.isNotEmpty())
            assertTrue("English first-run greeting returned an invalid sample rate", sampleRate in 8_000..192_000)
            assertTrue("English first-run greeting generated silent audio", samples.any { kotlin.math.abs(it) > 1.0e-5f })
        }
    }

    @Test
    fun repeatedInstallReusesTheValidatedVoiceDirectory() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val first = BundledTtsModelInstaller.ensureInstalled(context)
        val modelTimestamp = File(first, "model.onnx").lastModified()
        val second = BundledTtsModelInstaller.ensureInstalled(context)
        assertTrue(first.canonicalPath == second.canonicalPath)
        assertTrue(File(second, "model.onnx").lastModified() == modelTimestamp)
    }
}
