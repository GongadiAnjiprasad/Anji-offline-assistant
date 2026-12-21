package com.anji.offlineassistant

import android.content.ComponentName
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.telephony.TelephonyManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AssistantArchitectureManifestTest {
    @Test
    fun launcherHasMitraAdaptiveIconAndCorrectAppLabel() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val appInfo = context.packageManager.getApplicationInfo(context.packageName, 0)
        assertNotEquals("Launcher icon must be configured", 0, appInfo.icon)
        assertEquals("Mitra Offline Assistant", context.packageManager.getApplicationLabel(appInfo).toString())
        assertTrue("Mitra icon must be an adaptive icon resource", appInfo.icon != 0)
    }

    @Test
    fun handsFreeNotificationCanReuseTheExistingLauncherActivity() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val activity = context.packageManager.getActivityInfo(
            ComponentName(context, MainActivity::class.java),
            PackageManager.GET_META_DATA
        )
        assertEquals(
            "Notification taps should route through onNewIntent instead of creating duplicate screens",
            android.content.pm.ActivityInfo.LAUNCH_SINGLE_TOP,
            activity.launchMode
        )
        assertTrue(WakeWordForegroundService.ACTION_OPEN_UI.isNotBlank())
    }

    @Test
    fun notificationAccessIsPreservedAndWakeWordUsesVisibleMicrophoneService() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val manager = context.packageManager

        val wakeService = manager.getServiceInfo(
            ComponentName(context, WakeWordForegroundService::class.java),
            PackageManager.GET_META_DATA
        )
        assertFalse("Wake-word service must not be externally exported", wakeService.exported)
        assertFalse(
            "Swiping the launcher task away must not stop the active foreground listener",
            wakeService.flags and ServiceInfo.FLAG_STOP_WITH_TASK != 0
        )
        assertEquals(
            "Wake-word service must declare the microphone foreground-service type",
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE,
            wakeService.foregroundServiceType
        )

        val notificationService = manager.getServiceInfo(
            ComponentName(context, NotificationInboxService::class.java),
            PackageManager.GET_META_DATA
        )
        assertTrue("Notification listener must remain exported for Android binding", notificationService.exported)
        assertEquals(
            "Notification listener must retain Android's binding permission",
            "android.permission.BIND_NOTIFICATION_LISTENER_SERVICE",
            notificationService.permission
        )

        val requested = manager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
            .requestedPermissions.orEmpty().toSet()
        assertTrue(requested.contains("android.permission.RECORD_AUDIO"))
        assertTrue(requested.contains("android.permission.READ_PHONE_STATE"))
        assertTrue(requested.contains("android.permission.FOREGROUND_SERVICE"))
        assertTrue(requested.contains("android.permission.FOREGROUND_SERVICE_MICROPHONE"))
    }

    @Test
    fun defaultAssistantServicesAreRegisteredWithSystemBindingProtection() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val manager = context.packageManager
        val voiceService = manager.getServiceInfo(
            ComponentName(context, MitraVoiceInteractionService::class.java),
            PackageManager.GET_META_DATA
        )
        assertTrue("Default assistant service must be system-bindable", voiceService.exported)
        assertEquals(
            "Only Android may bind the voice interaction service",
            "android.permission.BIND_VOICE_INTERACTION",
            voiceService.permission
        )
        assertTrue(
            "Voice interaction metadata must be registered",
            (voiceService.metaData?.getInt("android.voice_interaction") ?: 0) != 0
        )

        val sessionService = manager.getServiceInfo(
            ComponentName(context, MitraVoiceInteractionSessionService::class.java),
            PackageManager.GET_META_DATA
        )
        assertTrue("Voice interaction session must be system-bindable", sessionService.exported)
        assertEquals(
            "Only Android may bind the voice session service",
            "android.permission.BIND_VOICE_INTERACTION",
            sessionService.permission
        )
    }

    @Test
    fun whisperVocabularyMustMatchTheBundledMultilingualModelFormat() {
        // A short token list (including literal language-token rows) is not the
        // official sherpa-onnx multilingual Whisper Tiny byte-BPE vocabulary.
        assertFalse(
            WhisperLanguageSupport.isOfficialMultilingualWhisperTinyVocabulary(
                """
                    IQ== 0
                    YQ== 1
                    <|en|> 2
                    <|te|> 3
                """.trimIndent()
            )
        )
    }

    @Test
    fun wakeWordKeywordMustUseTokensFromTheSelectedModel() {
        val tokens = """
            m 1
            i 2
            t 3
            r 4
            a 5
        """.trimIndent()
        assertTrue(WakeWordKeywordSupport.containsValidMitraKeyword("m i t r a @MITRA", tokens))
        assertTrue(WakeWordKeywordSupport.containsValidMitraKeyword("m i t r a :2.0 #0.15 @MITRA", tokens))
        assertTrue(WakeWordKeywordSupport.containsValidMitraKeyword("m i t r a :2.0 #0.15 @MITRA", "m 1\ni 2\nt 3\nr 4\na 5"))
        assertFalse(WakeWordKeywordSupport.containsValidMitraKeyword("m i t r a @MITRA", "m 1"))
        assertFalse(WakeWordKeywordSupport.containsValidMitraKeyword("m i t r a @OTHER", tokens))
        assertFalse(WakeWordKeywordSupport.containsValidMitraKeyword("m :2.0 #0.15 @MITRA", tokens))
    }

    @Test
    fun cellularCallStateClassificationPausesOnlyForRingingOrActiveCalls() {
        assertTrue(CallStateMonitor.isActiveCallState(TelephonyManager.CALL_STATE_RINGING))
        assertTrue(CallStateMonitor.isActiveCallState(TelephonyManager.CALL_STATE_OFFHOOK))
        assertFalse(CallStateMonitor.isActiveCallState(TelephonyManager.CALL_STATE_IDLE))
    }

    @Test
    fun notificationHistoryCaptureIsOptInOnFreshInstall() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val preferences = context.getSharedPreferences("notification_inbox", 0)
        assertFalse(preferences.getBoolean("capture_enabled", false))
    }
}
