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
    fun claimingSpecificTaskDoesNotConsumeAnotherQueuedTask() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dbName = "agent_claim_specific_${System.nanoTime()}.db"
        AgentTaskStore(context, dbName).use { store ->
            val firstPlan = AgentTaskPlanner.plan("reminder in 5 minutes to first")!!
            val secondPlan = AgentTaskPlanner.plan("reminder in 6 minutes to second")!!
            val firstId = store.enqueue(firstPlan.title, AgentTaskStore.ACTION_CREATE_REMINDER, AgentTaskPlanner.encode(firstPlan))
            val secondId = store.enqueue(secondPlan.title, AgentTaskStore.ACTION_CREATE_REMINDER, AgentTaskPlanner.encode(secondPlan))
            assertTrue(store.approve(firstId))
            assertTrue(store.approve(secondId))

            val claimed = store.claim(secondId)
            assertNotNull(claimed)
            assertEquals(secondId, claimed!!.id)
            assertEquals(AgentTaskStore.State.QUEUED, store.get(firstId)!!.state)
            assertEquals(AgentTaskStore.State.RUNNING, store.get(secondId)!!.state)
            assertNull(store.claim(secondId))
        }
        context.deleteDatabase(dbName)
    }

    @Test
    fun plannerRejectsUnsupportedOrOutOfRangeTasks() {
        assertNull(AgentTaskPlanner.plan("send a message to mom"))
        assertNull(AgentTaskPlanner.plan("reminder in 50000 minutes to test"))
        assertNull(AgentTaskPlanner.plan("reminder in 0 minutes to test"))
    }

    @Test
    fun appLaunchPlansAreAllowListedAndRequireApproval() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dbName = "agent_open_app_${System.nanoTime()}.db"
        val plan = AgentTaskPlanner.plan("agent plan open app YouTube")
        assertNotNull(plan)
        assertEquals(AgentTaskStore.ACTION_OPEN_APP, plan!!.action)
        assertEquals("YouTube", org.json.JSONObject(AgentTaskPlanner.encode(plan)).getString("appName"))
        AgentTaskStore(context, dbName).use { store ->
            val id = store.enqueue(plan.title, plan.action, AgentTaskPlanner.encode(plan))
            assertEquals(AgentTaskStore.State.WAITING_APPROVAL, store.get(id)!!.state)
            assertNull(store.claim(id))
            assertTrue(store.approve(id))
            assertEquals(AgentTaskStore.State.RUNNING, store.claim(id)!!.state)
        }
        context.deleteDatabase(dbName)
    }

    @Test
    fun plannerRejectsMalformedAppLaunchRequests() {
        assertNull(AgentTaskPlanner.plan("open app"))
        assertNull(AgentTaskPlanner.plan("delete app YouTube"))
        assertNull(AgentTaskPlanner.plan("open app " + "x".repeat(80)))
    }
    @Test
    fun plannerSupportsTenglishReminderPhrasesAndFixedTimeMath() {
        val now = 1_800_000_000_000L
        val minutes = AgentTaskPlanner.plan("gurthu chey 10 nimishallo call amma", now)
        assertNotNull(minutes)
        assertEquals("call amma", minutes!!.reminderText)
        assertEquals(now + 10 * 60_000L, minutes.triggerAt)

        val hours = AgentTaskPlanner.plan("gurthuchey 2 gantalo meeting ki vellali", now)
        assertNotNull(hours)
        assertEquals("meeting ki vellali", hours!!.reminderText)
        assertEquals(now + 2 * 3_600_000L, hours.triggerAt)
    }
}
