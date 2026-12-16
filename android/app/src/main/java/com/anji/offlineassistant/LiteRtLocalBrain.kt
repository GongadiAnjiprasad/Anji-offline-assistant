package com.anji.offlineassistant

import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.Message
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Local-only LiteRT-LM implementation.
 * The user supplies a .litertlm model file; this class never downloads models
 * and never falls back to a network service.
 */
class LiteRtLocalBrain : LocalBrain {
    private val lock = Mutex()
    @Volatile private var currentState = LocalBrain.State.NOT_CONFIGURED
    @Volatile private var error: String? = null
    private var engine: Engine? = null
    private var conversation: Conversation? = null

    override val state: LocalBrain.State get() = currentState
    override val lastError: String? get() = error

    override suspend fun initialize(modelDirectory: File) = withContext(Dispatchers.IO) {
        lock.withLock {
            closeInternal()
            currentState = LocalBrain.State.LOADING
            error = null
            try {
                val model = when {
                    modelDirectory.isFile && modelDirectory.extension.equals("litertlm", true) -> modelDirectory
                    modelDirectory.isDirectory -> modelDirectory.listFiles()
                        ?.filter { it.isFile && it.extension.equals("litertlm", true) }
                        ?.sortedBy { it.name }
                        ?.firstOrNull()
                    else -> null
                } ?: run {
                    currentState = LocalBrain.State.MODEL_MISSING
                    throw IllegalArgumentException("Select a folder containing a .litertlm model file.")
                }

                val modelEngine = Engine(
                    EngineConfig(
                        modelPath = model.absolutePath,
                        backend = Backend.CPU(),
                        cacheDir = modelDirectory.parentFile?.resolve("litert-cache")?.absolutePath
                    )
                )
                modelEngine.initialize()
                engine = modelEngine
                conversation = modelEngine.createConversation(
                    ConversationConfig(
                        systemInstruction = Contents.of(
                            "You are Hello, a friendly, respectful offline personal assistant. " +
                            "Understand Telugu, English and naturally mixed Tenglish. Reply in the " +
                            "user's language and script style. Be conversational, situation-aware, " +
                            "warm and occasionally playful; use light jokes only when appropriate. " +
                            "Never claim to have real human feelings or to have performed an action " +
                            "unless it actually happened. Ask concise clarifying questions when needed. " +
                            "Protect privacy and request confirmation before sensitive phone actions."
                        )
                    )
                )
                currentState = LocalBrain.State.READY
            } catch (t: Throwable) {
                closeInternal()
                if (currentState != LocalBrain.State.MODEL_MISSING) currentState = LocalBrain.State.ERROR
                error = t.message ?: t.javaClass.simpleName
                throw t
            }
        }
    }

    override suspend fun reply(
        userMessage: String,
        recentContext: List<String>,
        personaInstructions: String
    ): String = withContext(Dispatchers.IO) {
        lock.withLock {
            val active = conversation
            if (active == null || currentState != LocalBrain.State.READY) {
                throw IllegalStateException("Offline AI model is not loaded.")
            }
            currentState = LocalBrain.State.GENERATING
            try {
                val context = recentContext.takeLast(12).joinToString("\n")
                val prompt = buildString {
                    if (context.isNotBlank()) {
                        append("Recent conversation context (for continuity only):\n")
                        append(context.takeLast(7000))
                        append("\n\n")
                    }
                    if (personaInstructions.isNotBlank()) {
                        append("Additional conversation guidance: ")
                        append(personaInstructions.take(1200))
                        append("\n\n")
                    }
                    append(userMessage)
                }
                val answer = active.sendMessage(Message.user(prompt)).toString().trim()
                if (answer.isBlank()) throw IllegalStateException("The local model returned an empty response.")
                answer
            } finally {
                currentState = LocalBrain.State.READY
            }
        }
    }

    override fun cancel() {
        try { conversation?.cancelProcess() } catch (_: Exception) { }
    }

    private fun closeInternal() {
        try { conversation?.close() } catch (_: Exception) { }
        conversation = null
        try { engine?.close() } catch (_: Exception) { }
        engine = null
    }

    override fun close() {
        cancel()
        closeInternal()
        currentState = LocalBrain.State.NOT_CONFIGURED
    }
}
