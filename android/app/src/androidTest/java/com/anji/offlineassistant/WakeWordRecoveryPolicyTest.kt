package com.anji.offlineassistant

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WakeWordRecoveryPolicyTest {
    @Test fun retriesContinueWithCappedExponentialBackoff() {
        assertEquals(
            listOf(500L, 1_000L, 2_000L, 4_000L, 8_000L, 16_000L, 30_000L, 30_000L),
            (1..8).mapNotNull(WakeWordRecoveryPolicy::delayMs)
        )
        assertNull(WakeWordRecoveryPolicy.delayMs(0))
        assertNull(WakeWordRecoveryPolicy.delayMs(-1))
    }

    @Test fun microphoneDiagnosticsDistinguishSilenceFromUsableSignal() {
        assertEquals("low", WakeWordAudioDiagnostics.levelLabel(0f))
        assertEquals("low", WakeWordAudioDiagnostics.levelLabel(0.002f))
        assertEquals("signal", WakeWordAudioDiagnostics.levelLabel(0.01f))
        assertEquals("low", WakeWordAudioDiagnostics.levelLabel(Float.NaN))
    }
}
