package com.anji.offlineassistant

import java.io.File

/**
 * Stable boundary between the chat UI and a reply engine.
 *
 * [LiteRtLocalBrain] is strictly local and loads only app-private models. The
 * optional [HybridBrain] may use a configured online gateway for open-ended replies,
 * but only after explicit opt-in and with local fallback. Implementations must
 * release resources from [close].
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

    /** Generate a reply from the supplied context; hybrid implementations require explicit opt-in. */
    suspend fun reply(
        userMessage: String,
        recentContext: List<String>,
        personaInstructions: String
    ): String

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
