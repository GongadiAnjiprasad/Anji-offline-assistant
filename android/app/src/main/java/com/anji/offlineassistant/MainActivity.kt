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
import android.widget.ScrollView
import java.util.Locale

class MainActivity : Activity(), TextToSpeech.OnInitListener {
    private lateinit var status: TextView
    private lateinit var output: TextView
    private lateinit var input: EditText
    private var recognizer: SpeechRecognizer? = null
    private var tts: TextToSpeech? = null
    private var selectedLanguage = "en-IN"
    private val prefs by lazy { getSharedPreferences("local_assistant", MODE_PRIVATE) }

    private fun isTelugu(): Boolean = selectedLanguage.startsWith("te")

    private fun respond(raw: String): String {
        val text = raw.trim()
        val normalized = text.lowercase(Locale.ROOT)
        if (normalized.isEmpty()) return if (isTelugu()) "దయచేసి ఏదైనా ఆదేశం టైప్ చేయండి లేదా చెప్పండి." else "Please say or type a command."

        val help = normalized in setOf("help", "sahayam", "సహాయం", "సహాయము") ||
            normalized.contains("commands") || normalized.contains("ఏం చేయగలవు")
        if (help) return if (isTelugu())
            "ఇలా ప్రయత్నించండి: గుర్తుపెట్టుకో <విషయం>, జ్ఞాపకాలు చూపించు."
        else "Try: remember <your note>, or show memories."

        val note = Regex("^(remember|gurthupettuko|గుర్తుపెట్టుకో|గుర్తుంచుకో)\\s+(.+)$", RegexOption.IGNORE_CASE).find(text)
        if (note != null) {
            val old = prefs.getString("notes", "").orEmpty()
            val updated = (old + "\n" + note.groupValues[2]).trim()
            prefs.edit().putString("notes", updated).apply()
            return if (isTelugu()) "ఈ ఫోన్‌లో భద్రపరిచాను." else "Saved on this phone."
        }

        if (normalized in setOf("show memories", "memories chupinchu", "జ్ఞాపకాలు చూపించు", "నా జ్ఞాపకాలు చూపించు")) {
            val notes = prefs.getString("notes", "").orEmpty()
            return if (notes.isBlank()) {
                if (isTelugu()) "ఇంకా జ్ఞాపకాలు ఏవీ భద్రపరచలేదు." else "No saved notes yet."
            } else notes
        }

        if (normalized in setOf("clear memories", "జ్ఞాపకాలు తొలగించు", "జ్ఞాపకాలు చెరిపేయి")) {
            prefs.edit().remove("notes").apply()
            return if (isTelugu()) "భద్రపరిచిన జ్ఞాపకాలను తొలగించాను." else "Saved memories cleared."
        }

        return if (isTelugu()) "ఆ ఆదేశం ఇంకా అందుబాటులో లేదు. సహాయం అని టైప్ చేయండి." else "I don't have that local command yet. Say help."
    }

    private fun speakOffline(text: String) {
        val engine = tts ?: return
        val wantedLanguage = if (isTelugu()) "te" else "en"
        engine.setLanguage(Locale.forLanguageTag(selectedLanguage))
        val voice: Voice? = engine.voices?.firstOrNull {
            it.locale.language == wantedLanguage && !it.isNetworkConnectionRequired
        }
        if (voice == null) {
            status.text = if (isTelugu())
                "ఆఫ్‌లైన్ తెలుగు వాయిస్ ఇన్‌స్టాల్ కాలేదు. టెక్స్ట్ కమాండ్లు పనిచేస్తాయి."
            else "No matching offline English voice is installed. Text commands still work."
            return
        }
        engine.voice = voice
        engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "assistant_reply")
    }

    private fun handle(text: String) {
        val reply = respond(text)
        output.text = if (isTelugu()) "మీరు: $text\nసహాయకుడు: $reply" else "You: $text\nAssistant: $reply"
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
        if (!::status.isInitialized) return
        status.text = if (result == TextToSpeech.SUCCESS) {
            if (isTelugu()) "భాష: తెలుగు. ఆఫ్‌లైన్ వాయిస్ ఇన్‌స్టాల్ అయి ఉంటేనే మాట వినిపిస్తుంది."
            else "Language: English. Offline voice is used only when installed."
        } else {
            if (isTelugu()) "భాష: తెలుగు. TTS ప్రారంభం కాలేదు; టెక్స్ట్ కమాండ్లు పనిచేస్తాయి."
            else "Language: English. TTS initialization failed; text commands still work."
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        selectedLanguage = prefs.getString("language", "en-IN") ?: "en-IN"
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
            setOnClickListener { selectedLanguage = "en-IN"; prefs.edit().putString("language", selectedLanguage).apply(); status.text = "Language: English (India)" }
        }
        val telugu = Button(this).apply {
            id = R.id.telugu_button
            text = "తెలుగు"
            setOnClickListener { selectedLanguage = "te-IN"; prefs.edit().putString("language", selectedLanguage).apply(); status.text = "భాష: తెలుగు (భారతదేశం)" }
        }
        languageRow.addView(english)
        languageRow.addView(telugu)
        input = EditText(this).apply { id = R.id.command_input; hint = "Type English or Telugu command" }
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
        status.text = if (isTelugu()) "భాష: తెలుగు (భారతదేశం)" else "Language: English (India)"
        val scroll = ScrollView(this).apply { isFillViewport = true; addView(layout) }
        setContentView(scroll)
    }

    override fun onDestroy() {
        recognizer?.destroy()
        tts?.stop()
        tts?.shutdown()
        super.onDestroy()
    }
}
