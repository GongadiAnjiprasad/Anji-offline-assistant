package com.anji.offlineassistant

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReminderStoreTest {
    @Test
    fun reminderPersistsAndCanBeCompletedOrDeleted() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dbName = "reminder_test_${System.nanoTime()}.db"
        val store = ReminderStore(context, dbName)
        try {
            val id = store.add("Call Pavan", System.currentTimeMillis() + 60_000L)
            assertTrue(store.active().size == 1)
            assertTrue(store.active().first().text == "Call Pavan")
            store.complete(id)
            assertTrue(store.active().isEmpty())
            val second = store.add("Buy milk", System.currentTimeMillis() + 120_000L)
            assertTrue(store.active().size == 1)
            store.delete(second)
            assertTrue(store.active().isEmpty())
        } finally {
            store.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun agentReminderCreationIsIdempotentAcrossRetries() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dbName = "reminder_agent_${System.nanoTime()}.db"
        ReminderStore(context, dbName).use { store ->
            val triggerAt = System.currentTimeMillis() + 120_000L
            val first = store.addForAgent("Retry safe", triggerAt, 42L)
            val second = store.addForAgent("Retry safe", triggerAt, 42L)
            assertTrue(first == second)
            assertTrue(store.active().count { it.id == first } == 1)
        }
        context.deleteDatabase(dbName)
    }

    @Test
    fun deferringReminderKeepsItActiveAndUpdatesNextDeliveryTime() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dbName = "reminder_defer_${System.nanoTime()}.db"
        ReminderStore(context, dbName).use { store ->
            val id = store.add("Permission pending", System.currentTimeMillis() + 60_000L)
            val nextAttempt = System.currentTimeMillis() + 900_000L
            val deferred = store.defer(id, nextAttempt)
            assertTrue(deferred != null)
            assertTrue(deferred!!.enabled)
            assertTrue(deferred.triggerAt >= nextAttempt - 1_000L)
            assertTrue(store.active().any { it.id == id })
        }
        context.deleteDatabase(dbName)
    }

    @Test
    fun blockedReminderCanBeDeletedAfterRetriesAreExhausted() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dbName = "reminder_blocked_delete_${System.nanoTime()}.db"
        ReminderStore(context, dbName).use { store ->
            val id = store.add("Blocked reminder", System.currentTimeMillis() + 60_000L)
            repeat(ReminderStore.MAX_DELIVERY_RETRIES + 1) {
                store.defer(id, System.currentTimeMillis() + 900_000L)
            }
            assertTrue(store.blocked().any { it.id == id })
            store.delete(id)
            assertTrue(store.blocked().none { it.id == id })
        }
        context.deleteDatabase(dbName)
    }

    @Test
    fun blockedOneTimeReminderIsRestoredWhenNotificationsReturn() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dbName = "reminder_restore_blocked_${System.nanoTime()}.db"
        ReminderStore(context, dbName).use { store ->
            val id = store.add("Retry after permission", System.currentTimeMillis() + 60_000L)
            repeat(ReminderStore.MAX_DELIVERY_RETRIES + 1) {
                store.defer(id, System.currentTimeMillis() + 900_000L)
            }
            assertTrue(store.blocked().any { it.id == id })

            val restored = store.restoreBlocked()

            assertTrue(restored.any { it.id == id })
            val reminder = store.active().single()
            assertTrue(reminder.enabled)
            assertTrue(reminder.deliveryAttempts == 0)
            assertTrue(reminder.deliveryState == ReminderStore.STATE_PENDING)
            assertTrue(reminder.triggerAt > System.currentTimeMillis())
            assertTrue(store.blocked().none { it.id == id })
        }
        context.deleteDatabase(dbName)
    }

    @Test
    fun blockedRecurringReminderResumesFromOriginalCadence() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dbName = "reminder_restore_recurring_${System.nanoTime()}.db"
        ReminderStore(context, dbName).use { store ->
            val interval = 60L * 60L * 1000L
            val firstAt = System.currentTimeMillis() + 60_000L
            val id = store.add("Hourly reminder", firstAt, interval)
            repeat(ReminderStore.MAX_DELIVERY_RETRIES + 1) {
                store.defer(id, System.currentTimeMillis() + 900_000L)
            }
            val restoreTime = firstAt + 2L * interval + 1_000L

            val restored = store.restoreBlocked(restoreTime)

            assertTrue(restored.any { it.id == id })
            val reminder = store.active().single()
            assertTrue(reminder.triggerAt == firstAt + 3L * interval)
            assertTrue(reminder.scheduledAt == reminder.triggerAt)
            assertTrue(reminder.deliveryAttempts == 0)
        }
        context.deleteDatabase(dbName)
    }

    @Test
    fun completedReminderCannotBeRevivedByAStaleAlarmDeferral() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dbName = "reminder_stale_${System.nanoTime()}.db"
        ReminderStore(context, dbName).use { store ->
            val id = store.add("Already completed", System.currentTimeMillis() + 60_000L)
            store.complete(id)

            val staleDeferral = store.defer(id, System.currentTimeMillis() + 900_000L)

            assertNull(staleDeferral)
            assertTrue(store.active().none { it.id == id })
        }
        context.deleteDatabase(dbName)
    }

    @Test
    fun reminderRestoreRunsAfterRebootAndAppUpdateOnly() {
        assertTrue(ReminderBootReceiver.isRestoreAction(android.content.Intent.ACTION_BOOT_COMPLETED))
        assertTrue(ReminderBootReceiver.isRestoreAction(android.content.Intent.ACTION_MY_PACKAGE_REPLACED))
        assertTrue(ReminderBootReceiver.isRestoreAction(android.content.Intent.ACTION_TIME_CHANGED))
        assertTrue(ReminderBootReceiver.isRestoreAction(android.content.Intent.ACTION_TIMEZONE_CHANGED))
        assertTrue(ReminderBootReceiver.isClockChangeAction(android.content.Intent.ACTION_TIME_CHANGED))
        assertTrue(ReminderBootReceiver.isClockChangeAction(android.content.Intent.ACTION_TIMEZONE_CHANGED))
        assertFalse(ReminderBootReceiver.isClockChangeAction(android.content.Intent.ACTION_BOOT_COMPLETED))
        assertFalse(ReminderBootReceiver.isRestoreAction(android.content.Intent.ACTION_PACKAGE_REPLACED))
        assertFalse(ReminderBootReceiver.isRestoreAction("com.example.UNRELATED"))
        assertFalse(ReminderBootReceiver.isRestoreAction(null))
    }

    @Test
    fun recurringReminderAdvancesAndPersistsAfterDelivery() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dbName = "reminder_repeat_${System.nanoTime()}.db"
        val interval = 24L * 60L * 60L * 1000L
        ReminderStore(context, dbName).use { store ->
            val firstAt = System.currentTimeMillis() + 60_000L
            val id = store.add("Stretch", firstAt, interval)
            val next = store.complete(id, firstAt + 1_000L)
            assertNotNull(next)
            assertTrue(next!!.repeatIntervalMs == interval)
            assertTrue(next.triggerAt == firstAt + interval)
            assertTrue(next.enabled)
        }
        ReminderStore(context, dbName).use { store ->
            assertTrue(store.active().single().repeatIntervalMs == interval)
        }
        context.deleteDatabase(dbName)
    }

    @Test
    fun retryDeferralDoesNotShiftRecurringReminderCadence() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dbName = "reminder_repeat_retry_" + System.nanoTime() + ".db"
        ReminderStore(context, dbName).use { store ->
            val interval = 60L * 60L * 1000L
            val firstAt = System.currentTimeMillis() + 60_000L
            val id = store.add("Hourly check", firstAt, interval)
            val retryAt = firstAt + 15L * 60L * 1000L
            val deferred = store.defer(id, retryAt)
            assertNotNull(deferred)
            assertTrue(deferred!!.triggerAt == retryAt)
            assertTrue(deferred.scheduledAt == firstAt)
            val next = store.complete(id, retryAt + 1_000L)
            assertNotNull(next)
            assertTrue(next!!.triggerAt == firstAt + interval)
            assertTrue(next.scheduledAt == firstAt + interval)
        }
        context.deleteDatabase(dbName)
    }

    @Test
    fun exactAlarmPermissionGrantIsAReminderRestoreAction() {
        assertTrue(ReminderBootReceiver.isRestoreAction(android.app.AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED))
    }

    @Test
    fun recurringReminderSkipsMissedOccurrencesAfterDowntime() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dbName = "reminder_repeat_missed_${System.nanoTime()}.db"
        ReminderStore(context, dbName).use { store ->
            val interval = 60L * 60L * 1000L
            val id = store.add("Hourly check", System.currentTimeMillis() + 60_000L, interval)
            val due = store.active().single().triggerAt
            val next = store.complete(id, due + 10L * interval)
            assertNotNull(next)
            assertTrue(next!!.triggerAt > System.currentTimeMillis())
            assertTrue((next.triggerAt - due) % interval == 0L)
        }
        context.deleteDatabase(dbName)
    }

    @Test
    fun recurringCommandParserAcceptsDailyWeeklyAndRejectsOutOfRange() {
        val daily = RecurringReminderCommand.parse("remind me every day to stretch")
        assertNotNull(daily)
        assertTrue(daily!!.intervalMs == 24L * 60L * 60L * 1000L)
        val weekly = RecurringReminderCommand.parse("every 2 weeks to call home")
        assertNotNull(weekly)
        assertTrue(weekly!!.intervalMs == 14L * 24L * 60L * 60L * 1000L)
        assertNull(RecurringReminderCommand.parse("every 31 days to do this"))
        assertNull(RecurringReminderCommand.parse("every day"))
    }


    @Test
    fun wallClockDailyReminderParserAndSchedulingHandleDayRollover() {
        val zone = java.time.ZoneId.of("Asia/Kolkata")
        val before = java.time.ZonedDateTime.of(2026, 12, 18, 8, 0, 0, 0, zone).toInstant().toEpochMilli()
        val due = java.time.ZonedDateTime.of(2026, 12, 18, 9, 0, 0, 0, zone).toInstant().toEpochMilli()
        assertTrue(WallClockRecurringReminder.nextOccurrence(540, before, zone) == due)
        val after = java.time.ZonedDateTime.of(2026, 12, 18, 10, 0, 0, 0, zone).toInstant().toEpochMilli()
        val tomorrow = java.time.ZonedDateTime.of(2026, 12, 19, 9, 0, 0, 0, zone).toInstant().toEpochMilli()
        assertTrue(WallClockRecurringReminder.nextOccurrence(540, after, zone) == tomorrow)
        val parsed = WallClockRecurringReminder.parse("remind me every day at 9 am to stretch")
        assertNotNull(parsed)
        assertTrue(parsed!!.minuteOfDay == 540)
        assertNull(WallClockRecurringReminder.parse("every day at 25:90 to stretch"))
    }

    @Test
    fun wallClockReminderPersistsAndAdvancesAfterDelivery() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dbName = "reminder_wall_clock_${System.nanoTime()}.db"
        ReminderStore(context, dbName).use { store ->
            val minute = 9 * 60
            val due = WallClockRecurringReminder.nextOccurrence(minute, System.currentTimeMillis() - 1L)
            val id = store.add("Stretch", due, wallClockMinute = minute)
            assertTrue(store.active().single().wallClockMinute == minute)
            val next = store.complete(id, due + 1_000L)
            assertNotNull(next)
            assertTrue(next!!.wallClockMinute == minute)
            assertTrue(next.triggerAt > due)
        }
        context.deleteDatabase(dbName)
    }

    @Test
    fun pastDueReminderIsRejected() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dbName = "reminder_invalid_${System.nanoTime()}.db"
        val store = ReminderStore(context, dbName)
        try {
            var rejected = false
            try { store.add("Past", System.currentTimeMillis() - 1_000L) }
            catch (_: IllegalArgumentException) { rejected = true }
            assertTrue(rejected)
        } finally {
            store.close()
            context.deleteDatabase(dbName)
        }
    }
}
