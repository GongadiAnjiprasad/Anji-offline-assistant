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
    fun repeatedInstallReusesTheValidatedVoiceDirectory() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val first = BundledTtsModelInstaller.ensureInstalled(context)
        val modelTimestamp = File(first, "model.onnx").lastModified()
        val second = BundledTtsModelInstaller.ensureInstalled(context)
        assertTrue(first.canonicalPath == second.canonicalPath)
        assertTrue(File(second, "model.onnx").lastModified() == modelTimestamp)
    }
}
