package com.anji.offlineassistant

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WakeWordModelFilesTest {
    private fun newTempDirectory(prefix: String): File {
        val directory = File.createTempFile(prefix, "-test")
        check(directory.delete())
        check(directory.mkdirs())
        return directory
    }

    @Test
    fun acceptsMobileInt8EncoderAndJoinerWithFp32Decoder() {
        val directory = newTempDirectory("mitra-kws-int8-")
        try {
            listOf(
                "encoder-epoch-12-avg-2-chunk-16-left-64.int8.onnx",
                "decoder-epoch-12-avg-2-chunk-16-left-64.onnx",
                "joiner-epoch-12-avg-2-chunk-16-left-64.int8.onnx",
                "tokens.txt",
                "keywords.txt"
            ).forEach { File(directory, it).writeText("test") }

            assertTrue(WakeWordModelFiles.isComplete(directory))
            assertTrue(requireNotNull(WakeWordModelFiles.resolve(directory, "encoder")).name.endsWith(".int8.onnx"))
            assertTrue(requireNotNull(WakeWordModelFiles.resolve(directory, "joiner")).name.endsWith(".int8.onnx"))
            assertEquals(
                "decoder-epoch-12-avg-2-chunk-16-left-64.onnx",
                requireNotNull(WakeWordModelFiles.resolve(directory, "decoder")).name
            )
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun prefersInt8WhenBothVariantsAreAvailableAndFallsBackToFp32() {
        val directory = newTempDirectory("mitra-kws-both-")
        try {
            val fp32 = File(directory, "encoder-epoch-12-avg-2-chunk-16-left-64.onnx").apply { writeText("fp32") }
            assertEquals(fp32, WakeWordModelFiles.resolve(directory, "encoder"))
            val int8 = File(directory, "encoder-epoch-12-avg-2-chunk-16-left-64.int8.onnx").apply { writeText("int8") }
            assertEquals(int8, WakeWordModelFiles.resolve(directory, "encoder"))
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun rejectsIncompleteModelDirectory() {
        val directory = newTempDirectory("mitra-kws-incomplete-")
        try {
            File(directory, "encoder-epoch-12-avg-2-chunk-16-left-64.int8.onnx").writeText("encoder")
            assertFalse(WakeWordModelFiles.isComplete(directory))
            assertNotNull(WakeWordModelFiles.candidates("joiner").firstOrNull())
        } finally {
            directory.deleteRecursively()
        }
    }
}
