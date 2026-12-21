package com.anji.offlineassistant

import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SyntheticWakeWordAudioTest {
    @Test
    fun bundledEnglishSyntheticVoiceTriggersMitraAndRejectsSilenceAndUnrelatedSpeech() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val wakeDirectory = BundledWakeWordModelInstaller.ensureInstalled(context)
        val voiceDirectory = BundledEnglishTtsModelInstaller.ensureInstalled(context)
        val tts = SherpaOfflineTts()

        try {
            tts.initialize(voiceDirectory, "en-IN")
            val mitra = tts.generateSamplesForTest("Mitra")
            assertTrue("Mitra synthetic speech was empty", mitra.first.isNotEmpty())
            assertTrue(
                "The production Sherpa KeywordSpotter did not detect synthetic 'Mitra' speech",
                SherpaWakeWordDetector(wakeDirectory).detectsWakeWord(mitra.first, mitra.second)
            )

            val heyMitra = tts.generateSamplesForTest("Hey Mitra")
            assertTrue(
                "The production Sherpa KeywordSpotter did not detect synthetic 'Hey Mitra' speech",
                SherpaWakeWordDetector(wakeDirectory).detectsWakeWord(heyMitra.first, heyMitra.second)
            )

            val unrelated = tts.generateSamplesForTest("Good morning everyone")
            assertFalse(
                "Unrelated synthetic speech incorrectly triggered Mitra",
                SherpaWakeWordDetector(wakeDirectory).detectsWakeWord(unrelated.first, unrelated.second)
            )
            assertFalse(
                "Silence incorrectly triggered Mitra",
                SherpaWakeWordDetector(wakeDirectory).detectsWakeWord(FloatArray(32_000), 16_000)
            )
            Log.i("MitraWakeWordQA", "PASS: synthetic 'Mitra' and 'Hey Mitra'; silence and unrelated speech rejected.")
        } finally {
            tts.close()
        }
    }
}
