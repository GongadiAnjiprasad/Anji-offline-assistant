package com.anji.offlineassistant

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BundledAsrModelInstallerTest {
    @Test
    fun apkContainsAndInstallsWorkingTeluguEnglishWhisperWithoutUserImport() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val installed = BundledAsrModelInstaller.ensureInstalled(context)

        assertTrue(File(installed, "encoder.onnx").length() > 0L)
        assertTrue(File(installed, "decoder.onnx").length() > 0L)
        val tokens = File(installed, "tokens.txt")
        assertTrue(tokens.length() > 0L)
        assertTrue(
            WhisperLanguageSupport.isOfficialMultilingualWhisperTinyVocabulary(tokens.readText())
        )

        SherpaOfflineAsr(context, installed).use { recognizer ->
            assertTrue(recognizer.initialize("en-IN", autoDetect = true))
            val initialConstructions = recognizer.initializationCount
            assertTrue(recognizer.initialize("en-IN", autoDetect = true))
            assertEquals("An identical utterance must reuse the loaded Whisper recognizer", initialConstructions, recognizer.initializationCount)
            assertTrue(recognizer.initialize("te-IN"))
            assertTrue("Changing language must rebuild the recognizer", recognizer.initializationCount > initialConstructions)
        }
    }

    @Test
    fun repeatedInstallationReusesTheInstalledModel() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val first = BundledAsrModelInstaller.ensureInstalled(context)
        val timestamp = File(first, "tokens.txt").lastModified()

        val second = BundledAsrModelInstaller.ensureInstalled(context)

        assertTrue(first.canonicalPath == second.canonicalPath)
        assertTrue(File(second, "tokens.txt").lastModified() == timestamp)
    }
}
