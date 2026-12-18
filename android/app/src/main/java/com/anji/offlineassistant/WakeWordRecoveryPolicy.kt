package com.anji.offlineassistant

/** Bounded retry schedule for recoverable wake-word/audio listener failures. */
internal object WakeWordRecoveryPolicy {
    const val MAX_ATTEMPTS = 5

    fun delayMs(attempt: Int): Long? =
        if (attempt in 1..MAX_ATTEMPTS) (500L shl (attempt - 1)).coerceAtMost(8_000L) else null
}
