package com.anji.offlineassistant

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Re-registers persisted reminders after a device reboot. */
class ReminderBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (!isRestoreAction(intent.action)) return
        ReminderStore(context).use { store ->
            store.active().forEach { reminder ->
                val recalculateWallClock = isClockChangeAction(intent.action) && reminder.wallClockMinute != null
                val scheduled = if (reminder.triggerAt > System.currentTimeMillis() && !recalculateWallClock) reminder
                else store.postpone(reminder.id, System.currentTimeMillis() + ReminderReceiver.RETRY_DELAY_MS)
                    ?: return@forEach
                ReminderScheduler.schedule(context, scheduled)
            }
        }
    }

    companion object {
        fun isClockChangeAction(action: String?): Boolean =
            action == Intent.ACTION_TIME_CHANGED || action == Intent.ACTION_TIMEZONE_CHANGED

        fun isRestoreAction(action: String?): Boolean =
            action == Intent.ACTION_BOOT_COMPLETED ||
                action == Intent.ACTION_MY_PACKAGE_REPLACED ||
                action == Intent.ACTION_TIME_CHANGED ||
                action == Intent.ACTION_TIMEZONE_CHANGED ||
                action == AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED
    }
}
