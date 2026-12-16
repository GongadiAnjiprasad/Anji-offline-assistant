package com.anji.offlineassistant

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import java.io.File

/**
 * User-started, on-device wake-word foreground service.
 * Its persistent notification makes microphone use visible and provides a Stop action.
 * After detection it stops listening and posts a tap-to-talk notification. Audio stays local.
 */
class WakeWordForegroundService : Service() {
    companion object {
        const val ACTION_START = "com.anji.offlineassistant.action.START_WAKE_WORD"
        const val ACTION_STOP = "com.anji.offlineassistant.action.STOP_WAKE_WORD"
        const val ACTION_WAKE_DETECTED = "com.anji.offlineassistant.action.WAKE_DETECTED"
        private const val CHANNEL_ID = "wake_word_listener"
        private const val ALERT_CHANNEL_ID = "wake_word_alerts"
        private const val LISTENING_NOTIFICATION_ID = 4101
        private const val DETECTED_NOTIFICATION_ID = 4102
    }

    private var detector: SherpaWakeWordDetector? = null
    private var started = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> { stopSelf(); return START_NOT_STICKY }
            ACTION_START -> startListening()
            else -> stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun startListening() {
        if (started) return
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            stopSelf()
            return
        }
        createChannels()
        try {
            val notification = listeningNotification()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(LISTENING_NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
            } else {
                startForeground(LISTENING_NOTIFICATION_ID, notification)
            }
        } catch (_: Exception) {
            stopSelf()
            return
        }

        val activeDetector = SherpaWakeWordDetector(File(filesDir, "wake-word/english-kws"))
        if (!activeDetector.isModelInstalled) {
            activeDetector.close()
            stopSelf()
            return
        }
        detector = activeDetector
        started = true
        getSharedPreferences("wake_word", MODE_PRIVATE).edit().putBoolean("active", true).apply()
        activeDetector.start(
            onWakeWord = {
                getSharedPreferences("wake_word", MODE_PRIVATE).edit().putBoolean("active", false).apply()
                postDetectedNotification()
                stopSelf()
            },
            onError = {
                getSharedPreferences("wake_word", MODE_PRIVATE).edit().putBoolean("active", false).apply()
                stopSelf()
            }
        )
    }

    private fun createChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(
            CHANNEL_ID, "Wake-word microphone", NotificationManager.IMPORTANCE_LOW
        ).apply { description = "Visible status while on-device wake-word detection is active." })
        manager.createNotificationChannel(NotificationChannel(
            ALERT_CHANNEL_ID, "Wake-word detected", NotificationManager.IMPORTANCE_DEFAULT
        ).apply { description = "Tap after local wake-word detection to speak a command." })
    }

    private fun listeningNotification(): Notification {
        val stopIntent = PendingIntent.getService(
            this, 4103, Intent(this, WakeWordForegroundService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("Anji Assistant is listening")
            .setContentText("On-device wake-word detection is active. Tap Stop to turn off the microphone listener.")
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .addAction(android.R.drawable.ic_media_pause, "Stop listening", stopIntent)
            .build()
    }

    private fun postDetectedNotification() {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            action = ACTION_WAKE_DETECTED
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val contentIntent = PendingIntent.getActivity(
            this, 4104, openIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(this, ALERT_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("Anji Assistant heard “Hello”")
            .setContentText("Tap to open the assistant and speak your command.")
            .setAutoCancel(true)
            .setContentIntent(contentIntent)
            .build()
        getSystemService(NotificationManager::class.java).notify(DETECTED_NOTIFICATION_ID, notification)
    }

    override fun onDestroy() {
        getSharedPreferences("wake_word", MODE_PRIVATE).edit().putBoolean("active", false).apply()
        detector?.close()
        detector = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) stopForeground(STOP_FOREGROUND_REMOVE)
        else @Suppress("DEPRECATION") stopForeground(true)
        super.onDestroy()
    }
}