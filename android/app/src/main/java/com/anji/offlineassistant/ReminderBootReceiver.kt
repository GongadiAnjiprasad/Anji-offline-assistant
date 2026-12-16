package com.anji.offlineassistant

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Re-registers persisted reminders after a device reboot. */
class ReminderBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        ReminderStore(context).use { store ->
            store.active().forEach { reminder ->
                if (reminder.triggerAt > System.currentTimeMillis()) ReminderScheduler.schedule(context, reminder)
                else store.complete(reminder.id)
            }
        }
    }
}
