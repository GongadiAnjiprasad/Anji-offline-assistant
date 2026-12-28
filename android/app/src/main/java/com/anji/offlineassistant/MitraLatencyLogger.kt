package com.anji.offlineassistant

import android.util.Log

/** Duration-only diagnostics for physical-device latency investigations. */
internal object MitraLatencyLogger {
    fun log(operation: String, startedNanos: Long, vararg fields: Pair<String, Any?>) {
        val durationMs = (System.nanoTime() - startedNanos) / 1_000_000L
        val details = fields.joinToString(" ") { "${it.first}=${it.second}" }
        Log.i("MitraLatency", "$operation duration_ms=$durationMs${if (details.isEmpty()) "" else " $details"}")
    }
}
