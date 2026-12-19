package com.anji.offlineassistant

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.anji.offlineassistant.semantic.sentencepiece.SentencePieceTokenizer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SentencePieceTokenizerRuntimeTest {
    @Test
    fun matchesReferenceIdsAndUtf16SpansForUnicodeText() {
        val context = InstrumentationRegistry.getInstrumentation().context
        val tokenizer = context.assets.open("tiny-unigram-identity.model").use {
            SentencePieceTokenizer.load(it)
        }

        val simple = tokenizer.encode("a")
        assertArrayEquals(intArrayOf(18), simple.map { it.id() }.toIntArray())

        val emojiText = "I love 🍕 pizza"
        val pieces = tokenizer.encode(emojiText)
        assertArrayEquals(
            intArrayOf(5, 294, 65, 83, 5, 274, 5, 23, 12, 45, 45, 11),
            pieces.map { it.id() }.toIntArray()
        )
        val pizza = pieces.first { it.id() == 274 }
        assertEquals("🍕", emojiText.substring(pizza.start(), pizza.end()))
        assertEquals(7, pizza.start())
        assertEquals(9, pizza.end())

        val telugu = tokenizer.encode("తెలుగు")
        assertTrue(telugu.isNotEmpty())
        assertTrue(telugu.all { it.id() in 0 until tokenizer.vocabularySize() })
    }

    @Test
    fun supportsBpeModels() {
        val context = InstrumentationRegistry.getInstrumentation().context
        val tokenizer = context.assets.open("tiny-bpe.model").use { SentencePieceTokenizer.load(it) }
        assertEquals(SentencePieceTokenizer.Algorithm.BPE, tokenizer.algorithm())
        assertArrayEquals(intArrayOf(8), tokenizer.encode("a").map { it.id() }.toIntArray())
        assertArrayEquals(
            intArrayOf(177, 246, 48, 186, 183, 38, 129),
            tokenizer.encode("Hello world").map { it.id() }.toIntArray()
        )
    }

    @Test
    fun supportsSentencePieceByteFallback() {
        val context = InstrumentationRegistry.getInstrumentation().context
        val tokenizer = context.assets.open("tiny-unigram-bytefb.model").use { SentencePieceTokenizer.load(it) }
        val pieces = tokenizer.encode("3.14159 x 42 = 1024?")
        assertTrue(pieces.isNotEmpty())
        assertTrue(pieces.any { tokenizer.isByte(it.id()) })
    }
}
