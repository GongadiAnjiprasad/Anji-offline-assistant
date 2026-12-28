package com.anji.offlineassistant

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SherpaVitsModelCompatibilityTest {
    private fun modelDirectory(): File {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        return File(context.cacheDir, "vits-check-${System.nanoTime()}").apply {
            mkdirs()
            File(this, "model.onnx").writeBytes(byteArrayOf(1))
            File(this, "tokens.txt").writeText("token")
        }
    }

    @Test fun acceptsSingleSherpaVitsModelForEnglish() {
        val dir = modelDirectory()
        try {
            val files = SherpaVitsModelCompatibility.resolve(dir, "en-IN")
            assertEquals("model.onnx", files.model.name)
            assertEquals("tokens.txt", files.tokens.name)
        } finally { dir.deleteRecursively() }
    }

    @Test fun requiresExplicitTeluguLanguageAndEngineDeclaration() {
        val dir = modelDirectory()
        try {
            assertThrows(IllegalArgumentException::class.java) {
                SherpaVitsModelCompatibility.resolve(dir, "te-IN")
            }
            File(dir, "mitra-tts.properties").writeText("language=te\nengine=sherpa-onnx-vits\n")
            val files = SherpaVitsModelCompatibility.resolve(dir, "te-IN")
            assertNotNull(files.model)
        } finally { dir.deleteRecursively() }
    }

    @Test fun readsOptionalSpeakerIdAndDefaultsToZero() {
        val dir = modelDirectory()
        try {
            assertEquals(0, SherpaVitsModelCompatibility.resolve(dir, "en-IN").speakerId)
            File(dir, "mitra-tts.properties").writeText(
                "language=en\nengine=sherpa-onnx-vits\nspeakerId=351\n"
            )
            assertEquals(351, SherpaVitsModelCompatibility.resolve(dir, "en-IN").speakerId)
        } finally { dir.deleteRecursively() }
    }

    @Test fun rejectsInvalidSpeakerId() {
        val dir = modelDirectory()
        try {
            File(dir, "mitra-tts.properties").writeText(
                "language=en\nengine=sherpa-onnx-vits\nspeakerId=not-a-number\n"
            )
            assertThrows(IllegalArgumentException::class.java) {
                SherpaVitsModelCompatibility.resolve(dir, "en-IN")
            }
        } finally { dir.deleteRecursively() }
    }

    @Test fun rejectsAmbiguousMultipleOnnxModels() {
        val dir = modelDirectory()
        try {
            File(dir, "second.onnx").writeBytes(byteArrayOf(2))
            assertThrows(IllegalArgumentException::class.java) {
                SherpaVitsModelCompatibility.resolve(dir, "en-IN")
            }
        } finally { dir.deleteRecursively() }
    }

    @Test fun rejectsIncorrectTeluguEngineDeclaration() {
        val dir = modelDirectory()
        try {
            File(dir, "mitra-tts.properties").writeText("language=te\nengine=piper\n")
            assertThrows(IllegalArgumentException::class.java) {
                SherpaVitsModelCompatibility.resolve(dir, "te-IN")
            }
        } finally { dir.deleteRecursively() }
    }
    @Test fun rejectsTeluguModelWhenAppLanguageIsEnglish() {
        val dir = modelDirectory()
        try {
            File(dir, "mitra-tts.properties").writeText("language=te\nengine=sherpa-onnx-vits\n")
            assertThrows(IllegalArgumentException::class.java) {
                SherpaVitsModelCompatibility.resolve(dir, "en-IN")
            }
        } finally { dir.deleteRecursively() }
    }

    @Test fun rejectsUnsupportedDeclaredLanguage() {
        val dir = modelDirectory()
        try {
            File(dir, "mitra-tts.properties").writeText("language=hi\nengine=sherpa-onnx-vits\n")
            assertThrows(IllegalArgumentException::class.java) {
                SherpaVitsModelCompatibility.resolve(dir, "hi-IN")
            }
        } finally { dir.deleteRecursively() }
    }

}
