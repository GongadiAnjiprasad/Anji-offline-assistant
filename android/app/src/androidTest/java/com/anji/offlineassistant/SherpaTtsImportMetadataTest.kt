package com.anji.offlineassistant

import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SherpaTtsImportMetadataTest {
    private fun tempDirectory() = File(
        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext.cacheDir,
        "tts-metadata-${System.nanoTime()}"
    ).apply { mkdirs() }

    @Test fun requiresExplicitConfirmationBeforeCreatingTeluguDeclaration() {
        val dir = tempDirectory()
        try {
            assertThrows(IllegalArgumentException::class.java) {
                SherpaTtsImportMetadata.ensureTeluguDeclaration(dir, userConfirmed = false)
            }
            assertEquals(false, File(dir, "mitra-tts.properties").exists())
        } finally { dir.deleteRecursively() }
    }

    @Test fun writesSherpaTeluguDeclarationAfterConfirmation() {
        val dir = tempDirectory()
        try {
            SherpaTtsImportMetadata.ensureTeluguDeclaration(dir, userConfirmed = true)
            assertEquals(
                "language=te\nengine=sherpa-onnx-vits\n",
                File(dir, "mitra-tts.properties").readText()
            )
        } finally { dir.deleteRecursively() }
    }

    @Test fun preservesAnExistingModelDeclaration() {
        val dir = tempDirectory()
        try {
            val manifest = File(dir, "mitra-tts.properties")
            manifest.writeText("language=en\nengine=sherpa-onnx-vits\n")
            SherpaTtsImportMetadata.ensureTeluguDeclaration(dir, userConfirmed = true)
            assertEquals("language=en\nengine=sherpa-onnx-vits\n", manifest.readText())
        } finally { dir.deleteRecursively() }
    }
}