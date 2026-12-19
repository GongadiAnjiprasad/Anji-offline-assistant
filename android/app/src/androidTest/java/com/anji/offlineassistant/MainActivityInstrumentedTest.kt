package com.anji.offlineassistant

import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import androidx.test.core.app.ApplicationProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import android.content.Context
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MainActivityInstrumentedTest {

    @Test
    fun launchesIntoVoiceFirstHomeWithoutManualChatOrSettingsControls() {
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        scenario.onActivity { activity ->
            // Voice-first product contract: only the orb/status surface is user-facing.
            assertTrue(activity.findViewById<EditText>(R.id.command_input) == null)
            assertTrue(activity.findViewById<Button>(R.id.run_command) == null)
            assertTrue(activity.findViewById<Button>(R.id.english_button) == null)
            assertTrue(activity.findViewById<Button>(R.id.telugu_button) == null)
            assertTrue(activity.findViewById<Button>(R.id.privacy_button) == null)

            fun visibleButtons(view: View): Int {
                var count = if (view is Button && view.visibility == View.VISIBLE) 1 else 0
                if (view is ViewGroup) {
                    for (index in 0 until view.childCount) {
                        count += visibleButtons(view.getChildAt(index))
                    }
                }
                return count
            }
            assertFalse("Voice-first home must not expose manual buttons",
                visibleButtons(activity.window.decorView) > 0)
        }
        scenario.close()
    }

    @Test
    fun sqliteMemoryPersistsAndRetrievesTopicAfterReopen() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val memory = ConversationMemory(context)
        memory.clear()
        memory.add("user", "We planned an offline Telugu assistant with private local memory.")
        memory.add("assistant", "The conversation stays on this device.")
        val matches = memory.search("offline Telugu assistant", 10)
        assertTrue(matches.any { it.text.contains("offline Telugu assistant") })
        memory.close()

        val reopened = ConversationMemory(context)
        assertTrue(reopened.count() >= 2)
        assertTrue(reopened.search("Telugu assistant", 10).isNotEmpty())
        reopened.clear()
        assertTrue(reopened.count() == 0)
        reopened.close()
    }
}
