package com.anji.offlineassistant

import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Minimal boundary used by the hybrid brain for optional online replies. */
internal interface OnlineReplyGateway {
    val enabled: Boolean
    suspend fun reply(
        userMessage: String,
        recentContext: List<String>,
        personaInstructions: String
    ): String
    fun cancel()
}

internal enum class ReplySource { LOCAL, ONLINE, ONLINE_FALLBACK }

/**
 * Keeps all local-only operations local and tries the optional online gateway
 * only for open-ended replies. A failed online request falls back to the installed
 * on-device model; caller cancellation is never converted into a second request.
 */
internal class HybridBrain(
    private val local: LocalBrain,
    private val online: OnlineReplyGateway?
) : LocalBrain {
    /* A brain has one active reply at a time. This also keeps the online client's
     * active-call tracking unambiguous when the activity and another caller overlap. */
    private val replyLock = Mutex()

    @Volatile var lastReplySource: ReplySource = ReplySource.LOCAL
        private set
    @Volatile var lastOnlineError: String? = null
        private set
    val onlineEnabled: Boolean get() = online?.enabled == true

    override val state: LocalBrain.State get() = local.state
    override val lastError: String? get() = local.lastError

    override suspend fun initialize(modelDirectory: File) = replyLock.withLock {
        local.initialize(modelDirectory)
    }

    override suspend fun reply(
        userMessage: String,
        recentContext: List<String>,
        personaInstructions: String
    ): String = replyLock.withLock {
        val gateway = online
        if (gateway != null && gateway.enabled) {
            try {
                val answer = withContext(Dispatchers.IO) {
                    gateway.reply(userMessage, recentContext, personaInstructions)
                }
                if (gateway.enabled && answer.isNotBlank()) {
                    lastOnlineError = null
                    lastReplySource = ReplySource.ONLINE
                    return@withLock answer
                }
                // Never return text produced after the user withdrew consent.
                // A disable without caller cancellation can still use the local model.
                lastOnlineError = if (!gateway.enabled) {
                    "Online AI was disabled during the request."
                } else {
                    "Online AI returned an empty response."
                }
            } catch (cancelled: CancellationException) {
                val callerCancelled = currentCoroutineContext()[Job]?.isActive == false
                if (gateway.enabled || callerCancelled) {
                    // Cancellation belongs to the caller (for example activity
                    // destruction). Do not turn it into a new online/local request.
                    throw cancelled
                }
                // The user withdrew online consent while this caller remains active.
                // Fall through to the local model rather than returning late cloud text.
                lastOnlineError = "Online AI was disabled during the request."
            } catch (failure: Exception) {
                lastOnlineError = if (!gateway.enabled) {
                    "Online AI was disabled during the request."
                } else {
                    failure.message?.take(300) ?: failure.javaClass.simpleName
                }
            }
        } else {
            lastOnlineError = null
        }

        val answer = local.reply(userMessage, recentContext, personaInstructions)
        lastReplySource = if (lastOnlineError == null) ReplySource.LOCAL else ReplySource.ONLINE_FALLBACK
        answer
    }

    // Retrieval and tool planning never leave the device, even in the online build.
    override suspend fun expandMemoryQuery(query: String): List<String> = replyLock.withLock {
        local.expandMemoryQuery(query)
    }

    override suspend fun planAgentStep(
        goal: String,
        context: List<String>,
        tools: List<Pair<String, String>>,
        results: List<String>,
        personaInstructions: String
    ): String? = replyLock.withLock {
        local.planAgentStep(goal, context, tools, results, personaInstructions)
    }

    /** Cancel only the provider request, leaving the local model available for fallback. */
    fun cancelOnline() {
        online?.cancel()
    }

    override fun cancel() {
        try {
            cancelOnline()
        } finally {
            local.cancel()
        }
    }

    override fun close() {
        try {
            cancelOnline()
        } finally {
            local.close()
        }
    }
}
