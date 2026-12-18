package com.anji.offlineassistant

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SpeechPlaybackGateTest {
    @Test fun callPauseInvalidatesSynthesisBeforeAudioTrackExists() {
        val gate = SpeechPlaybackGate()
        val inFlight = gate.begin()
        assertNotNull(inFlight)
        gate.pause()
        assertFalse(gate.isActive(inFlight!!))
        assertNull(gate.begin())
    }

    @Test fun callEndAllowsOnlyFreshSpeechTicket() {
        val gate = SpeechPlaybackGate()
        val beforeCall = gate.begin()!!
        gate.pause()
        gate.resume()
        val afterCall = gate.begin()
        assertNotNull(afterCall)
        assertFalse(gate.isActive(beforeCall))
        assertTrue(gate.isActive(afterCall!!))
    }

    @Test fun stopCancelsCurrentUtteranceButAllowsNextOne() {
        val gate = SpeechPlaybackGate()
        val stopped = gate.begin()!!
        gate.cancel()
        assertFalse(gate.isActive(stopped))
        val next = gate.begin()
        assertNotNull(next)
        assertTrue(gate.isActive(next!!))
    }
}