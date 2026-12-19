package com.anji.offlineassistant

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Runs real TFLite inference + cross-language SQLite recall when the optional model is installed. */
@RunWith(AndroidJUnit4::class)
class ImportedMultilingualE5EndToEndTest {
    @Test
    fun realModelEmbedsTeluguAndEnglishAndRetrievesAcrossLanguages() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val directory = File(context.filesDir, "semantic-model")
        val model = File(directory, "model.tflite")
        val tokenizer = File(directory, "sentencepiece.bpe.model")
        assumeTrue("Import multilingual-e5-small to run this real-model test.", model.isFile && tokenizer.isFile)
        SentencePieceLiteTextEmbedder(model, tokenizer).use { embedder ->
            val dbName = "semantic_e5_e2e.db"
            val memory = ConversationMemory(context, dbName)
            try {
                memory.clear()
                val storedId = memory.add("user", "హైదరాబాద్‌లో నాకు మంచి software ఉద్యోగం కావాలి")
                val passageVector = embedder.embed("హైదరాబాద్‌లో నాకు మంచి software ఉద్యోగం కావాలి")
                assertEquals(384, passageVector.size)
                assertTrue(passageVector.all { it.isFinite() })
                memory.saveEmbedding(storedId, "multilingual-e5-small", passageVector)
                val queryVector = embedder.embedQuery("I am looking for a software job in Hyderabad")
                assertEquals(384, queryVector.size)
                val matches = memory.semanticSearch(queryVector, "multilingual-e5-small", 5)
                assertTrue("Expected cross-language Telugu/English memory match.", matches.any { it.id == storedId })
            } finally {
                memory.clear()
                memory.close()
                context.deleteDatabase(dbName)
            }
        }
    }
}
