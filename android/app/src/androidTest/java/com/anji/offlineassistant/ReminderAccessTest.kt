package com.anji.offlineassistant

import android.Manifest
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReminderAccessTest {
    @Test
    fun notificationDeliveryRequiresRuntimeAppAndChannelAccess() {
        assertTrue(ReminderAccess.notificationsAllowed(true, true, true))
        assertFalse(ReminderAccess.notificationsAllowed(false, true, true))
        assertFalse(ReminderAccess.notificationsAllowed(true, false, true))
        assertFalse(ReminderAccess.notificationsAllowed(true, true, false))
    }

    @Test
    fun appDeclaresUserGrantableExactAlarmAccess() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val packageInfo = context.packageManager.getPackageInfo(
            context.packageName,
            PackageManager.GET_PERMISSIONS
        )
        val requested = packageInfo.requestedPermissions.orEmpty().toSet()
        assertTrue(requested.contains(Manifest.permission.SCHEDULE_EXACT_ALARM))
    }

    @Test
    fun exactAlarmSettingsIntentIsScopedToMitraPackage() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val intent = ReminderAccess.exactAlarmSettingsIntent(context)
        assertEquals(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, intent.action)
        assertEquals("package:${context.packageName}", intent.data.toString())
    }
}
