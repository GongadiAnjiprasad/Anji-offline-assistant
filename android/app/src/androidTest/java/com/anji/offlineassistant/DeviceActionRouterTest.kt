package com.anji.offlineassistant

import android.content.Intent
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DeviceActionRouterTest {
    @Test
    fun namedContactMessageOpensPrivatePickerWithReviewedBody() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext

        val action = DeviceActionRouter.create(context, "message Rahul saying I am running late")

        assertNotNull(action)
        assertEquals(
            ContactMessagePickerActivity::class.java.name,
            action!!.intent.component?.className
        )
        assertEquals(
            "I am running late",
            action.intent.getStringExtra(ContactMessagePickerActivity.EXTRA_MESSAGE_BODY)
        )
        assertTrue(action.reply.contains("nothing is sent automatically"))
    }

    @Test
    fun numericSmsStillOpensSmsComposerForReview() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext

        val action = DeviceActionRouter.create(context, "sms +919876543210 I am on my way")

        assertNotNull(action)
        assertEquals(Intent.ACTION_SENDTO, action!!.intent.action)
        assertEquals("smsto", action.intent.data?.scheme)
        assertEquals("I am on my way", action.intent.getStringExtra("sms_body"))
    }
}
