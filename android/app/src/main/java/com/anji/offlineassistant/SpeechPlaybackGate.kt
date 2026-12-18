package com.anji.offlineassistant

/** Invalidates speech in synthesis or playback when a call pauses output. */
internal class SpeechPlaybackGate {
    private var generation = 0L
    private var paused = false
    @Synchronized fun begin(): Long? {
        if (paused) return null
        generation += 1L
        return generation
    }
    @Synchronized fun isActive(ticket: Long): Boolean = !paused && ticket == generation
    /** Run only the short operation that starts playback while pause is excluded. */
    @Synchronized fun runIfActive(ticket: Long, action: () -> Unit): Boolean {
        if (paused || ticket != generation) return false
        action()
        return true
    }
    @Synchronized fun cancel() { generation += 1L }
    @Synchronized fun pause() { paused = true; generation += 1L }
    @Synchronized fun resume() { paused = false }
}