package com.anji.offlineassistant

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat

/** Delivers only the current, active reminder record; stale alarms are ignored. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getLongExtra("reminder_id", -1L)
        if (id < 0) return

        val reminder = ReminderStore(context).use { store ->
            store.active().firstOrNull { it.id == id }
        } ?: return
        if (reminder.triggerAt > System.currentTimeMillis()) {
            ReminderScheduler.schedule(context, reminder)
            return
        }

        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(NotificationChannel(CHANNEL, "Reminders", NotificationManager.IMPORTANCE_HIGH))
            if (manager.getNotificationChannel(CHANNEL)?.importance == NotificationManager.IMPORTANCE_NONE) {
                defer(context, id)
                return
            }
        }
        val notifications = NotificationManagerCompat.from(context)
        if (!notifications.areNotificationsEnabled()) {
            defer(context, id)
            return
        }
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("Mitra reminder")
            .setContentText(reminder.text)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        try {
            notifications.notify(id.toInt(), notification)
            ReminderStore(context).use { store -> store.complete(id)?.let { ReminderScheduler.schedule(context, it) } }
        } catch (_: SecurityException) {
            defer(context, id)
        }
    }

    private fun defer(context: Context, id: Long) {
        ReminderStore(context).use { store ->
            store.defer(id, System.currentTimeMillis() + RETRY_DELAY_MS)?.let {
                ReminderScheduler.schedule(context, it)
            }
        }
    }

    companion object {
        const val CHANNEL = "hello_reminders"
        const val RETRY_DELAY_MS = 15L * 60L * 1000L
    }
}
