package com.anji.offlineassistant

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AutomationWorkflowRunnerTest {
    private fun task(id: Long, state: AgentTaskStore.State) = AgentTaskStore.Task(
        id, "task-$id", AgentTaskStore.ACTION_CREATE_REMINDER, "{}", state, 0,
        null, null, 1L, 1L
    )

    @Test fun validatesWholeWorkflowBeforeExecutingAnyStep() {
        var calls = 0
        val result = AutomationWorkflowRunner.run(
            listOf(1L, 2L),
            loadTask = { id -> task(id, if (id == 1L) AgentTaskStore.State.QUEUED else AgentTaskStore.State.WAITING_APPROVAL) },
            execute = { calls++; task(it, AgentTaskStore.State.SUCCEEDED) }
        )
        assertTrue(result.error!!.contains("approve or recover every remaining step"))
        assertEquals(0, calls)
    }

    @Test fun executesInOrderAndStopsAtFirstFailure() {
        val order = mutableListOf<Long>()
        val result = AutomationWorkflowRunner.run(
            listOf(3L, 1L, 2L),
            loadTask = { task(it, AgentTaskStore.State.QUEUED) },
            execute = { id ->
                order += id
                task(id, if (id == 1L) AgentTaskStore.State.FAILED else AgentTaskStore.State.SUCCEEDED)
            }
        )
        assertEquals(listOf(3L, 1L), order)
        assertEquals(listOf(3L), result.completedIds)
        assertTrue(result.error!!.contains("stopped at task #1"))
    }

    @Test fun resumesAfterAlreadyCompletedPrefixWithoutRepeatingSideEffects() {
        val order = mutableListOf<Long>()
        val result = AutomationWorkflowRunner.run(
            listOf(4L, 7L, 9L),
            loadTask = { id -> task(id, if (id == 4L) AgentTaskStore.State.SUCCEEDED else AgentTaskStore.State.QUEUED) },
            execute = { id -> order += id; task(id, AgentTaskStore.State.SUCCEEDED) }
        )
        assertEquals(listOf(7L, 9L), order)
        assertEquals(listOf(4L, 7L, 9L), result.completedIds)
        assertEquals(null, result.error)
    }

    @Test fun rejectsCompletedStepAfterAnUnfinishedStep() {
        val result = AutomationWorkflowRunner.run(
            listOf(1L, 2L),
            loadTask = { id -> task(id, if (id == 1L) AgentTaskStore.State.QUEUED else AgentTaskStore.State.SUCCEEDED) },
            execute = { task(it, AgentTaskStore.State.SUCCEEDED) }
        )
        assertTrue(result.error!!.contains("out of order"))
    }

    @Test fun rejectsDuplicateAndOversizedSequences() {
        val load: (Long) -> AgentTaskStore.Task? = { task(it, AgentTaskStore.State.QUEUED) }
        assertTrue(AutomationWorkflowRunner.run(listOf(1L, 1L), load) { task(it, AgentTaskStore.State.SUCCEEDED) }.error != null)
        assertTrue(AutomationWorkflowRunner.run((1L..11L).toList(), load) { task(it, AgentTaskStore.State.SUCCEEDED) }.error != null)
    }

    @Test fun completesAllStepsInDeclaredOrder() {
        val order = mutableListOf<Long>()
        val result = AutomationWorkflowRunner.run(
            listOf(5L, 2L),
            loadTask = { task(it, AgentTaskStore.State.QUEUED) },
            execute = { id -> order += id; task(id, AgentTaskStore.State.SUCCEEDED) }
        )
        assertEquals(listOf(5L, 2L), order)
        assertEquals(listOf(5L, 2L), result.completedIds)
        assertEquals(null, result.error)
    }
}
