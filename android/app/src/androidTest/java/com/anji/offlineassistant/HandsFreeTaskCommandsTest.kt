package com.anji.offlineassistant

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class HandsFreeTaskCommandsTest {
    @Test
    fun handsFreeAgentPlanningUsesSameApprovalGateAsTypedChat() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        context.deleteDatabase("automation_agent.db")
        try {
            val reply = HandsFreeTaskCommands.handle(
                context, "agent plan remind me in 10 minutes to call mom", "en-IN"
            )
            assertTrue(reply!!.contains("approval"))
            AgentTaskStore(context).use { tasks ->
                val queued = tasks.list(1).single()
                assertEquals(AgentTaskStore.State.WAITING_APPROVAL, queued.state)
                assertEquals(AgentTaskStore.ACTION_CREATE_REMINDER, queued.action)
            }
            val approval = HandsFreeTaskCommands.handle(context, "agent approve #1", "en-IN")
            assertTrue(approval!!.contains("approved"))
            AgentTaskStore(context).use { tasks ->
                assertEquals(AgentTaskStore.State.QUEUED, tasks.get(1L)!!.state)
            }
        } finally {
            context.deleteDatabase("automation_agent.db")
        }
    }

    @Test
    fun handsFreeTenglishTimerPlanIsNormalizedAndApprovalGated() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        context.deleteDatabase("automation_agent.db")
        try {
            val reply = HandsFreeTaskCommands.handle(context, "agent plan timer pettu 5 nimishalu", "en-IN")
            assertTrue(reply!!.contains("approval"))
            AgentTaskStore(context).use { tasks ->
                val task = tasks.list(1).single()
                assertEquals(AgentTaskStore.ACTION_SET_TIMER, task.action)
                assertEquals(AgentTaskStore.State.WAITING_APPROVAL, task.state)
            }
        } finally {
            context.deleteDatabase("automation_agent.db")
        }
    }

    @Test
    fun handsFreeReminderListWorksWithoutLaunchingAnActivity() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        context.deleteDatabase("reminders.db")
        try {
            val reply = HandsFreeTaskCommands.handle(context, "show reminders", "en-IN")
            assertEquals("You have no active reminders.", reply)
        } finally {
            context.deleteDatabase("reminders.db")
        }
    }
}
