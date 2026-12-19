package com.anji.offlineassistant

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.tensorflow.lite.Interpreter

@RunWith(AndroidJUnit4::class)
class LiteTextEmbedderRuntimeTest {
    @Test
    fun tensorflowLiteInterpreterApiIsPackaged() {
        assertNotNull(Interpreter::class.java)
        assertNotNull(Interpreter.Options())
    }
    @Test
    fun encoderSupportsInt32AndInt64TokenTensors() {
        val ids = longArrayOf(101, 102, 103)
        val int32 = encodeEmbeddingInput("input_ids", "INT32", ids, 5, 0L) as Array<*>
        assertArrayEquals(intArrayOf(101, 102, 103, 0, 0), int32[0] as IntArray)

        val int64 = encodeEmbeddingInput("input_ids", "INT64", ids, 5, 0L) as Array<*>
        assertArrayEquals(longArrayOf(101, 102, 103, 0, 0), int64[0] as LongArray)

        val mask = encodeEmbeddingInput("attention_mask", "INT64", ids, 5, 0L) as Array<*>
        assertArrayEquals(longArrayOf(1, 1, 1, 0, 0), mask[0] as LongArray)

        val tokenTypes = encodeEmbeddingInput("token_type_ids", "INT32", ids, 5, 0L) as Array<*>
        assertArrayEquals(intArrayOf(0, 0, 0, 0, 0), tokenTypes[0] as IntArray)
    }


    @Test
    fun wordPieceBoundaryNeverSplitsSupplementaryUnicodeCharacters() {
        val text = "a😀b"
        val afterEmoji = previousWordPieceBoundary(text, 3)
        assertEquals(1, afterEmoji)
        assertEquals("a", text.substring(0, afterEmoji))

        val afterB = previousWordPieceBoundary(text, text.length)
        assertEquals(3, afterB)
        assertEquals("b", text.substring(afterB))
    }
}
