package com.anji.offlineassistant

import org.tensorflow.lite.Interpreter
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import kotlin.math.sqrt

internal fun previousWordPieceBoundary(text: String, endIndex: Int): Int {
    require(endIndex in 1..text.length)
    return text.offsetByCodePoints(endIndex, -1)
}

/**
 * Builds fixed-shape tokenizer input for TFLite models exported with int32 or
 * int64 token tensors. Both are used by published LiteRT transformer exports.
 */
internal fun encodeEmbeddingInput(
    inputName: String,
    tensorType: String,
    tokenIds: LongArray,
    maxTokens: Int,
    padId: Long
): Any {
    require(inputName in setOf("input_ids", "attention_mask", "token_type_ids"))
    require(maxTokens > 0 && tokenIds.size <= maxTokens)
    fun valueAt(index: Int): Long = when (inputName) {
        "input_ids" -> if (index < tokenIds.size) tokenIds[index] else padId
        "attention_mask" -> if (index < tokenIds.size) 1L else 0L
        else -> 0L
    }
    return when (tensorType) {
        "INT32" -> arrayOf(IntArray(maxTokens) { index ->
            val value = valueAt(index)
            require(value in Int.MIN_VALUE.toLong()..Int.MAX_VALUE.toLong()) {
                "Token ID exceeds int32 range."
            }
            value.toInt()
        })
        "INT64" -> arrayOf(LongArray(maxTokens) { index -> valueAt(index) })
        else -> throw IllegalArgumentException("Unsupported embedding input type: $tensorType")
    }
}

/** Shared on-device semantic embedding contract. Stored messages use embed(); retrieval uses embedQuery(). */
internal interface SemanticTextEmbedder : AutoCloseable {
    fun embed(text: String): FloatArray
    fun embedQuery(text: String): FloatArray = embed(text)
}

/**
 * Local WordPiece embedding adapter for an explicitly exported TFLite model.
 * Contract: int32 or int64 inputs named input_ids, attention_mask and optionally token_type_ids,
 * fixed shape [1, maxTokens]; float32 output [1, dimensions] or [1, maxTokens, dimensions].
 * Vocabulary must match the model. ONNX files cannot be loaded by this adapter.
 */
internal class LiteTextEmbedder(
    modelFile: File,
    vocabularyFile: File,
    private val maxTokens: Int = 128
) : SemanticTextEmbedder {
    private val interpreter: Interpreter
    private val vocabulary: Map<String, Long>
    private val unknownId: Long
    private val clsId: Long
    private val sepId: Long

    init {
        require(modelFile.isFile && modelFile.canRead() && modelFile.length() > 0)
        require(vocabularyFile.isFile && vocabularyFile.canRead())
        require(maxTokens in 16..512)
        vocabulary = vocabularyFile.readLines(Charsets.UTF_8)
            .mapIndexedNotNull { index, token -> token.takeIf { it.isNotEmpty() }?.let { it to index.toLong() } }
            .toMap()
        unknownId = vocabulary["[UNK]"] ?: error("vocab.txt is missing [UNK].")
        clsId = vocabulary["[CLS]"] ?: error("vocab.txt is missing [CLS].")
        sepId = vocabulary["[SEP]"] ?: error("vocab.txt is missing [SEP].")
        interpreter = Interpreter(modelFile, Interpreter.Options().setNumThreads(2))
        try {
            require(interpreter.inputTensorCount in 2..3 && interpreter.outputTensorCount == 1) {
                "Expected two or three inputs and one embedding output."
            }
            val names = (0 until interpreter.inputTensorCount).map { inputName(it) }
            require(names.containsAll(listOf("input_ids", "attention_mask")) &&
                names.all { it in setOf("input_ids", "attention_mask", "token_type_ids") } &&
                names.distinct().size == names.size) { "Unsupported embedding input names: $names" }
            for (i in names.indices) {
                val tensor = interpreter.getInputTensor(i)
                require(tensor.dataType().toString() in setOf("INT32", "INT64") &&
                    tensor.shape().contentEquals(intArrayOf(1, maxTokens))) {
                    "Embedding inputs must be int32 or int64 [1, $maxTokens]."
                }
            }
            val output = interpreter.getOutputTensor(0)
            val shape = output.shape()
            require(output.dataType().toString() == "FLOAT32" &&
                ((shape.size == 2 && shape[0] == 1) ||
                 (shape.size == 3 && shape[0] == 1 && shape[1] == maxTokens)) &&
                shape.last() in 1..16384) { "Unsupported embedding output shape or type." }
        } catch (e: Exception) {
            interpreter.close()
            throw e
        }
    }

    private fun inputName(index: Int): String =
        interpreter.getInputTensor(index).name().substringAfterLast('/').substringBefore(':')
            .removePrefix("serving_default_")

    @Synchronized
    override fun embed(text: String): FloatArray {
        require(text.isNotBlank()) { "Cannot embed an empty message." }
        val ids = longArrayOf(clsId) + tokenize(text.trim()).take(maxTokens - 2).toLongArray() + longArrayOf(sepId)
        val padId = vocabulary["[PAD]"] ?: 0L
        val inputs = Array<Any>(interpreter.inputTensorCount) { i ->
            val tensor = interpreter.getInputTensor(i)
            encodeEmbeddingInput(inputName(i), tensor.dataType().toString(), ids, maxTokens, padId)
        }
        val shape = interpreter.getOutputTensor(0).shape()
        val output = ByteBuffer.allocateDirect(interpreter.getOutputTensor(0).numBytes()).order(ByteOrder.nativeOrder())
        interpreter.runForMultipleInputsOutputs(inputs, mutableMapOf<Int, Any>(0 to output))
        output.rewind()
        val dimensions = shape.last()
        val sum = FloatArray(dimensions)
        if (shape.size == 2) {
            for (d in sum.indices) sum[d] = output.float
        } else {
            for (token in 0 until maxTokens) {
                for (d in sum.indices) {
                    val value = output.float
                    if (token in 1 until ids.size - 1) sum[d] += value
                }
            }
        }
        return normalize(sum)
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
            // WordPiece boundaries must align to Unicode code points. Decrementing
            // UTF-16 char offsets can split a supplementary character in half.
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
                    if (end == 0) break
                    end = previousWordPieceBoundary(word, end)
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

    override fun close() = interpreter.close()
}
