package com.anji.offlineassistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AssistantModeTest {
    @Test
    fun allSixModesHaveStableKeysAndLabels() {
        assertEquals(listOf("normal", "fast", "focus", "driving", "learning", "silent"), AssistantMode.entries.map { it.key })
        assertEquals(listOf("Normal", "Fast / Direct", "Focus", "Driving", "Learning", "Silent"), AssistantMode.entries.map { it.label })
    }

    @Test
    fun unknownOrMissingModeSafelyDefaultsToNormal() {
        assertEquals(AssistantMode.NORMAL, AssistantMode.fromStored(null))
        assertEquals(AssistantMode.NORMAL, AssistantMode.fromStored("not-a-mode"))
        assertEquals(AssistantMode.DRIVING, AssistantMode.fromStored("DRIVING"))
    }

    @Test
    fun silentModeDisablesSpeechButOtherModesKeepItEnabled() {
        assertFalse(AssistantMode.SILENT.speechEnabled)
        assertTrue(AssistantMode.entries.filter { it != AssistantMode.SILENT }.all { it.speechEnabled })
    }

    @Test
    fun modePromptsContainModeSpecificSafetyAndStyleRules() {
        assertTrue(AssistantModePolicy.instructions(AssistantMode.DRIVING).contains("stop safely"))
        assertTrue(AssistantModePolicy.instructions(AssistantMode.LEARNING).contains("clear steps"))
        assertTrue(AssistantModePolicy.instructions(AssistantMode.FOCUS).contains("Avoid jokes"))
        assertTrue(AssistantModePolicy.instructions(AssistantMode.FAST).contains("brief"))
        assertTrue(AssistantModePolicy.instructions(AssistantMode.SILENT).contains("Do not speak audio"))
    }
}
