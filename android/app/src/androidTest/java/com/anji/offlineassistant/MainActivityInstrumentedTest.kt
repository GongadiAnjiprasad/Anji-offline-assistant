package com.anji.offlineassistant

import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MainActivityInstrumentedTest {

    @Test
    fun guidedSetupCanBeReopenedFromTheMainScreen() {
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        scenario.onActivity { activity ->
            val setup = activity.window.decorView.findViewWithTag<Button>("mitra_setup_button")
            assertTrue(setup != null)
            assertTrue(setup.contentDescription.toString().contains("guided setup"))
            setup.performClick()
        }
        scenario.close()
    }

    @Test
    fun launchesAndStoresAndReadsLocalMemory() {
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        scenario.onActivity { activity ->
            activity.getSharedPreferences("local_assistant", 0).edit().clear().commit()
            activity.findViewById<Button>(R.id.english_button).performClick()
            val input = activity.findViewById<EditText>(R.id.command_input)
            val output = activity.findViewById<TextView>(R.id.command_output)
            val run = activity.findViewById<Button>(R.id.run_command)

            input.setText("remember emulator test note")
            run.performClick()
            assertTrue(output.text.toString().contains("Saved on this phone."))

            input.setText("show memories")
            run.performClick()
            assertTrue(output.text.toString().contains("emulator test note"))
        }
        scenario.close()
    }

    @Test
    fun nativeTeluguCommandsCanSaveReadAndClearMemory() {
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        scenario.onActivity { activity ->
            activity.getSharedPreferences("local_assistant", 0).edit().clear().commit()
            activity.findViewById<Button>(R.id.telugu_button).performClick()
            val input = activity.findViewById<EditText>(R.id.command_input)
            val output = activity.findViewById<TextView>(R.id.command_output)
            val run = activity.findViewById<Button>(R.id.run_command)

            input.setText("గుర్తుపెట్టుకో రేపు పని ఉంది")
            run.performClick()
            assertTrue(output.text.toString().contains("ఈ ఫోన్‌లో భద్రపరిచాను."))

            input.setText("జ్ఞాపకాలు చూపించు")
            run.performClick()
            assertTrue(output.text.toString().contains("రేపు పని ఉంది"))

            input.setText("జ్ఞాపకాలు తొలగించు")
            run.performClick()
            assertTrue(output.text.toString().contains("Local memories and conversation history cleared.") ||
                output.text.toString().contains("ఈ పరికరంలోని జ్ఞాపకాలు"))
        }
        scenario.close()
    }

    @Test
    fun offlineUtilityCommandsReturnLocalDeviceInformation() {
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        scenario.onActivity { activity ->
            activity.getSharedPreferences("local_assistant", 0).edit().clear().commit()
            activity.findViewById<Button>(R.id.english_button).performClick()
            val input = activity.findViewById<EditText>(R.id.command_input)
            val output = activity.findViewById<TextView>(R.id.command_output)
            val run = activity.findViewById<Button>(R.id.run_command)

            input.setText("what time is it")
            run.performClick()
            assertTrue(output.text.toString().contains("The time is"))

            input.setText("today's date")
            run.performClick()
            assertTrue(output.text.toString().contains("Today's date is"))

            input.setText("battery status")
            run.performClick()
            assertTrue(output.text.toString().contains("Battery is at") ||
                output.text.toString().contains("Battery information is unavailable."))

            input.setText("help")
            run.performClick()
            assertTrue(output.text.toString().contains("search memory"))
        }
        scenario.close()
    }

    @Test
    fun unsupportedCommandsAreSafelyHandledAndConversationIsRetained() {
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        scenario.onActivity { activity ->
            activity.getSharedPreferences("local_assistant", 0).edit().clear().commit()
            activity.findViewById<Button>(R.id.english_button).performClick()
            val input = activity.findViewById<EditText>(R.id.command_input)
            val output = activity.findViewById<TextView>(R.id.command_output)
            val run = activity.findViewById<Button>(R.id.run_command)

            input.setText("delete all my phone files")
            run.performClick()
            assertTrue(output.text.toString().contains("I've kept this message in local conversation history."))

            input.setText("show memories")
            run.performClick()
            assertTrue(output.text.toString().contains("delete all my phone files"))
        }
        scenario.close()
    }

    @Test
    fun selectedLanguageSurvivesActivityRecreation() {
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        scenario.onActivity { activity ->
            activity.getSharedPreferences("local_assistant", 0).edit().clear().commit()
            activity.findViewById<Button>(R.id.telugu_button).performClick()
        }
        scenario.recreate()
        scenario.onActivity { activity ->
            val status = activity.findViewById<TextView>(R.id.assistant_status)
            assertTrue(status.text.toString().contains("తెలుగు"))
        }
        scenario.close()
    }

    @Test
    fun languageButtonsUpdateSelectionStatus() {
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        scenario.onActivity { activity ->
            val status = activity.findViewById<TextView>(R.id.assistant_status)
            activity.findViewById<Button>(R.id.telugu_button).performClick()
            assertTrue(status.text.toString().contains("తెలుగు"))
            activity.findViewById<Button>(R.id.english_button).performClick()
            assertTrue(status.text.toString().contains("English"))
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

    @Test
    fun privacyControlsAreAvailableWithoutMicrophonePermission() {
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        scenario.onActivity { activity ->
            val privacy = activity.findViewById<TextView>(R.id.privacy_button)
            assertTrue(privacy != null)
            privacy.performClick()
        }
        scenario.close()
    }

    @Test
    fun clearingConversationRemovesEveryStoredMessage() {
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        scenario.onActivity { activity ->
            activity.findViewById<Button>(R.id.english_button).performClick()
            val input = activity.findViewById<EditText>(R.id.command_input)
            val run = activity.findViewById<Button>(R.id.run_command)
            input.setText("remember temporary note")
            run.performClick()
            input.setText("clear memories")
            run.performClick()
            val context = ApplicationProvider.getApplicationContext<Context>()
            val memory = ConversationMemory(context)
            assertTrue(memory.count() == 0)
            assertTrue(activity.findViewById<TextView>(R.id.command_output).text.toString().contains("cleared"))
            memory.close()
        }
        scenario.close()
    }

}
