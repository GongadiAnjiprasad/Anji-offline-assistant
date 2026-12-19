package com.anji.offlineassistant

import com.anji.offlineassistant.semantic.sentencepiece.SentencePieceTokenizer
import org.tensorflow.lite.Interpreter
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sqrt

/** Offline multilingual-E5-small adapter using its matching XLM-R SentencePiece tokenizer. */
internal class SentencePieceLiteTextEmbedder(
    modelFile: File,
    sentencePieceModelFile: File,
    private val maxTokens: Int = 512
) : SemanticTextEmbedder {
    private val tokenizer: SentencePieceTokenizer
    private val interpreter: Interpreter
    private val bosId: Long
    private val eosId: Long
    private val padId: Long

    init {
        require(modelFile.isFile && modelFile.canRead() && modelFile.length() > 0) { "Missing model.tflite." }
        require(sentencePieceModelFile.isFile && sentencePieceModelFile.canRead()) { "Missing sentencepiece.bpe.model." }
        require(maxTokens in 16..512)
        tokenizer = SentencePieceTokenizer.load(sentencePieceModelFile.toPath())
        bosId = tokenizer.pieceToId("<s>").toLong()
        eosId = tokenizer.pieceToId("</s>").toLong()
        padId = tokenizer.pieceToId("<pad>").toLong()
        require(bosId != tokenizer.unknownId().toLong() &&
            eosId != tokenizer.unknownId().toLong() && padId != tokenizer.unknownId().toLong()) {
            "SentencePiece model is missing XLM-R special tokens <s>, </s> or <pad>."
        }
        interpreter = Interpreter(modelFile, Interpreter.Options().setNumThreads(2))
        try {
            require(interpreter.inputTensorCount in 2..3 && interpreter.outputTensorCount == 1) {
                "Expected two or three inputs and one output."
            }
            val names = (0 until interpreter.inputTensorCount).map { inputName(it) }
            require(names.containsAll(listOf("input_ids", "attention_mask")) &&
                names.all { it in setOf("input_ids", "attention_mask", "token_type_ids") } &&
                names.distinct().size == names.size) { "Unsupported multilingual-E5 inputs: $names" }
            for (i in names.indices) {
                val tensor = interpreter.getInputTensor(i)
                require(tensor.dataType().toString() in setOf("INT32", "INT64") &&
                    tensor.shape().contentEquals(intArrayOf(1, maxTokens))) {
                    "Inputs must be int32/int64 [1, $maxTokens]."
                }
            }
            val output = interpreter.getOutputTensor(0)
            val shape = output.shape()
            require(output.dataType().toString() == "FLOAT32" &&
                ((shape.size == 2 && shape[0] == 1 && shape[1] == 384) ||
                    (shape.size == 3 && shape[0] == 1 && shape[1] == maxTokens && shape[2] == 384))) {
                "Expected float32 [1,384] or [1,$maxTokens,384], got " + shape.contentToString()
            }
        } catch (failure: Throwable) {
            interpreter.close()
            throw failure
        }
    }

    private fun inputName(index: Int): String =
        interpreter.getInputTensor(index).name().substringAfterLast('/').substringBefore(':')
            .removePrefix("serving_default_")

    @Synchronized
    override fun embed(text: String): FloatArray = embedWithPrefix("passage: ", text)

    @Synchronized
    override fun embedQuery(text: String): FloatArray = embedWithPrefix("query: ", text)

    private fun embedWithPrefix(prefix: String, text: String): FloatArray {
        require(text.isNotBlank()) { "Cannot embed an empty message." }
        val pieces = tokenizer.encode(prefix + text.trim())
        val ids = LongArray(minOf(pieces.size, maxTokens - 2) + 2)
        ids[0] = bosId
        for (i in 0 until ids.size - 2) ids[i + 1] = pieces[i].id().toLong()
        ids[ids.lastIndex] = eosId
        val inputs = Array<Any>(interpreter.inputTensorCount) { i ->
            val tensor = interpreter.getInputTensor(i)
            encodeEmbeddingInput(inputName(i), tensor.dataType().toString(), ids, maxTokens, padId)
        }
        val shape = interpreter.getOutputTensor(0).shape()
        val output = ByteBuffer.allocateDirect(interpreter.getOutputTensor(0).numBytes())
            .order(ByteOrder.nativeOrder())
        interpreter.runForMultipleInputsOutputs(inputs, mutableMapOf<Int, Any>(0 to output))
        output.rewind()
        val vector = FloatArray(384)
        if (shape.size == 2) {
            for (i in vector.indices) vector[i] = output.float
        } else {
            // The E5 mean-pooling mask includes BOS/EOS and excludes padding.
            for (token in 0 until maxTokens) {
                for (dimension in vector.indices) {
                    val value = output.float
                    if (token < ids.size) vector[dimension] += value
                }
            }
            for (dimension in vector.indices) vector[dimension] /= ids.size.toFloat()
        }
        return normalize(vector)
    }

    private fun normalize(vector: FloatArray): FloatArray {
        var squared = 0.0
        vector.forEach {
            require(it.isFinite()) { "Embedding model returned a non-finite value." }
            squared += it.toDouble() * it
        }
        val norm = sqrt(squared).toFloat()
        require(norm > 1e-8f) { "Embedding model returned a zero vector." }
        return FloatArray(vector.size) { vector[it] / norm }
    }

    override fun close() = interpreter.close()
}
