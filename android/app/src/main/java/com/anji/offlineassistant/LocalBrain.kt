package com.anji.offlineassistant

import java.io.File

/**
 * Stable boundary between the chat UI and an on-device language model.
 *
 * The runtime must never silently fall back to a network service. A model is loaded
 * only from app-private local storage after the user installs a compatible model.
 * Implementations must release native resources from [close].
 */
interface LocalBrain : AutoCloseable {
    enum class State {
        NOT_CONFIGURED,
        MODEL_MISSING,
        LOADING,
        READY,
        GENERATING,
        ERROR
    }

    val state: State
    val lastError: String?

    /** Load an already-installed local model. This must not download anything. */
    suspend fun initialize(modelDirectory: File)

    /** Generate a reply using only the supplied local conversation context. */
    suspend fun reply(
        userMessage: String,
        recentContext: List<String>,
        personaInstructions: String
    ): String

    /** Stream cumulative partial text while generating; defaults preserve older implementations. */
    suspend fun replyStream(
        userMessage: String,
        recentContext: List<String>,
        personaInstructions: String,
        onPartial: (String) -> Unit
    ): String {
        val answer = reply(userMessage, recentContext, personaInstructions)
        onPartial(answer)
        return answer
    }

    /**
     * Expand a memory-recall query using the already-loaded local model.
     * Implementations without query expansion return the original query only.
     */
    suspend fun expandMemoryQuery(query: String): List<String> = listOf(query)

    /** Ask the local model for one strict JSON tool/final step. Null means unsupported. */
    suspend fun planAgentStep(goal: String, context: List<String>, tools: List<Pair<String, String>>, results: List<String>, personaInstructions: String = ""): String? = null

    /** Stop the current generation, if one is running. */
    fun cancel()
}
