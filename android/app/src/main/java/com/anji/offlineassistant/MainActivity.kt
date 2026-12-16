package com.anji.offlineassistant

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import java.util.Locale

class MainActivity : Activity(), TextToSpeech.OnInitListener {
    private lateinit var status: TextView
    private lateinit var output: TextView
    private lateinit var input: EditText
    private var recognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var selectedLanguage = "en-IN"
    private val prefs by lazy { getSharedPreferences("local_assistant", MODE_PRIVATE) }

    private fun respond(raw: String): String {
        val text = raw.trim()
        val normalized = text.lowercase(Locale.ROOT)
        if (normalized.isEmpty()) return "Please say or type a command."
        if (normalized == "help" || normalized.contains("sahayam") || normalized.contains("commands"))
            return "Try: remember <your note>, or show memories."
        val note = Regex("^(remember|gurthupettuko)\\s+(.+)$", RegexOption.IGNORE_CASE).find(text)
        if (note != null) {
            val old = prefs.getString("notes", "") ?: ""
            val updated = (old + "\n" + note.groupValues[2]).trim()
            prefs.edit().putString("notes", updated).apply()
            return "Saved on this phone."
        }
        if (normalized == "show memories" || normalized == "memories chupinchu") {
            val notes = prefs.getString("notes", "").orEmpty()
            return if (notes.isBlank()) "No saved notes yet." else notes
        }
        return "I don't have that local command yet. Say help."
    }

    private fun speakOffline(text: String) {
        val engine = tts ?: return
        val wantedLanguage = if (selectedLanguage.startsWith("te")) "te" else "en"
        val voice: Voice? = engine.voices?.firstOrNull {
            it.locale.language == wantedLanguage && !it.isNetworkConnectionRequired
        }
        if (voice == null) {
            status.text = "No matching offline TTS voice is installed. Text commands still work."
            return
        }
        engine.voice = voice
        engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "assistant_reply")
    }

    private fun handle(text: String) {
        val reply = respond(text)
        output.text = "You: $text\nAssistant: $reply"
        speakOffline(reply)
    }

    private fun startListening() {
        if (Build.VERSION.SDK_INT < 33) {
            status.text = "On-device speech API requires Android 13+. Typed commands remain available."
            return
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 41)
            return
        }
        if (!SpeechRecognizer.isOnDeviceRecognitionAvailable(this)) {
            status.text = "No on-device speech service reported. Cloud fallback is disabled."
            return
        }
        recognizer?.destroy()
        recognizer = SpeechRecognizer.createOnDeviceSpeechRecognizer(this).also { speech ->
            speech.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) { status.text = "Listening locally…" }
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() { status.text = "Processing on device…" }
                override fun onError(error: Int) {
                    status.text = "Offline speech error $error. Check whether $selectedLanguage model is installed."
                }
                override fun onResults(results: Bundle?) {
                    val phrase = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                    if (phrase.isNullOrBlank()) status.text = "No speech recognized."
                    else { status.text = "Recognized locally."; handle(phrase) }
                }
                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, selectedLanguage)
            putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false)
        }
        recognizer?.startListening(intent)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 41 && grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) startListening()
        else if (requestCode == 41) status.text = "Microphone permission denied."
    }

    override fun onInit(result: Int) {
        status.text = if (result == TextToSpeech.SUCCESS) {
            "Typed commands ready. Offline voice depends on installed device voices."
        } else "Typed commands ready. TTS engine initialization failed."
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this, this)
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(28, 48, 28, 28)
            gravity = Gravity.CENTER_HORIZONTAL
        }
        val title = TextView(this).apply { text = "Anji Offline Assistant"; textSize = 24f }
        status = TextView(this).apply { id = R.id.assistant_status; text = "Starting local services…"; textSize = 14f }
        val languageRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val english = Button(this).apply {
            id = R.id.english_button
            text = "English"
            setOnClickListener { selectedLanguage = "en-IN"; status.text = "Language: English (India)" }
        }
        val telugu = Button(this).apply {
            id = R.id.telugu_button
            text = "తెలుగు"
            setOnClickListener { selectedLanguage = "te-IN"; status.text = "Language: Telugu (India)" }
        }
        languageRow.addView(english)
        languageRow.addView(telugu)
        input = EditText(this).apply { id = R.id.command_input; hint = "Type English or Telugu transliteration" }
        val run = Button(this).apply {
            id = R.id.run_command
            text = "Run local command"
            setOnClickListener { handle(input.text.toString()) }
        }
        val listen = Button(this).apply {
            id = R.id.listen_button
            text = "Listen (on-device)"
            setOnClickListener { startListening() }
        }
        output = TextView(this).apply { id = R.id.command_output; text = "Ready. Type help."; textSize = 18f; setPadding(0, 24, 0, 24) }
        layout.addView(title)
        layout.addView(status)
        layout.addView(languageRow)
        layout.addView(input)
        layout.addView(run)
        layout.addView(listen)
        layout.addView(output)
        setContentView(layout)
    }

    override fun onDestroy() {
        recognizer?.destroy()
        tts?.stop()
        tts?.shutdown()
        super.onDestroy()
    }
}
