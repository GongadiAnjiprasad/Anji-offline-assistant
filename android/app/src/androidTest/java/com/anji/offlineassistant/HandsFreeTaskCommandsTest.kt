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

    @Test
    fun handsFreeCanPlanAndApproveAWholeWorkflowAtOnce() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        context.deleteDatabase("automation_agent.db")
        try {
            val planned = HandsFreeTaskCommands.handle(
                context,
                "agent plan sequence remind me in 10 minutes to call mom then set timer for 5 minutes",
                "en-IN"
            )
            assertTrue(planned!!.contains("Queued workflow steps"))
            AgentTaskStore(context).use { tasks ->
                val queued = tasks.list(10).sortedBy { it.id }
                assertEquals(2, queued.size)
                assertTrue(queued.all { it.state == AgentTaskStore.State.WAITING_APPROVAL })
                val ids = queued.map { it.id }
                val approval = HandsFreeTaskCommands.handle(
                    context,
                    "agent approve sequence " + ids.joinToString(",") { "#$it" },
                    "en-IN"
                )
                assertTrue(approval!!.contains("Approved all workflow steps"))
                assertTrue(ids.all { tasks.get(it)!!.state == AgentTaskStore.State.QUEUED })
            }
        } finally {
            context.deleteDatabase("automation_agent.db")
        }
    }

    @Test
    fun handsFreeRejectsAWorkflowContainingAnUnsupportedStep() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        context.deleteDatabase("automation_agent.db")
        try {
            val reply = HandsFreeTaskCommands.handle(
                context,
                "agent plan sequence remind me in 10 minutes to call mom then send a text message",
                "en-IN"
            )
            assertTrue(reply!!.contains("couldn't safely parse"))
            AgentTaskStore(context).use { tasks ->
                assertTrue(tasks.list(10).isEmpty())
            }
        } finally {
            context.deleteDatabase("automation_agent.db")
        }
    }
}
