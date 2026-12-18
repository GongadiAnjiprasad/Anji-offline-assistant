package com.anji.offlineassistant

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TenglishCommandNormalizerTest {
    @Test
    fun normalizesAgentTaskListAndRunCommands() {
        assertEquals("agent tasks", TenglishCommandNormalizer.normalize("agent tasks chupinchu"))
        assertEquals("agent tasks", TenglishCommandNormalizer.normalize("automation tasks chupinchu"))
        assertEquals("agent run", TenglishCommandNormalizer.normalize("agent run chey"))
    }

    @Test
    fun normalizesApproveCancelAndRetryWithTaskIds() {
        assertEquals("agent approve #12", TenglishCommandNormalizer.normalize("agent approve chey 12"))
        assertEquals("agent cancel #7", TenglishCommandNormalizer.normalize("task cancel chey #7"))
        assertEquals("agent retry #3", TenglishCommandNormalizer.normalize("retry chey 3"))
    }

    @Test
    fun normalizesTargetedTaskRunCommands() {
        assertEquals("agent run #12", TenglishCommandNormalizer.normalize("agent run chey 12"))
        assertEquals("agent run #7", TenglishCommandNormalizer.normalize("task run 7"))
        assertEquals("agent run #3", TenglishCommandNormalizer.normalize("approved task run chey #3"))
    }

    @Test
    fun normalizesTaskStatusQueries() {
        assertEquals("agent status #12", TenglishCommandNormalizer.normalize("agent status cheppu 12"))
        assertEquals("agent status #7", TenglishCommandNormalizer.normalize("task status 7"))
    }

    @Test
    fun normalizesTenglishDeviceActionAliases() {
        assertEquals("open settings", TenglishCommandNormalizer.normalize("settings open chey"))
        assertEquals("open wifi settings", TenglishCommandNormalizer.normalize("wifi settings open chey"))
        assertEquals("timer for 5 minutes", TenglishCommandNormalizer.normalize("timer pettu 5 nimishalu"))
        assertEquals("timer for 30 seconds", TenglishCommandNormalizer.normalize("countdown pettu 30 seconds"))
        assertEquals("set alarm for 7:30 pm", TenglishCommandNormalizer.normalize("alarm pettu 7:30 pm"))
        assertEquals("open whatsapp", TenglishCommandNormalizer.normalize("whatsapp open chey"))
        assertEquals("open youtube", TenglishCommandNormalizer.normalize("youtube start chey"))
        assertEquals("open calculator", TenglishCommandNormalizer.normalize("calculator open cheyyi"))
    }

    @Test
    fun recognizesTargetedAgentControlsAsBuiltInCommands() {
        listOf(
            "agent approve #12",
            "agent cancel #12",
            "retry chey 12",
            "agent status cheppu 12",
            "task run 12",
            "agent plan remind me in 10 minutes to call mom",
            "agent tasks chupinchu"
        ).forEach { assertEquals(true, TenglishCommandNormalizer.isAgentControlCommand(it)) }

        assertEquals(false, TenglishCommandNormalizer.isAgentControlCommand("nenu tired ga unna"))
    }

    @Test
    fun normalizesNotificationReadReplyAndModePhrases() {
        assertEquals("read notifications aloud", TenglishCommandNormalizer.normalize("ok chaduvu"))
        assertEquals("read notifications aloud", TenglishCommandNormalizer.normalize("sare chaduvu"))
        assertEquals("notification reply status", TenglishCommandNormalizer.normalize("reply vachinda"))
        assertEquals("mode fast", TenglishCommandNormalizer.normalize("fast mode on"))
        assertEquals("mode silent", TenglishCommandNormalizer.normalize("silent mode on"))
    }

    @Test
    fun leavesUnrecognizedFreeFormTextUnchanged() {
        val phrase = "nenu ivala konchem tired ga unna"
        assertEquals(phrase, TenglishCommandNormalizer.normalize(phrase))
    }

    @Test
    fun workflowPlanningApprovalAndExecutionAreRecognizedAsBuiltInCommands() {
        assertTrue(TenglishCommandNormalizer.isAgentControlCommand(
            "agent plan sequence remind me in 10 minutes to call mom then set timer for 5 minutes"
        ))
        assertTrue(TenglishCommandNormalizer.isAgentControlCommand("agent approve sequence #1,#2"))
        assertTrue(TenglishCommandNormalizer.isAgentControlCommand("agent run sequence #1,#2"))
        assertFalse(TenglishCommandNormalizer.isAgentControlCommand("agent run sequence #1"))
    }
}
