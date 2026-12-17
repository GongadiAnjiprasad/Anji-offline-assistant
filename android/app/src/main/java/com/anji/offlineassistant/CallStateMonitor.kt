package com.anji.offlineassistant

import android.content.Context
import android.telephony.PhoneStateListener
import android.telephony.TelephonyManager

/**
 * Observes cellular call state while the hands-free session is active.
 * Requires the user-granted READ_PHONE_STATE permission. VoIP app calls may
 * not be exposed by Android's telephony state API.
 */
@Suppress("DEPRECATION")
internal class CallStateMonitor(
    context: Context,
    private val onCallActiveChanged: (Boolean) -> Unit
) : AutoCloseable {
    companion object {
        fun isActiveCallState(state: Int): Boolean =
            state == TelephonyManager.CALL_STATE_RINGING ||
                state == TelephonyManager.CALL_STATE_OFFHOOK
    }

    private val telephony = context.getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
    @Volatile private var closed = false
    @Volatile private var callActive = false

    private val listener = object : PhoneStateListener() {
        override fun onCallStateChanged(state: Int, phoneNumber: String?) {
            if (closed) return
            val active = isActiveCallState(state)
            if (callActive != active) {
                callActive = active
                onCallActiveChanged(active)
            }
        }
    }

    fun start() {
        check(!closed) { "Call-state monitor is closed." }
        telephony.listen(listener, PhoneStateListener.LISTEN_CALL_STATE)
        val state = telephony.callState
        val active = isActiveCallState(state)
        callActive = active
        if (active) onCallActiveChanged(true)
    }

    override fun close() {
        if (closed) return
        closed = true
        try { telephony.listen(listener, PhoneStateListener.LISTEN_NONE) } catch (_: Exception) { }
    }
}
