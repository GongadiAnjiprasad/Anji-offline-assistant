package com.anji.offlineassistant

/** Exponential recovery that keeps retrying without a tight loop; delay caps at 30 seconds. */
internal object WakeWordRecoveryPolicy {
    fun delayMs(attempt: Int): Long? {
        if (attempt <= 0) return null
        val shift = (attempt - 1).coerceAtMost(6)
        return (500L shl shift).coerceAtMost(30_000L)
    }
}
