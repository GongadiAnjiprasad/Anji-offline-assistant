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
            val detector = SherpaWakeWordDetector(wakeDirectory)
            Log.i("MitraWakeWordQA", "Synthetic Mitra audio: samples=${mitra.first.size}, rate=${mitra.second}")
            val mitraDetected = detector.detectsWakeWord(mitra.first, mitra.second) { keyword ->
                Log.i("MitraWakeWordQA", "Raw KWS result for Mitra: <$keyword>")
            }
            Log.i("MitraWakeWordQA", "Synthetic Mitra detected=$mitraDetected")

            val mitraAlternates = listOf("Meetra", "Meet ra").map { phrase ->
                val audio = tts.generateSamplesForTest(phrase)
                val detected = detector.detectsWakeWord(audio.first, audio.second) { keyword ->
                    Log.i("MitraWakeWordQA", "Raw KWS result for <$phrase>: <$keyword>")
                }
                Log.i("MitraWakeWordQA", "Alternate single <$phrase>: detected=$detected")
                detected
            }
            val heyMitra = tts.generateSamplesForTest("Hey Mitra")
            Log.i("MitraWakeWordQA", "Synthetic Hey Mitra audio: samples=${heyMitra.first.size}, rate=${heyMitra.second}")
            val heyMitraDetected = detector.detectsWakeWord(heyMitra.first, heyMitra.second) { keyword ->
                Log.i("MitraWakeWordQA", "Raw KWS result for Hey Mitra: <$keyword>")
            }
            Log.i("MitraWakeWordQA", "Synthetic Hey Mitra detected=$heyMitraDetected")
            val heyMitraAlternates = listOf("Hey Meetra", "Hey meet ra").map { phrase ->
                val audio = tts.generateSamplesForTest(phrase)
                val detected = detector.detectsWakeWord(audio.first, audio.second) { keyword ->
                    Log.i("MitraWakeWordQA", "Raw KWS result for <$phrase>: <$keyword>")
                }
                Log.i("MitraWakeWordQA", "Alternate phrase <$phrase>: detected=$detected")
                detected
            }
            val singleDetected = mitraDetected || mitraAlternates.any { it }
            val phraseDetected = heyMitraDetected || heyMitraAlternates.any { it }

            val asrDirectory = BundledAsrModelInstaller.ensureInstalled(context)
            val asr = SherpaOfflineAsr(context)
            try {
                assertTrue("The bundled multilingual Whisper model did not initialize.", asr.initialize("en-IN"))
                val englishTranscript = asr.transcribe(heyMitra.first, heyMitra.second)
                println("MITRA_SYNTHETIC_ASR_EN: $englishTranscript")
                // Whisper is a general-purpose ASR model, not the wake-word detector.
                // Keep its transcript as diagnostic output; the production KeywordSpotter
                // assertions below are the pass/fail gate for wake phrase recognition.
                assertTrue(
                    "Bundled Whisper returned no text for synthetic English speech.",
                    englishTranscript.isNotBlank()
                )

                val teluguVoice = SherpaOfflineTts()
                try {
                    teluguVoice.initialize(BundledTtsModelInstaller.ensureInstalled(context), "te-IN")
                    val teluguSpeech = teluguVoice.generateSamplesForTest("హాయ్ మిత్రా")
                    val teluguTranscript = asr.transcribe(teluguSpeech.first, teluguSpeech.second)
                    println("MITRA_SYNTHETIC_ASR_TE: $teluguTranscript")
                    assertTrue("Bundled Whisper returned no text for synthetic Telugu speech.", teluguTranscript.isNotBlank())
                } finally {
                    teluguVoice.close()
                }
            } finally {
                asr.close()
            }

            assertTrue("The production Sherpa KeywordSpotter did not detect any tested pronunciation of Mitra.", singleDetected)
            assertTrue("The production Sherpa KeywordSpotter did not detect any tested pronunciation of Hey Mitra.", phraseDetected)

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
