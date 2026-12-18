package com.anji.offlineassistant

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import java.io.File
import java.nio.LongBuffer
import java.util.Locale
import kotlin.math.sqrt

/**
 * Small WordPiece + ONNX sentence-embedding adapter for multilingual BERT-style
 * models. The model and vocab are user-imported; no model download or network call
 * is performed. Expected files: model.onnx and vocab.txt.
 */
internal class OnnxTextEmbedder(
    modelFile: File,
    vocabularyFile: File,
    private val maxTokens: Int = 128
) : AutoCloseable {
    private val environment = OrtEnvironment.getEnvironment()
    private val session: OrtSession
    private val vocabulary: Map<String, Long>
    private val unknownId: Long
    private val clsId: Long
    private val sepId: Long

    init {
        require(modelFile.isFile && modelFile.canRead() && modelFile.length() > 0L) {
            "Select a readable, non-empty model.onnx file."
        }
        require(vocabularyFile.isFile && vocabularyFile.canRead()) {
            "The embedding model folder must contain vocab.txt."
        }
        require(maxTokens in 16..512)
        vocabulary = vocabularyFile.readLines(Charsets.UTF_8)
            .mapIndexedNotNull { index, token -> token.takeIf { it.isNotEmpty() }?.let { it to index.toLong() } }
            .toMap()
        unknownId = vocabulary["[UNK]"] ?: throw IllegalArgumentException("vocab.txt is missing [UNK].")
        clsId = vocabulary["[CLS]"] ?: throw IllegalArgumentException("vocab.txt is missing [CLS].")
        sepId = vocabulary["[SEP]"] ?: throw IllegalArgumentException("vocab.txt is missing [SEP].")
        val options = OrtSession.SessionOptions()
        session = try { environment.createSession(modelFile.absolutePath, options) } finally { options.close() }
        require(session.inputNames.contains("input_ids")) {
            "The ONNX model must expose an input named input_ids."
        }
        require(session.inputNames.contains("attention_mask")) {
            "The ONNX model must expose an attention_mask input."
        }
    }

    @Synchronized
    fun embed(text: String): FloatArray {
        val body = text.trim()
        require(body.isNotEmpty()) { "Cannot embed an empty message." }
        val pieces = tokenize(body).take(maxTokens - 2)
        val ids = longArrayOf(clsId) + pieces.toLongArray() + longArrayOf(sepId)
        val mask = LongArray(ids.size) { 1L }
        val tokenTypes = LongArray(ids.size)
        val tensors = mutableListOf<OnnxTensor>()
        try {
            val inputs = linkedMapOf<String, OnnxTensor>()
            fun tensor(values: LongArray): OnnxTensor =
                OnnxTensor.createTensor(environment, LongBuffer.wrap(values), longArrayOf(1L, values.size.toLong()))
                    .also { tensors += it }
            inputs["input_ids"] = tensor(ids)
            inputs["attention_mask"] = tensor(mask)
            if (session.inputNames.contains("token_type_ids")) inputs["token_type_ids"] = tensor(tokenTypes)
            session.run(inputs).use { result ->
                val outputName = session.outputNames.firstOrNull { it.contains("last_hidden_state", true) }
                    ?: session.outputNames.first()
                val raw = result.get(outputName).get().value
                val pooled = when (raw) {
                    is Array<*> -> {
                        val first = raw.firstOrNull()
                        when (first) {
                            is Array<*> -> {
                                val tokenVectors = first.filterIsInstance<FloatArray>()
                                require(tokenVectors.size >= ids.size) {
                                    "The ONNX output sequence is shorter than the tokenized input."
                                }
                                val sum = FloatArray(tokenVectors.first().size)
                                // Exclude [CLS] and [SEP] from mean pooling.
                                for (index in 1 until tokenVectors.size - 1) {
                                    val vector = tokenVectors[index]
                                    require(vector.size == sum.size) { "Inconsistent ONNX embedding dimensions." }
                                    for (dimension in sum.indices) sum[dimension] += vector[dimension]
                                }
                                val count = maxOf(1, tokenVectors.size - 2).toFloat()
                                FloatArray(sum.size) { sum[it] / count }
                            }
                            is FloatArray -> first
                            else -> throw IllegalStateException("Unsupported ONNX embedding output shape.")
                        }
                    }
                    else -> throw IllegalStateException("Unsupported ONNX embedding output.")
                }
                return normalize(pooled)
            }
        } finally {
            tensors.forEach { try { it.close() } catch (_: Exception) { } }
        }
    }

    private fun tokenize(text: String): List<Long> {
        val basic = mutableListOf<String>()
        val current = StringBuilder()
        fun flush() {
            if (current.isNotEmpty()) {
                basic += current.toString()
                current.setLength(0)
            }
        }
        val normalized = if (vocabulary.containsKey("The")) text else text.lowercase(Locale.ROOT)
        normalized.codePoints().forEach { cp ->
            when {
                Character.isWhitespace(cp) || Character.isSpaceChar(cp) -> flush()
                isPunctuation(cp) -> {
                    flush()
                    basic += String(Character.toChars(cp))
                }
                else -> current.append(String(Character.toChars(cp)))
            }
        }
        flush()
        val output = mutableListOf<Long>()
        for (word in basic) {
            if (word in vocabulary) {
                output += vocabulary.getValue(word)
                continue
            }
            var start = 0
            val subTokens = mutableListOf<Long>()
            var failed = false
            while (start < word.length) {
                var end = word.length
                var found: String? = null
                while (start < end) {
                    val fragment = word.substring(start, end)
                    val candidate = if (start == 0) fragment else "##$fragment"
                    if (candidate in vocabulary) {
                        found = candidate
                        break
                    }
                    end--
                }
                if (found == null) {
                    failed = true
                    break
                }
                subTokens += vocabulary.getValue(found)
                start = end
            }
            if (failed) output += unknownId else output += subTokens
            if (output.size >= maxTokens - 2) break
        }
        if (output.isEmpty()) output += unknownId
        return output
    }

    private fun isPunctuation(codePoint: Int): Boolean {
        val type = Character.getType(codePoint)
        return type == Character.CONNECTOR_PUNCTUATION.toInt() ||
            type == Character.DASH_PUNCTUATION.toInt() ||
            type == Character.START_PUNCTUATION.toInt() ||
            type == Character.END_PUNCTUATION.toInt() ||
            type == Character.OTHER_PUNCTUATION.toInt() ||
            type == Character.INITIAL_QUOTE_PUNCTUATION.toInt() ||
            type == Character.FINAL_QUOTE_PUNCTUATION.toInt()
    }

    private fun normalize(vector: FloatArray): FloatArray {
        require(vector.isNotEmpty() && vector.size <= 16384)
        var squared = 0.0
        vector.forEach {
            require(it.isFinite()) { "The embedding model returned a non-finite value." }
            squared += it.toDouble() * it
        }
        val norm = sqrt(squared).toFloat()
        require(norm > 1e-8f) { "The embedding model returned a zero vector." }
        return FloatArray(vector.size) { vector[it] / norm }
    }

    override fun close() {
        session.close()
    }
}
