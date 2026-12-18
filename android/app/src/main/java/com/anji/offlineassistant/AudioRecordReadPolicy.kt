package com.anji.offlineassistant

/** Treat AudioRecord error codes as failures so recovery can restart the recorder. */
internal object AudioRecordReadPolicy {
    fun requireValidCount(count: Int): Int {
        require(count >= 0) { "Microphone capture failed (AudioRecord.read=$count)." }
        return count
    }
}