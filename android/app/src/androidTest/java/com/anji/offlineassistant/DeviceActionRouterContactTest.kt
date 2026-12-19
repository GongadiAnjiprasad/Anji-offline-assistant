package com.anji.offlineassistant

import android.content.Intent
import android.net.Uri
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceActionRouterContactTest {
    @Test
    fun contactCallRoutesThroughPickerBridgeInsteadOfStoppingAtContactsList() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val action = DeviceActionRouter.create(context, "call Anji")
        assertNotNull(action)
        assertEquals(ContactCallPickerActivity::class.java.name, action!!.intent.component?.className)
        assertEquals("Anji", action.intent.getStringExtra(ContactCallPickerActivity.EXTRA_CONTACT_NAME))
    }

    @Test
    fun directNumberCallOnlyOpensDialer() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val action = DeviceActionRouter.create(context, "call +91 98765 43210")
        assertNotNull(action)
        assertEquals(Intent.ACTION_DIAL, action!!.intent.action)
        assertEquals(Uri.fromParts("tel", "+919876543210", null), action.intent.data)
    }

    @Test
    fun contactFlowDoesNotRequestCallPermission() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val action = DeviceActionRouter.create(context, "dial Anji")
        assertNotNull(action)
        assertTrue(action!!.reply.contains("no call is placed automatically"))
    }
}
