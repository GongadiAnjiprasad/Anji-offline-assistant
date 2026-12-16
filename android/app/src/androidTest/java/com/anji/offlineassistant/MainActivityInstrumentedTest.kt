package com.anji.offlineassistant

import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MainActivityInstrumentedTest {
    @Test
    fun launchesAndStoresAndReadsLocalMemory() {
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        scenario.onActivity { activity ->
            activity.getSharedPreferences("local_assistant", 0).edit().clear().commit()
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
    fun languageButtonsUpdateSelectionStatus() {
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        scenario.onActivity { activity ->
            val status = activity.findViewById<TextView>(R.id.assistant_status)
            activity.findViewById<Button>(R.id.telugu_button).performClick()
            assertTrue(status.text.toString().contains("Telugu"))
            activity.findViewById<Button>(R.id.english_button).performClick()
            assertTrue(status.text.toString().contains("English"))
        }
        scenario.close()
    }
}
