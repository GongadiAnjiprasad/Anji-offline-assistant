package com.anji.offlineassistant

import android.content.Intent
import android.provider.AlarmClock
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceActionRouterInstrumentedTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun settingsCommandsCreateExplicitSystemSettingsIntents() {
        assertEquals(Settings.ACTION_SETTINGS, DeviceActionRouter.create(context, "open settings")?.intent?.action)
        assertEquals(Settings.ACTION_WIFI_SETTINGS, DeviceActionRouter.create(context, "wifi settings")?.intent?.action)
        assertEquals(Settings.ACTION_BLUETOOTH_SETTINGS, DeviceActionRouter.create(context, "bluetooth settings")?.intent?.action)
        assertEquals(Settings.ACTION_DISPLAY_SETTINGS, DeviceActionRouter.create(context, "display settings")?.intent?.action)
    }

    @Test
    fun tenglishSettingsAliasesReachAndroidSettingsIntents() {
        assertEquals(Settings.ACTION_SETTINGS, DeviceActionRouter.create(context, "settings open chey")?.intent?.action)
        assertEquals(Settings.ACTION_WIFI_SETTINGS, DeviceActionRouter.create(context, "wifi settings open chey")?.intent?.action)
    }

    @Test
    fun dialCommandOnlyOpensDialerAndDoesNotPlaceCall() {
        val action = DeviceActionRouter.create(context, "call +91 98765 43210")
        assertNotNull(action)
        assertEquals(Intent.ACTION_DIAL, action!!.intent.action)
        assertEquals("tel", action.intent.data?.scheme)
        assertEquals("+919876543210", action.intent.data?.schemeSpecificPart)
        assertTrue(action.reply.contains("yourself"))
    }

    @Test
    fun smsCommandOpensComposerWithBodyWithoutSending() {
        val action = DeviceActionRouter.create(context, "sms 9876543210 Hello from Anji")
        assertNotNull(action)
        assertEquals(Intent.ACTION_SENDTO, action!!.intent.action)
        assertEquals("smsto:9876543210", action.intent.dataString)
        assertEquals("Hello from Anji", action.intent.getStringExtra("sms_body"))
        assertTrue(action.reply.contains("tap Send yourself"))
    }

    @Test
    fun alarmCommandConvertsTwelveHourTimeAndKeepsReviewUi() {
        val action = DeviceActionRouter.create(context, "set alarm for 7:05 pm")
        assertNotNull(action)
        assertEquals(AlarmClock.ACTION_SET_ALARM, action!!.intent.action)
        assertEquals(19, action.intent.getIntExtra(AlarmClock.EXTRA_HOUR, -1))
        assertEquals(5, action.intent.getIntExtra(AlarmClock.EXTRA_MINUTES, -1))
        assertEquals(false, action.intent.getBooleanExtra(AlarmClock.EXTRA_SKIP_UI, true))
    }

    @Test
    fun tenglishTimerAndAlarmCommandsReachClock() {
        val timer = DeviceActionRouter.create(context, "timer pettu 5 nimishalu")
        assertNotNull(timer)
        assertEquals(AlarmClock.ACTION_SET_TIMER, timer!!.intent.action)
        assertEquals(300, timer.intent.getIntExtra(AlarmClock.EXTRA_LENGTH, -1))

        val alarm = DeviceActionRouter.create(context, "alarm pettu 7:30 pm")
        assertNotNull(alarm)
        assertEquals(AlarmClock.ACTION_SET_ALARM, alarm!!.intent.action)
        assertEquals(19, alarm.intent.getIntExtra(AlarmClock.EXTRA_HOUR, -1))
        assertEquals(30, alarm.intent.getIntExtra(AlarmClock.EXTRA_MINUTES, -1))
    }

    @Test
    fun timerCommandConvertsDurationToSecondsAndKeepsReviewUi() {
        val action = DeviceActionRouter.create(context, "set timer for 5 minutes")
        assertNotNull(action)
        assertEquals(AlarmClock.ACTION_SET_TIMER, action!!.intent.action)
        assertEquals(300, action.intent.getIntExtra(AlarmClock.EXTRA_LENGTH, -1))
        assertEquals(false, action.intent.getBooleanExtra(AlarmClock.EXTRA_SKIP_UI, true))
        assertTrue(action.reply.contains("review the timer"))
    }

    @Test
    fun invalidTimerDurationsAreRejected() {
        assertNull(DeviceActionRouter.create(context, "timer for 0 seconds"))
        assertNull(DeviceActionRouter.create(context, "timer for 1441 minutes"))
    }

    @Test
    fun invalidAlarmTimesAreRejected() {
        assertNull(DeviceActionRouter.create(context, "alarm 13 pm"))
        assertNull(DeviceActionRouter.create(context, "alarm 8:75"))
        assertNull(DeviceActionRouter.create(context, "alarm 25"))
    }


    @Test
    fun appLaunchDoesNotGuessFromPartialAppName() {
        // Partial labels are ambiguous and must not launch an arbitrary matching app.
        val action = DeviceActionRouter.create(context, "open xyz-unlikely-app-fragment")
        assertNotNull(action)
        assertEquals(Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS, action!!.intent.action)
        assertTrue(action.reply.contains("won't guess"))
    }

    @Test
    fun unrelatedCommandsAreNotMisrouted() {
        assertNull(DeviceActionRouter.create(context, "tell me a funny joke"))
        assertNull(DeviceActionRouter.create(context, "delete all my files"))
        assertNull(DeviceActionRouter.create(context, "send money to 9876543210"))
    }

    @Test
    fun contactNameCallOpensPhoneContactPickerWithoutDirectCalling() {
        val action = DeviceActionRouter.create(context, "call to home")
        assertNotNull(action)
        assertEquals(ContactCallPickerActivity::class.java.name, action!!.intent.component?.className)
        assertEquals("home", action.intent.getStringExtra(ContactCallPickerActivity.EXTRA_CONTACT_NAME))
        assertTrue(action.reply.contains("no call is placed automatically"))
    }

    @Test
    fun contactPickerCommandSupportsTenglishName() {
        val action = DeviceActionRouter.create(context, "phone amma")
        assertNotNull(action)
        assertEquals(ContactCallPickerActivity::class.java.name, action!!.intent.component?.className)
        assertEquals("amma", action.intent.getStringExtra(ContactCallPickerActivity.EXTRA_CONTACT_NAME))
    }
}
