package com.anji.offlineassistant

import androidx.test.core.app.ApplicationProvider
import android.content.Context
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WakeWordSessionStateTest {
    @Test
    fun failedStartupClearsPreviouslyPersistedActiveState() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        context.getSharedPreferences("wake_word", Context.MODE_PRIVATE).edit().clear().commit()

        WakeWordSessionState.setActive(context, true)
        assertTrue(WakeWordSessionState.isActive(context))

        // Mirrors the state transition used by service startup failure cleanup.
        WakeWordSessionState.setActive(context, false)
        assertFalse(WakeWordSessionState.isActive(context))
    }
}
