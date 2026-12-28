package com.anji.offlineassistant

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Build
import android.os.IBinder
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.core.app.NotificationCompat
import java.io.File
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking

/**
 * User-started, always-on hands-free voice session.
 * Loop: local wake word -> local command capture/ASR -> local command/AI response -> spoken reply -> wake word.
 * Microphone use stays visible in the persistent foreground-service notification and can be stopped there.
 */
class WakeWordForegroundService : Service() {
    companion object {
        const val ACTION_START = "com.anji.offlineassistant.action.START_WAKE_WORD"
        const val ACTION_STOP = "com.anji.offlineassistant.action.STOP_WAKE_WORD"
        const val ACTION_WAKE_DETECTED = "com.anji.offlineassistant.action.WAKE_DETECTED"
        const val ACTION_OPEN_UI = "com.anji.offlineassistant.action.OPEN_UI"
        const val ACTION_NOTIFICATION_DISMISSED = "com.anji.offlineassistant.action.NOTIFICATION_DISMISSED"
        private const val CHANNEL_ID = "wake_word_listener"
        private const val LISTENING_NOTIFICATION_ID = 4101
    }

    @Volatile private var active = false
    @Volatile private var commandInProgress = false
    @Volatile private var callActive = false
    private var callStateMonitor: CallStateMonitor? = null
    private val stopped = AtomicBoolean(false)
    private var detector: SherpaWakeWordDetector? = null
    @Volatile private var commandRecorder: AudioRecord? = null
    private var asr: SherpaOfflineAsr? = null
    private var tts: SherpaOfflineTts? = null
    private var brain: LocalBrain? = null
    private var memory: ConversationMemory? = null
    private var androidTts: TextToSpeech? = null
    private var language = "en-IN"
    private val assistantProfile by lazy { AssistantProfileStore(getSharedPreferences("local_assistant", MODE_PRIVATE)) }
    @Volatile private var assistantMode = AssistantMode.NORMAL
    @Volatile private var previousConversationIntent: String? = null
    @Volatile private var pendingNotificationReply: String? = null
    @Volatile private var pendingNotificationTarget: NotificationReplyBridge.Target? = null
    private var worker: Thread? = null
    @Volatile private var wakeRestartAttempts = 0
    @Volatile private var lastMicDiagnosticLevel = ""
    @Volatile private var restartWorker: Thread? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                // Only an explicit user Stop clears the persisted hands-free intent.
                WakeWordSessionState.setActive(this, false)
                requestSessionStop()
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_NOTIFICATION_DISMISSED -> {
                // Some OEM notification shades allow dismissing an ongoing FGS card.
                // Re-post the visible microphone indicator without ending the session.
                if (active && !stopped.get()) {
                    updateNotification("Mitra is still listening in the background · say Mitra to wake")
                } else if (WakeWordSessionState.isActive(this)) {
                    startHandsFreeSession()
                } else {
                    stopSelf()
                    return START_NOT_STICKY
                }
            }
            ACTION_START -> startHandsFreeSession()
            null -> {
                // Android may recreate a sticky foreground service with a null intent
                // after reclaiming its process. Resume only if the user had left
                // hands-free enabled; an explicit Stop clears this persisted flag.
                if (WakeWordSessionState.isActive(this)) startHandsFreeSession()
                else {
                    stopSelf()
                    return START_NOT_STICKY
                }
            }
            else -> {
                stopSelf()
                return START_NOT_STICKY
            }
        }
        return if (active && !stopped.get()) START_STICKY else START_NOT_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        // stopWithTask=false keeps this foreground service alive when the launcher
        // task is swiped away. Re-post the ongoing notification as the visible
        // indicator; do not stop the microphone session with the Activity.
        if (active && !stopped.get()) {
            updateNotification("Mitra is still listening in the background · say Mitra to wake")
        }
    }

    private fun failStartup(reason: String) {
        // Never leave a stale "active" preference when foreground service setup fails.
        active = false
        WakeWordSessionState.setActive(this, false)
        updateNotification(reason)
        requestSessionStop()
        stopSelf()
    }

    private fun startHandsFreeSession() {
        // MainActivity may issue START again when it opens while this service is
        // already alive. Restore the persisted truth instead of returning with
        // the launcher's stale-state reset still set to false.
        if (stopped.get()) return
        if (active) {
            WakeWordSessionState.setActive(this, true)
            updateNotification(
                if (callActive) "Cellular call active · Mitra listening paused"
                else "Hands-free active · waiting for Mitra · local voice processing"
            )
            return
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED ||
            checkSelfPermission(Manifest.permission.READ_PHONE_STATE) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            failStartup("Required microphone or phone-state permission is missing.")
            return
        }
        createChannel()
        try {
            val notification = listeningNotification("Starting local voice services…")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(LISTENING_NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
            } else startForeground(LISTENING_NOTIFICATION_ID, notification)
        } catch (t: Exception) {
            failStartup("Could not start microphone foreground service: ${t.message ?: "Android rejected startup"}")
            return
        }

        val prefs = getSharedPreferences("local_assistant", MODE_PRIVATE)
        language = prefs.getString("language", "en-IN") ?: "en-IN"
        assistantMode = AssistantMode.fromStored(prefs.getString("assistant_mode", null))
        try {
            BundledAsrModelInstaller.ensureInstalled(this)
        } catch (failure: Throwable) {
            failStartup("Built-in Telugu + English voice model setup failed: ${failure.message ?: failure.javaClass.simpleName}")
            return
        }
        asr = SherpaOfflineAsr(this)
        if (asr?.isModelInstalled != true) {
            failStartup("The built-in Telugu + English voice model is incomplete. Reinstall Mitra.")
            return
        }
        tts = SherpaOfflineTts()
        try {
            val ttsDirectory = if (language.startsWith("te")) {
                BundledTtsModelInstaller.ensureInstalled(this)
            } else {
                BundledEnglishTtsModelInstaller.ensureInstalled(this)
            }
            tts?.initialize(ttsDirectory, language)
            check(tts?.isReady == true) { "The bundled offline voice did not become ready." }
        } catch (t: Throwable) {
            if (language.startsWith("te") && !BuildConfig.BUNDLED_TELUGU_TTS_ENABLED) {
                // Lite intentionally has no bundled Telugu VITS. Keep ASR and
                // deterministic commands running; speakReply can use an offline
                // Android voice or an imported Sherpa model when available.
                try { tts?.close() } catch (_: Throwable) { }
                tts = SherpaOfflineTts()
                updateNotification("Lite Telugu neural voice is not bundled; using an offline device voice when available.")
            } else {
                failStartup("Bundled offline ${if (language.startsWith("te")) "Telugu" else "English"} speech setup failed: ${t.message ?: t.javaClass.simpleName}")
                return
            }
        }
        brain = createAssistantBrain(this) { cacheDir }
        try {
            val brainDirectory = if (BuildConfig.BUNDLED_LOCAL_BRAIN_ENABLED) {
                BundledLocalBrainModelInstaller.ensureInstalled(this)
            } else {
                BundledLocalBrainModelInstaller.importedModelDirectory(this)
            }
            if (brainDirectory != null) {
                runBlocking { brain?.initialize(brainDirectory) }
                check(brain?.state == LocalBrain.State.READY) {
                    "The local AI model did not become ready: ${brain?.lastError ?: "unknown model error"}"
                }
            }
            // Lite builds may have no LLM. Deterministic commands and offline
            // speech remain available; open-ended commands use the existing fallback.
        } catch (t: Throwable) {
            if (BuildConfig.BUNDLED_LOCAL_BRAIN_ENABLED) {
                failStartup("Offline AI setup failed: ${t.message ?: t.javaClass.simpleName}")
                return
            }
            // An invalid optional import must not disable wake-word speech or
            // deterministic commands in lite. The command path already falls
            // back when the local brain is not READY.
        }
        memory = ConversationMemory(this)
        previousConversationIntent = null
        try {
            asr?.initialize(language)
        } catch (t: Throwable) {
            failStartup("Offline ASR could not load: ${t.message ?: "model error"}")
            return
        }
        callStateMonitor = CallStateMonitor(this) { inCall -> onCallStateChanged(inCall) }
        try {
            callStateMonitor?.start()
        } catch (t: Throwable) {
            failStartup("Call-state monitoring unavailable: " + (t.message ?: "permission error"))
            return
        }
        active = true
        WakeWordSessionState.setActive(this, true)
        if (callActive) {
            updateNotification("Cellular call active · Hey Mitra listening paused")
        } else {
            updateNotification("Hands-free active · waiting for wake word · local voice processing")
            try { startWakeDetector() }
            catch (t: Throwable) { scheduleWakeRestart(t.message ?: t.javaClass.simpleName) }
        }
    }

    private fun startWakeDetector() {
        if (!active || stopped.get() || commandInProgress || callActive) return
        val modelDirectory = File(filesDir, "wake-word/english-kws")
        val next = SherpaWakeWordDetector(modelDirectory)
        if (!next.isModelInstalled) {
            failStartup("Wake-word model is missing. Open Mitra and import it.")
            return
        }
        detector = next
        next.start(
            onWakeWord = {
                if (!active || stopped.get()) return@start
                wakeRestartAttempts = 0
                commandInProgress = true
                updateNotification("Wake word detected · listening for your command")
                worker = Thread({ processOneCommand() }, "AnjiHandsFreeCommand").also { it.start() }
            },
            onError = { message -> scheduleWakeRestart(message) },
            onAudioDiagnostics = { rms, peak, sampleCount ->
                val level = WakeWordAudioDiagnostics.levelLabel(rms)
                android.util.Log.i(
                    "MitraWakeWord",
                    "mic samples=$sampleCount rms=$rms peak=$peak level=$level"
                )
                if (level != lastMicDiagnosticLevel) {
                    lastMicDiagnosticLevel = level
                    updateNotification(
                        if (level == "signal") {
                            "Microphone active · audio detected · waiting for Mitra"
                        } else {
                            "Microphone active · very low audio input · check microphone access"
                        }
                    )
                }
            }
        )
    }

    /** Recover transient microphone/KWS failures with bounded backoff instead of a tight restart loop. */
    private fun scheduleWakeRestart(message: String) {
        if (!active || stopped.get() || callActive) return
        val attempt = ++wakeRestartAttempts
        val delayMs = WakeWordRecoveryPolicy.delayMs(attempt) ?: return
        updateNotification("Wake-word error: $message · retry $attempt in ${delayMs / 1000}s")
        restartWorker?.interrupt()
        restartWorker = Thread({
            try {
                Thread.sleep(delayMs)
                if (active && !stopped.get() && !callActive && !commandInProgress) {
                    try { restartWakeDetector() }
                    catch (t: Throwable) { scheduleWakeRestart(t.message ?: t.javaClass.simpleName) }
                }
            } catch (_: InterruptedException) { }
        }, "MitraWakeRecovery").also { it.start() }
    }

    private fun processOneCommand() {
        try {
            speakReply(AssistantIdentity.wakeResponse(language))
            val transcript = captureAndTranscribe()
            if (stopped.get() || !active) throw CancellationException("Voice session stopped.")
            if (transcript.isBlank()) {
                speakReply(if (language.startsWith("te")) "మీ మాటలు వినిపించలేదు. మళ్లీ చెప్పండి." else "I didn't catch that. Please say it again.")
            } else {
                memory?.add("user", transcript)
                updateNotification("Heard: ${transcript.take(70)} · preparing a local response")
                if (stopped.get() || !active) throw CancellationException("Voice session stopped.")
                val reply = handleVoiceCommand(transcript)
                if (stopped.get() || !active) throw CancellationException("Voice session stopped.")
                memory?.add("assistant", reply)
                speakReply(reply)
            }
        } catch (t: Throwable) {
            if (t is CancellationException || stopped.get()) {
                updateNotification("Voice command cancelled · returning to wake word")
            } else {
                val message = t.message ?: t.javaClass.simpleName
                updateNotification("Voice command error: $message · returning to wake word")
                try { speakReply(if (language.startsWith("te")) "క్షమించండి, ఆ command అర్థం కాలేదు." else "Sorry, I couldn't process that command.") } catch (_: Exception) { }
            }
        } finally {
            commandInProgress = false
            if (active && !stopped.get()) {
                if (callActive) {
                    updateNotification("Call active · Hey Mitra listening paused")
                } else {
                    updateNotification("Hands-free active · waiting for wake word")
                    try {
                        restartWakeDetector()
                    } catch (t: Throwable) {
                        // Command completion is also a listener restart boundary.
                        // Keep failures on the same bounded recovery path as KWS errors.
                        scheduleWakeRestart(t.message ?: t.javaClass.simpleName)
                    }
                }
            } else {
                stopSelf()
                // If Android is already destroying the service, release native
                // runtimes only after this worker has stopped using them.
                if (stopped.get()) releaseRuntimeResources()
            }
        }
    }

    private fun captureAndTranscribe(): String {
        if (!active || stopped.get() || callActive) return ""
        val rate = 16000
        val minBytes = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        require(minBytes > 0) { "Microphone buffer unavailable" }
        val recorder = AudioRecord(
            MediaRecorder.AudioSource.MIC, rate, AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT, maxOf(minBytes * 2, rate * 2)
        )
        try {
            check(recorder.state == AudioRecord.STATE_INITIALIZED) { "Microphone could not be initialized" }
            val samples = ArrayList<Float>(rate * 8)
            val buffer = ShortArray(2048)
            var voiced = false
            var silence = 0
            var total = 0
            commandRecorder = recorder
            if (callActive || !active || stopped.get()) return ""
            recorder.startRecording()
            if (callActive) {
                try { recorder.stop() } catch (_: Exception) { }
                return ""
            }
            while (active && !stopped.get() && !callActive && total < rate * 15) {
                val count = recorder.read(buffer, 0, buffer.size)
                AudioRecordReadPolicy.requireValidCount(count)
                if (count == 0) continue
                var energy = 0.0
                for (i in 0 until count) {
                    val sample = buffer[i] / 32768.0f
                    samples.add(sample)
                    energy += sample * sample
                }
                total += count
                val rms = kotlin.math.sqrt(energy / count).toFloat()
                if (rms > 0.012f) { voiced = true; silence = 0 }
                else if (voiced) silence += count
                if (voiced && silence >= rate * 1.1) break
            }
            if (!voiced || samples.isEmpty()) return ""
            updateNotification("Transcribing your command locally")
            return asr?.transcribe(samples.toFloatArray(), rate).orEmpty().trim()
        } finally {
            if (commandRecorder === recorder) commandRecorder = null
            try { recorder.stop() } catch (_: Exception) { }
            recorder.release()
        }
    }

    private fun handleVoiceCommand(raw: String): String {
        val text = raw.trim()
        val normalized = TenglishCommandNormalizer.normalize(text).lowercase(Locale.ROOT)
        assistantProfile.adoptNameFrom(text)?.let { return it.reply }
        AssistantLanguageCommand.parse(text)?.let { selection ->
            language = selection.localeTag
            getSharedPreferences("local_assistant", MODE_PRIVATE).edit()
                .putString("language", language)
                .putString("reply_style", selection.replyStyle)
                .apply()
            try {
                tts?.close()
                tts = SherpaOfflineTts()
                val ttsDirectory = if (language.startsWith("te")) {
                    BundledTtsModelInstaller.ensureInstalled(this)
                } else {
                    BundledEnglishTtsModelInstaller.ensureInstalled(this)
                }
                tts?.initialize(ttsDirectory, language)
            } catch (_: Throwable) {
                // Keep the selected language; speakReply will use a compatible offline platform voice if available.
                try { tts?.close() } catch (_: Throwable) { }
                tts = SherpaOfflineTts()
            }
            return selection.reply
        }
        if (normalized in setOf("stop listening", "stop hands free", "wake off", "వినడం ఆపు", "ఆపు")) {
            active = false
            WakeWordSessionState.setActive(this, false)
            previousConversationIntent = null
            return if (language.startsWith("te")) "Hands-free listening ఆపుతున్నాను." else "Stopping hands-free listening."
        }
        val replyRequest = Regex("^(?:reply notification with|reply to notification)\\s+(.+)$", RegexOption.IGNORE_CASE).find(text)
        if (replyRequest != null) {
            val message = replyRequest.groupValues[1].trim().take(500)
            val target = NotificationReplyBridge.target
                ?: return if (language.startsWith("te")) "ఇటీవల reply చేయగల notification లేదు." else "No active notification with an inline-reply action is available."
            if (message.isBlank()) return "The reply message is empty."
            pendingNotificationTarget = target
            pendingNotificationReply = message
            return "Reply preview: $message. Nothing has been sent. Say 'confirm send reply' to send it, or 'cancel reply' to discard it."
        }
        if (normalized in setOf("confirm send reply", "confirm reply", "reply confirm chey")) {
            val target = pendingNotificationTarget
                ?: return "There is no pending reply to send."
            val message = pendingNotificationReply
                ?: return "There is no pending reply to send."
            // The notification may have been dismissed or updated after preview.
            // Never send a cached RemoteInput action unless it is still the live target.
            if (!NotificationReplyBridge.isCurrent(target)) {
                pendingNotificationTarget = null
                pendingNotificationReply = null
                return "That notification is no longer available. I did not send the reply."
            }
            pendingNotificationTarget = null
            pendingNotificationReply = null
            return try {
                val fillIn = Intent()
                val results = android.os.Bundle().apply {
                    putCharSequence(target.remoteInputs.first().resultKey, message)
                }
                android.app.RemoteInput.addResultsToIntent(target.remoteInputs, fillIn, results)
                target.pendingIntent.send(this, 0, fillIn)
                "Reply sent to ${target.packageName}."
            } catch (_: Exception) {
                "Reply could not be sent. The notification may have expired."
            }
        }
        if (normalized in setOf("cancel reply", "discard reply", "reply cancel chey")) {
            val hadPending = pendingNotificationReply != null
            pendingNotificationReply = null
            pendingNotificationTarget = null
            return if (hadPending) "Discarded the pending reply. Nothing was sent." else "There is no pending reply to cancel."
        }
        if (normalized in setOf("time", "what time is it", "current time", "సమయం", "ఇప్పుడు సమయం ఎంత")) {
            previousConversationIntent = null
            val now = java.time.LocalDateTime.now()
            return if (language.startsWith("te")) "ఇప్పుడు సమయం ${now.format(java.time.format.DateTimeFormatter.ofPattern("h:mm a"))}." else "The time is ${now.format(java.time.format.DateTimeFormatter.ofPattern("h:mm a"))}."
        }
        if (normalized in setOf("battery", "battery status", "battery level", "బ్యాటరీ", "బ్యాటరీ స్థితి")) {
            previousConversationIntent = null
            val battery = getSystemService(android.content.Context.BATTERY_SERVICE) as android.os.BatteryManager
            val percent = battery.getIntProperty(android.os.BatteryManager.BATTERY_PROPERTY_CAPACITY)
            return if (language.startsWith("te")) "మీ ఫోన్ battery ${percent} శాతం ఉంది." else "Your phone battery is at ${percent} percent."
        }
        val modeName = Regex("^(?:set )?mode (normal|fast|focus|driving|learning|silent)$", RegexOption.IGNORE_CASE)
            .find(normalized)?.groupValues?.get(1)
        if (modeName != null) {
            assistantMode = AssistantMode.fromStored(modeName)
            getSharedPreferences("local_assistant", MODE_PRIVATE).edit()
                .putString("assistant_mode", assistantMode.key).apply()
            previousConversationIntent = null
            return "Mitra mode changed to ${assistantMode.label}."
        }
        val localReply = HandsFreeLocalCommands.handle(
            this,
            text,
            language,
            memory,
            onOnlineDisabled = { (brain as? HybridBrain)?.cancelOnline() }
        )
        if (localReply != null) {
            previousConversationIntent = null
            return localReply
        }
        val taskReply = HandsFreeTaskCommands.handle(this, text, language)
        if (taskReply != null) {
            previousConversationIntent = null
            return taskReply
        }
        val action = DeviceActionRouter.create(this, text)
        if (action != null) {
            previousConversationIntent = null
            try {
                action.intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                startActivity(action.intent)
                return action.reply
            } catch (_: Throwable) {
                return if (language.startsWith("te")) "ఈ action పూర్తి చేయడానికి ఫోన్ unlock చేసి assistant‌ను తెరవండి." else "Please unlock your phone and open the assistant to complete that action."
            }
        }
        val recentConversation = memory?.recent(14).orEmpty().dropLast(1)
            .map { "${it.role.uppercase(Locale.ROOT)}: ${it.text}" }
        val conversation = ConversationPolicy.reply(
            text,
            previousConversationIntent,
            recentContext = recentConversation
        )
        if (conversation != null) {
            previousConversationIntent = conversation.intent
            return conversation.text
        }
        previousConversationIntent = null
        val localBrain = brain
        val hybridBrain = localBrain as? HybridBrain
        if (localBrain != null && (localBrain.state == LocalBrain.State.READY || hybridBrain?.onlineEnabled == true)) {
            val recent = memory?.recent(8).orEmpty().dropLast(1)
            val related = memory?.search(text, 8).orEmpty()
            val context = (related + recent).distinctBy { it.id }.sortedBy { it.id }.takeLast(16)
                .map { "${it.role.uppercase(Locale.ROOT)}: ${it.text}" }
            val instructions = assistantProfile.personaInstructions(language, text) + "\n" + AssistantModePolicy.instructions(assistantMode)
            val tools = listOf(
                LocalAgentTool("search_memory", "Search saved local conversation memory by topic") { args ->
                    val query = args.optString("query").trim().take(240)
                    if (query.isBlank()) "Provide a topic to search."
                    else memory?.search(query, 8).orEmpty().joinToString("\n") { it.text }
                        .ifBlank { "No matching local memory was found." }
                },
                LocalAgentTool("get_local_time", "Read the current local date and time") {
                    java.time.LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))
                },
                LocalAgentTool("recent_conversation", "Read recent local conversation messages") {
                    memory?.recent(8).orEmpty().dropLast(1).joinToString("\n") { "${it.role}: ${it.text}" }
                        .ifBlank { "No earlier conversation is available." }
                }
            )
            return try {
                runBlocking {
                    val agentResult = LocalAgentLoop(
                        planner = { goal, agentContext, availableTools, previousResults ->
                            localBrain.planAgentStep(goal, agentContext, availableTools, previousResults, instructions)
                        },
                        tools = tools,
                        maxSteps = 8
                    ).run(text, context)
                    if (agentResult.allowOnlineFallback || agentResult.answer.isBlank()) {
                        localBrain.reply(text, context, instructions)
                    } else {
                        agentResult.answer
                    }
                }
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                if (language.startsWith("te")) "Local AI సమాధానం ఇవ్వలేకపోయింది: ${t.message ?: "లోపం"}" else "The local AI couldn't respond: ${t.message ?: "error"}"
            }
        }
        return if (language.startsWith("te")) {
            "మీ command గుర్తించాను: $text. పూర్తి conversational సమాధానాల కోసం local AI model‌ను import చేయాలి."
        } else {
            "I recognized: $text. Import a local AI model to enable full offline conversational replies."
        }
    }

    private val speechGate = SpeechPlaybackGate()

    private fun speakReply(text: String) {
        if (text.isBlank() || stopped.get() || callActive || !assistantMode.speechEnabled) return
        val ticket = speechGate.begin() ?: return
        val localTts = tts
        if (localTts?.isReady == true) {
            if (speechGate.isActive(ticket)) localTts.speak(text)
            return
        }
        val latch = CountDownLatch(1)
        var initStatus = TextToSpeech.ERROR
        val engine = TextToSpeech(this) { result -> initStatus = result; latch.countDown() }
        androidTts = engine
        if (!latch.await(12, TimeUnit.SECONDS) || initStatus != TextToSpeech.SUCCESS) {
            engine.shutdown()
            throw IllegalStateException("No speech engine is ready")
        }
        if (callActive || stopped.get()) {
            engine.shutdown()
            androidTts = null
            return
        }
        val wanted = if (language.startsWith("te")) "te" else "en"
        engine.setLanguage(Locale.forLanguageTag(language))
        val voice = engine.voices?.firstOrNull { it.locale.language == wanted && !it.isNetworkConnectionRequired }
        if (voice == null) {
            engine.shutdown()
            androidTts = null
            throw IllegalStateException("No offline ${wanted} voice installed. Import a local VITS voice model.")
        }
        engine.voice = voice
        val spoken = CountDownLatch(1)
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onDone(utteranceId: String?) { spoken.countDown() }
            override fun onStop(utteranceId: String?, interrupted: Boolean) { spoken.countDown() }
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) { spoken.countDown() }
            override fun onError(utteranceId: String?, errorCode: Int) { spoken.countDown() }
        })
        if (callActive || stopped.get()) {
            engine.shutdown()
            androidTts = null
            return
        }
        val started = speechGate.runIfActive(ticket) {
            engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "mitra_handsfree_reply")
        }
        if (!started) {
            engine.shutdown()
            androidTts = null
            return
        }
        spoken.await(90, TimeUnit.SECONDS)
        engine.shutdown()
        androidTts = null
    }

    private fun onCallStateChanged(inCall: Boolean) {
        callActive = inCall
        if (inCall) {
            speechGate.pause()
            detector?.close()
            detector = null
            try { commandRecorder?.stop() } catch (_: Exception) { }
            try { androidTts?.stop() } catch (_: Exception) { }
            try { tts?.pause() } catch (_: Exception) { }
            updateNotification("Call active · Hey Mitra microphone listening paused")
        } else if (active && !stopped.get()) {
            speechGate.resume()
            try { tts?.resume() } catch (_: Exception) { }
            updateNotification("Call ended · resuming Mitra wake listening")
            try {
                restartWakeDetector()
            } catch (t: Throwable) {
                // A microphone/KWS restart can fail transiently after telephony releases audio focus.
                // Route it through the same bounded backoff as every other listener failure.
                scheduleWakeRestart(t.message ?: t.javaClass.simpleName)
            }
        }
    }

    private fun restartWakeDetector() {
        detector?.close()
        detector = null
        if (active && !stopped.get() && !callActive) startWakeDetector()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Hands-free microphone", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Shows when Mitra is actively listening for its wake word and voice commands."
            }
        )
    }

    private fun listeningNotification(message: String): Notification {
        val stopIntent = PendingIntent.getService(
            this, 4103, Intent(this, WakeWordForegroundService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notificationDismissedIntent = PendingIntent.getService(
            this, 4104,
            Intent(this, WakeWordForegroundService::class.java).setAction(ACTION_NOTIFICATION_DISMISSED),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val openUiIntent = PendingIntent.getActivity(
            this, 4102,
            Intent(this, MainActivity::class.java).setAction(ACTION_OPEN_UI)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("Mitra · Hands-free")
            .setContentText(message)
            .setContentIntent(openUiIntent)
            .setDeleteIntent(notificationDismissedIntent)
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .addAction(android.R.drawable.ic_media_pause, "Stop listening", stopIntent)
            .build()
    }

    private fun updateNotification(message: String) {
        getSystemService(NotificationManager::class.java)
            .notify(LISTENING_NOTIFICATION_ID, listeningNotification(message))
    }

    /**
     * Stop producers first. A command worker may still be inside ASR/TTS, so
     * native runtimes are released by that worker only after its final use.
     */
    private fun requestSessionStop() {
        active = false
        stopped.set(true)
        speechGate.pause()
        try { brain?.cancel() } catch (_: Exception) { }
        // Preserve the saved user intent on unexpected service destruction so
        // Android can recreate this sticky foreground service. Explicit Stop and
        // startup failures clear it before reaching this method.
        restartWorker?.interrupt()
        restartWorker = null
        try { detector?.close() } catch (_: Exception) { }
        detector = null
        try { commandRecorder?.stop() } catch (_: Exception) { }
        try { androidTts?.stop() } catch (_: Exception) { }
        try { tts?.stop() } catch (_: Exception) { }
        try { worker?.interrupt() } catch (_: Exception) { }
        try { callStateMonitor?.close() } catch (_: Exception) { }
        callStateMonitor = null
    }

    private val runtimeReleased = AtomicBoolean(false)

    private fun releaseRuntimeResources() {
        if (!runtimeReleased.compareAndSet(false, true)) return
        try { detector?.close() } catch (_: Exception) { }; detector = null
        try { asr?.close() } catch (_: Exception) { }; asr = null
        try { tts?.close() } catch (_: Exception) { }; tts = null
        try { brain?.close() } catch (_: Exception) { }; brain = null
        try { memory?.close() } catch (_: Exception) { }; memory = null
        try { androidTts?.shutdown() } catch (_: Exception) { }; androidTts = null
    }

    override fun onDestroy() {
        requestSessionStop()
        val activeWorker = worker
        if (activeWorker != null && activeWorker !== Thread.currentThread()) {
            try { activeWorker.join(3_000L) } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
            }
        }
        // If the worker is still inside a native call, its finally block owns
        // releaseRuntimeResources(); do not close an engine concurrently.
        if (activeWorker == null || !activeWorker.isAlive) releaseRuntimeResources()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) stopForeground(STOP_FOREGROUND_REMOVE)
        else @Suppress("DEPRECATION") stopForeground(true)
        super.onDestroy()
    }
}
