package com.anji.offlineassistant

import android.content.Context

/** Shared persisted truth for whether the hands-free foreground service completed startup. */
internal object WakeWordSessionState {
    private const val PREFS = "wake_word"
    private const val KEY_ACTIVE = "active"

    fun setActive(context: Context, active: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_ACTIVE, active)
            .commit()
    }

    fun isActive(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_ACTIVE, false)
}
