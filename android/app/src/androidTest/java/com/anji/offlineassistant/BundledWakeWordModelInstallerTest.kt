package com.anji.offlineassistant

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BundledWakeWordModelInstallerTest {
    @Test
    fun apkContainsAndInstallsValidatedMitraWakeWordModelWithoutUserImport() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val installed = BundledWakeWordModelInstaller.ensureInstalled(context)

        assertTrue(WakeWordModelFiles.isComplete(installed))
        assertTrue(WakeWordKeywordSupport.containsValidMitraKeyword(
            File(installed, "keywords.txt").readText(),
            File(installed, "tokens.txt").readText()
        ))
        SherpaWakeWordDetector(installed).validateModel()
        val keywords = File(installed, "keywords.txt").readText()
        assertTrue(keywords.contains("@MITRA"))
        assertTrue(keywords.contains(":3.5"))
        assertTrue(keywords.contains("#0.05"))
        assertTrue(keywords.lineSequence().count() >= 6)
    }
}
