package com.anji.offlineassistant

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AudioRecordReadPolicyTest {
    @Test fun acceptsZeroAsNoDataYet() {
        assertEquals(0, AudioRecordReadPolicy.requireValidCount(0))
    }

    @Test fun acceptsPositiveSampleCount() {
        assertEquals(256, AudioRecordReadPolicy.requireValidCount(256))
    }

    @Test fun rejectsAudioRecordErrorCodesForRecovery() {
        assertThrows(IllegalArgumentException::class.java) {
            AudioRecordReadPolicy.requireValidCount(-6)
        }
    }
}