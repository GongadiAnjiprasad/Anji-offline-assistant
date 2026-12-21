package com.anji.offlineassistant

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.service.voice.VoiceInteractionService
import android.util.Log

/**
 * System-managed entry point for the selected Android digital assistant.
 *
 * Android keeps the active VoiceInteractionService available across process
 * recreation and device restarts. When the user has explicitly enabled Mitra's
 * hands-free session, this service restores the microphone foreground service
 * from the system-managed assistant lifecycle rather than from BOOT_COMPLETED.
 */
class MitraVoiceInteractionService : VoiceInteractionService() {
    override fun onReady() {
        super.onReady()
        if (!WakeWordSessionState.isActive(this)) return
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            Log.w(TAG, "Wake restore skipped: microphone permission is not granted.")
            return
        }

        try {
            val intent = Intent(this, WakeWordForegroundService::class.java)
                .setAction(WakeWordForegroundService.ACTION_START)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(intent)
            } else {
                startService(intent)
            }
            Log.i(TAG, "Requested wake-word restore through the active VoiceInteractionService.")
        } catch (failure: Throwable) {
            Log.e(TAG, "Could not restore Mitra hands-free listening.", failure)
        }
    }

    override fun onShutdown() {
        try {
            stopService(
                Intent(this, WakeWordForegroundService::class.java)
                    .setAction(WakeWordForegroundService.ACTION_STOP)
            )
        } catch (failure: Throwable) {
            Log.w(TAG, "Could not stop wake listening after assistant role was removed.", failure)
        }
        super.onShutdown()
    }

    companion object {
        private const val TAG = "MitraVoiceInteraction"
    }
}
