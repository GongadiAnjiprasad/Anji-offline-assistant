package com.anji.offlineassistant

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat

/** Shared permission checks for reminders created from either the UI or the hands-free service. */
internal object ReminderAccess {
    private const val PREFS = "local_assistant"
    private const val PENDING_EXACT_ALARM = "pending_reminder_exact_alarm_settings"
    private const val PENDING_NOTIFICATIONS = "pending_reminder_notification_settings"

    fun notificationsAllowed(
        runtimePermissionGranted: Boolean,
        appNotificationsEnabled: Boolean,
        reminderChannelEnabled: Boolean
    ): Boolean = runtimePermissionGranted && appNotificationsEnabled && reminderChannelEnabled

    fun canPostNotifications(context: Context): Boolean {
        val runtimeGranted = Build.VERSION.SDK_INT < 33 ||
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        val appEnabled = NotificationManagerCompat.from(context).areNotificationsEnabled()
        val channelEnabled = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.getNotificationChannel(ReminderReceiver.CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE
        } else true
        return notificationsAllowed(runtimeGranted, appEnabled, channelEnabled)
    }

    fun hasExactAlarmAccess(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val manager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        return manager.canScheduleExactAlarms()
    }

    /** Schedules the reminder and remembers when Android only permits approximate delivery. */
    fun schedule(context: Context, reminder: ReminderStore.Reminder): Boolean {
        val exact = ReminderScheduler.schedule(context, reminder) == ReminderScheduler.Precision.EXACT
        if (!exact && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putBoolean(PENDING_EXACT_ALARM, true).apply()
        }
        return exact
    }

    fun markNotificationSettingsPending(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(PENDING_NOTIFICATIONS, true).apply()
    }

    fun consumePendingNotificationSettings(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!prefs.getBoolean(PENDING_NOTIFICATIONS, false)) return false
        prefs.edit().remove(PENDING_NOTIFICATIONS).apply()
        return true
    }

    fun consumePendingExactAlarmSettings(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (!prefs.getBoolean(PENDING_EXACT_ALARM, false)) return false
        prefs.edit().remove(PENDING_EXACT_ALARM).apply()
        return true
    }

    fun exactAlarmSettingsIntent(context: Context): Intent =
        Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}"))
}
