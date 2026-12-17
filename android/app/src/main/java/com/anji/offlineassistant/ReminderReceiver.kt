package com.anji.offlineassistant

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat

/** Delivers reminders; never completes one until its notification was accepted. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getLongExtra("reminder_id", -1L)
        val text = intent.getStringExtra("reminder_text") ?: return
        if (id < 0) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) {
            manager.createNotificationChannel(NotificationChannel(CHANNEL, "Reminders", NotificationManager.IMPORTANCE_HIGH))
            if (manager.getNotificationChannel(CHANNEL)?.importance == NotificationManager.IMPORTANCE_NONE) {
                defer(context, id, text)
                return
            }
        }
        val notifications = NotificationManagerCompat.from(context)
        if (!notifications.areNotificationsEnabled()) {
            defer(context, id, text)
            return
        }
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("Hello reminder")
            .setContentText(text)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        try {
            notifications.notify(id.toInt(), notification)
            ReminderStore(context).use { it.complete(id) }
        } catch (_: SecurityException) {
            defer(context, id, text)
        }
    }

    private fun defer(context: Context, id: Long, text: String) {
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
