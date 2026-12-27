package com.anji.offlineassistant

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class GuidedSetupCommandsTest {
    @Test
    fun recognizesOnlyTheLocalSetupEntryPoint() {
        assertTrue(GuidedSetupCommands.matches("Guided setup!"))
        assertTrue(GuidedSetupCommands.matches("setup permissions"))
        assertTrue(GuidedSetupCommands.matches("సెటప్"))
        assertFalse(GuidedSetupCommands.matches("tell me about setup"))
        assertFalse(GuidedSetupCommands.matches("online AI settings"))
    }
}
