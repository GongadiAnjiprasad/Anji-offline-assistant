package com.anji.offlineassistant

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AgentTaskStoreTest {
    @Test
    fun taskRequiresApprovalAndCanBeClaimedOnlyAfterApproval() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dbName = "agent_test_${System.nanoTime()}.db"
        AgentTaskStore(context, dbName).use { store ->
            val plan = AgentTaskPlanner.plan("remind me in 10 minutes to call mom")
            assertNotNull(plan)
            val id = store.enqueue(plan!!.title, AgentTaskStore.ACTION_CREATE_REMINDER, AgentTaskPlanner.encode(plan))
            assertEquals(AgentTaskStore.State.WAITING_APPROVAL, store.get(id)!!.state)
            assertNull(store.claimNext())
            assertTrue(store.approve(id))
            val claimed = store.claimNext()
            assertNotNull(claimed)
            assertEquals(id, claimed!!.id)
            assertEquals(AgentTaskStore.State.RUNNING, claimed.state)
            assertEquals(1, claimed.attempts)
            store.finish(id, success = true)
            assertEquals(AgentTaskStore.State.SUCCEEDED, store.get(id)!!.state)
        }
        context.deleteDatabase(dbName)
    }

    @Test
    fun cancelOnlyAffectsWaitingOrQueuedTasks() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dbName = "agent_cancel_${System.nanoTime()}.db"
        AgentTaskStore(context, dbName).use { store ->
            val plan = AgentTaskPlanner.plan("reminder in 5 minutes to test")
            assertNotNull(plan)
            val id = store.enqueue(plan!!.title, AgentTaskStore.ACTION_CREATE_REMINDER, AgentTaskPlanner.encode(plan))
            assertTrue(store.cancel(id))
            assertEquals(AgentTaskStore.State.CANCELLED, store.get(id)!!.state)
            assertFalse(store.approve(id))
            assertFalse(store.cancel(id))
        }
        context.deleteDatabase(dbName)
    }

    @Test
    fun interruptedTasksBecomeFailedAndRequireExplicitBoundedRetry() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dbName = "agent_recovery_${System.nanoTime()}.db"
        AgentTaskStore(context, dbName).use { store ->
            val plan = AgentTaskPlanner.plan("reminder in 5 minutes to recover")
            assertNotNull(plan)
            val id = store.enqueue(plan!!.title, AgentTaskStore.ACTION_CREATE_REMINDER, AgentTaskPlanner.encode(plan))
            assertTrue(store.approve(id))
            assertNotNull(store.claimNext())
            assertEquals(1, store.recoverInterruptedTasks())
            assertEquals(AgentTaskStore.State.FAILED, store.get(id)!!.state)
            assertTrue(store.retry(id))
            assertEquals(AgentTaskStore.State.QUEUED, store.get(id)!!.state)
            assertNotNull(store.claimNext())
            store.finish(id, success = false, error = "test")
            assertTrue(store.retry(id))
            assertNotNull(store.claimNext())
            store.finish(id, success = false, error = "test")
            assertFalse(store.retry(id))
        }
        context.deleteDatabase(dbName)
    }

    @Test
    fun plannerRejectsUnsupportedOrOutOfRangeTasks() {
        assertNull(AgentTaskPlanner.plan("send a message to mom"))
        assertNull(AgentTaskPlanner.plan("reminder in 50000 minutes to test"))
        assertNull(AgentTaskPlanner.plan("reminder in 0 minutes to test"))
    }
}
