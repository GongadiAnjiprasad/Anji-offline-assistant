package com.anji.offlineassistant

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.app.RemoteInput
import androidx.documentfile.provider.DocumentFile
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.BatteryManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : Activity(), TextToSpeech.OnInitListener {
    private lateinit var status: TextView
    private lateinit var output: TextView
    private lateinit var input: EditText
    private lateinit var memoryCount: TextView
    private lateinit var conversationList: LinearLayout
    private lateinit var conversationScroll: ScrollView
    private var recognizer: SpeechRecognizer? = null
    private val sherpaAsr by lazy { SherpaOfflineAsr(this) }
    private val sherpaTts by lazy { SherpaOfflineTts() }
    @Volatile private var sherpaRecording = false
    private var tts: TextToSpeech? = null
    private var selectedLanguage = "en-IN"
    private var previousConversationIntent: String? = null
    private val prefs by lazy { getSharedPreferences("local_assistant", MODE_PRIVATE) }
    private lateinit var memory: ConversationMemory
    @Volatile private var semanticEmbedder: SemanticTextEmbedder? = null
    @Volatile private var semanticModelId: String = ""
    private val localBrain = LiteRtLocalBrain()
    private var wakeWordDetector: SherpaWakeWordDetector? = null
    private var wakeWordActive = false
    private var wakeButton: Button? = null
    private var modeButton: Button? = null
    private var voiceOrb: VoiceOrbView? = null

    private enum class OrbMode { IDLE, LISTENING, PROCESSING, SPEAKING }

    /** Organic gold orb; microphone RMS drives listening motion, TTS lifecycle drives reply motion. */
    private inner class VoiceOrbView : View(this@MainActivity) {
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = dp(2).toFloat()
            strokeCap = Paint.Cap.ROUND
        }
        private val inner = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = dp(1).toFloat()
            color = Color.rgb(255, 203, 120)
            alpha = 115
        }
        @Volatile private var mode = OrbMode.IDLE
        @Volatile private var inputLevel = 0f
        private val startedAt = android.os.SystemClock.uptimeMillis()

        fun setMode(next: OrbMode) {
            mode = next
            if (next != OrbMode.LISTENING) inputLevel = 0f
            invalidate()
        }

        fun setInputLevel(level: Float) {
            inputLevel = level.coerceIn(0f, 0.22f)
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val cx = width / 2f
            val cy = height / 2f
            val base = minOf(width, height) * 0.355f
            val seconds = (android.os.SystemClock.uptimeMillis() - startedAt) / 1000f
            val listening = mode == OrbMode.LISTENING
            val speaking = mode == OrbMode.SPEAKING
            val processing = mode == OrbMode.PROCESSING
            val activity = if (listening || speaking) inputLevel * 2.8f else if (processing) 0.045f else 0.012f
            val pulse = 1f + activity + 0.012f * kotlin.math.sin(seconds * if (speaking) 5f else 1.7f)
            val radius = base * pulse

            // Deep, almost-black glass centre with a warm gold/copper luminous rim.
            fill.style = Paint.Style.FILL
            fill.shader = RadialGradient(cx - radius * .24f, cy - radius * .32f, radius * 1.45f,
                intArrayOf(Color.rgb(56, 35, 18), Color.rgb(22, 18, 17), Color.rgb(5, 13, 25)),
                floatArrayOf(0f, .58f, 1f), Shader.TileMode.CLAMP)
            canvas.drawCircle(cx, cy, radius * .94f, fill)
            fill.shader = null

            val wave = Path()
            val points = 180
            for (i in 0..points) {
                val angle = (i.toFloat() / points) * (Math.PI * 2.0).toFloat()
                val voiceWave = kotlin.math.sin(angle * 3f + seconds * 2.2f) * activity * .42f
                val fluid = kotlin.math.sin(angle * 2f - seconds * 1.15f) * .018f +
                    kotlin.math.sin(angle * 5f + seconds * 1.65f) * .009f
                val r = radius * (1f + fluid + voiceWave)
                val x = cx + kotlin.math.cos(angle) * r
                val y = cy + kotlin.math.sin(angle) * r
                if (i == 0) wave.moveTo(x, y) else wave.lineTo(x, y)
            }
            wave.close()
            edge.shader = null
            edge.color = Color.rgb(255, 188, 91)
            edge.alpha = 65
            edge.strokeWidth = dp(10).toFloat()
            edge.setShadowLayer(dp(18).toFloat(), 0f, 0f, Color.rgb(255, 160, 65))
            canvas.drawPath(wave, edge)
            edge.clearShadowLayer()
            edge.strokeWidth = dp(2).toFloat()
            edge.alpha = 235
            edge.shader = android.graphics.LinearGradient(cx - radius, cy - radius, cx + radius, cy + radius,
                intArrayOf(Color.rgb(255, 224, 153), Color.rgb(255, 174, 82), Color.rgb(255, 112, 65)),
                null, Shader.TileMode.CLAMP)
            canvas.drawPath(wave, edge)
            edge.shader = null

            val ringRadius = radius * (0.72f + if (processing) .035f * kotlin.math.sin(seconds * 3f) else 0f)
            inner.alpha = if (mode == OrbMode.IDLE) 65 else 135
            canvas.drawCircle(cx, cy, ringRadius, inner)
            if (mode != OrbMode.IDLE) {
                val glint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(255, 211, 133)
                    alpha = 155
                    style = Paint.Style.STROKE
                    strokeWidth = dp(1).toFloat()
                }
                canvas.drawArc(cx - radius * 1.08f, cy - radius * 1.08f, cx + radius * 1.08f, cy + radius * 1.08f,
                    (seconds * 32f) % 360f, 78f, false, glint)
            }
            postInvalidateDelayed(32)
        }
    }

    private fun setOrbMode(mode: OrbMode) {
        runOnUiThread { voiceOrb?.setMode(mode) }
    }

    private fun showAssistantModeDialog() {
        val modes = AssistantMode.entries
        val labels = modes.map { it.label }.toTypedArray()
        val current = AssistantMode.fromStored(prefs.getString("assistant_mode", null))
        AlertDialog.Builder(this)
            .setTitle("Mitra mode")
            .setSingleChoiceItems(labels, modes.indexOf(current)) { dialog, which ->
                val selected = modes[which]
                prefs.edit().putString("assistant_mode", selected.key).apply()
                modeButton?.text = "Mode: ${selected.label}"
                status.text = "Mitra mode changed to ${selected.label}."
                dialog.dismiss()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }
    private var pendingHandsFreeStart = false
    private val activityScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private fun selectedAssistantMode(): AssistantMode =
        AssistantMode.fromStored(prefs.getString("assistant_mode", null))

    private fun isTelugu(): Boolean = selectedLanguage.startsWith("te")

    /** Persist the transcript immediately; semantic indexing is best-effort and local. */
    private fun saveMessage(role: String, text: String) {
        val id = memory.add(role, text)
        val embedder = semanticEmbedder ?: return
        val modelId = semanticModelId
        if (id <= 0L || modelId.isBlank()) return
        activityScope.launch(Dispatchers.IO) {
            try {
                memory.saveEmbedding(id, modelId, embedder.embed(text))
            } catch (_: Throwable) {
                // Keep the original transcript even if optional embedding inference fails.
            }
        }
    }

    private fun backfillSemanticMemory() {
        val embedder = semanticEmbedder ?: return
        val modelId = semanticModelId
        if (modelId.isBlank()) return
        activityScope.launch(Dispatchers.IO) {
            var indexed = 0
            val pending = memory.missingEmbeddings(modelId, 2000)
            for (message in pending) {
                try {
                    memory.saveEmbedding(message.id, modelId, embedder.embed(message.text))
                    indexed++
                } catch (_: Throwable) {
                    // A single unsupported/oversized message must not stop the remaining index.
                }
            }
            withContext(Dispatchers.Main) {
                if (indexed > 0 && ::status.isInitialized) {
                    status.text = "Semantic memory indexed $indexed existing messages locally."
                }
            }
        }
    }

    private fun isMemoryRecallRequest(text: String): Boolean {
        val value = TenglishCommandNormalizer.normalize(text).lowercase(Locale.ROOT)
        return listOf("search memory", "what did we discuss", "what we discussed", "remember when",
            "last time", "previous discussion", "manam appudu", "manam em matladam",
            "appudu discuss", "gurthunda", "gurthu unda", "మనం ఏం మాట్లాడాం",
            "అప్పుడు మాట్లాడిన", "గుర్తుందా", "పాత సంభాషణ").any { value.contains(it) }
    }

    private fun memoryRecallQuery(text: String): String = text
        .replace(Regex("(?i)search memory|what did we discuss( about)?|what we discussed( about)?|remember when|last time|previous discussion|manam appudu|manam em matladam|appudu discuss|gurthunda|gurthu unda"), "")
        .replace(Regex("మనం ఏం మాట్లాడాం|అప్పుడు మాట్లాడిన|గుర్తుందా|పాత సంభాషణ"), "")
        .trim()
    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
    private fun panel(): GradientDrawable = GradientDrawable().apply {
        setColor(Color.rgb(28, 31, 42)); cornerRadius = dp(20).toFloat()
        setStroke(dp(1), Color.rgb(57, 63, 81))
    }
    private fun makeText(text: String, size: Float, color: Int, bold: Boolean = false): TextView =
        TextView(this).apply {
            this.text = text; textSize = size; setTextColor(color)
            if (bold) setTypeface(typeface, Typeface.BOLD)
        }
    private fun styleLanguageButton(button: Button, selected: Boolean) {
        button.background = GradientDrawable().apply {
            setColor(if (selected) Color.rgb(255, 196, 105) else Color.rgb(47, 52, 68))
            cornerRadius = dp(15).toFloat()
        }
        button.setTextColor(if (selected) Color.rgb(18, 22, 30) else Color.WHITE)
    }

    private fun makeButton(label: String, id: Int? = null, accent: Boolean = false): Button =
        Button(this).apply {
            text = label; id?.let { this.id = it }
            isAllCaps = false; textSize = 14f
            setTextColor(if (accent) Color.rgb(18, 22, 30) else Color.WHITE)
            background = GradientDrawable().apply {
                setColor(if (accent) Color.rgb(255, 196, 105) else Color.rgb(47, 52, 68))
                cornerRadius = dp(15).toFloat()
            }
            minHeight = dp(46)
            setPadding(dp(14), dp(4), dp(14), dp(4))
        }

    private fun selectedFileTree(): DocumentFile? {
        val uriText = prefs.getString("file_tree_uri", null) ?: return null
        return try { DocumentFile.fromTreeUri(this, android.net.Uri.parse(uriText)) } catch (_: Exception) { null }
    }

    private fun browseLocalFiles() {
        val picker = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        }
        startActivityForResult(picker, 46)
    }

    private fun describeLocalFiles(query: String? = null): String {
        val root = selectedFileTree()
            ?: return "Choose a folder first: say 'browse files'. Access is limited to the folder you select."
        if (!root.exists() || !root.isDirectory) return "The selected folder is unavailable. Choose it again with 'browse files'."
        val matches = mutableListOf<String>()
        val pending = ArrayDeque<Pair<DocumentFile, Int>>()
        pending.add(root to 0)
        var visited = 0
        while (pending.isNotEmpty() && visited < 500 && matches.size < 40) {
            val (dir, depth) = pending.removeFirst()
            val children = try { dir.listFiles() } catch (_: Exception) { emptyArray() }
            for (child in children) {
                visited++
                val name = child.name ?: continue
                if (query.isNullOrBlank() || name.contains(query, ignoreCase = true)) {
                    matches.add((if (child.isDirectory) "[Folder] " else "[File] ") + name)
                }
                if (child.isDirectory && depth < 4 && visited < 500) pending.add(child to depth + 1)
                if (visited >= 500 || matches.size >= 40) break
            }
        }
        return when {
            matches.isEmpty() && query != null -> "No matching files or folders found for '$query'."
            matches.isEmpty() -> "The selected folder is empty."
            else -> matches.joinToString("\n") + if (visited >= 500 || matches.size >= 40) "\n(Results limited for safety.)" else ""
        }
    }

    /** Read a small text file by exact name inside the SAF folder the user selected. */
    private fun readSelectedTextFile(requestedName: String): String {
        val name = requestedName.trim()
        if (name.isBlank() || name.length > 180 || name.contains('/') || name.contains('\\')) {
            return "Rejected: provide an exact filename, not a path."
        }
        val extension = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
        if (extension !in setOf("txt", "md", "csv", "json", "xml", "log")) {
            return "Only plain-text TXT, MD, CSV, JSON, XML and LOG files can be read by this tool."
        }
        val root = selectedFileTree()
            ?: return "Choose a folder first. File access is limited to the folder you select."
        val pending = ArrayDeque<Pair<DocumentFile, Int>>()
        pending.add(root to 0)
        var visited = 0
        while (pending.isNotEmpty() && visited < 500) {
            val (directory, depth) = pending.removeFirst()
            val children = try { directory.listFiles() } catch (_: Exception) { emptyArray() }
            for (child in children) {
                visited++
                val childName = child.name ?: continue
                if (child.isFile && childName.equals(name, ignoreCase = true)) {
                    val input = try { contentResolver.openInputStream(child.uri) }
                    catch (_: Exception) { null }
                        ?: return "The selected file could not be opened."
                    return input.use { stream ->
                        val output = java.io.ByteArrayOutputStream()
                        val buffer = ByteArray(8192)
                        var total = 0
                        while (true) {
                            val count = stream.read(buffer, 0, minOf(buffer.size, 64 * 1024 + 1 - total))
                            if (count <= 0) break
                            total += count
                            if (total > 64 * 1024) return@use "File is larger than the 64 KB local-agent read limit."
                            output.write(buffer, 0, count)
                        }
                        String(output.toByteArray(), Charsets.UTF_8)
                    }
                }
                if (child.isDirectory && depth < 4 && visited < 500) pending.add(child to depth + 1)
                if (visited >= 500) break
            }
        }
        return "No exact matching text file was found in the selected folder."
    }

    private fun isNotificationAccessCommand(command: String): Boolean =
        command in setOf(
            "enable notification access", "notification access", "నోటిఫికేషన్ యాక్సెస్",
            "hide notification content", "notification privacy on", "నోటిఫికేషన్ వివరాలు దాచు",
            "show notification content", "notification privacy off", "నోటిఫికేషన్ వివరాలు చూపించు",
            "list blocked notification apps", "pause notification capture", "stop notification capture",
            "నోటిఫికేషన్ క్యాప్చర్ ఆపు", "resume notification capture", "start notification capture",
            "నోటిఫికేషన్ క్యాప్చర్ ప్రారంభించు", "clear notification history", "delete notification history",
            "నోటిఫికేషన్ చరిత్ర తొలగించు", "show notification history", "list notifications",
            "notification history", "నోటిఫికేషన్ చరిత్ర చూపించు", "show notifications",
            "read notifications", "read notifications aloud", "notifications chupinchu",
            "నోటిఫికేషన్లు చూపించు", "నోటిఫికేషన్లు చదువు", "notification reply status",
            "can i reply", "reply availability"
        ) ||
        command.startsWith("reply notification with ") ||
        command.startsWith("reply to notification ") ||
        Regex("^(?:block|unblock) notification app\\s+[A-Za-z0-9_.]+$", RegexOption.IGNORE_CASE).matches(command)

    private fun respond(raw: String): String {
        val text = raw.trim()
        val normalized = TenglishCommandNormalizer.normalize(text).lowercase(Locale.ROOT)
        if (!BuildConfig.NOTIFICATION_ACCESS_ENABLED && isNotificationAccessCommand(normalized)) {
            return if (isTelugu()) {
                "ఈ Sideload build లో notification reading/reply feature చేర్చలేదు. ఈ feature అవసరమైతే Full build ఉపయోగించండి."
            } else {
                "Notification reading and inline replies are not included in this sideload-safe build. Use the Full build for those features."
            }
        }
        if (normalized in setOf("import semantic model", "semantic memory model", "import embeddings")) {
            chooseSemanticModelFolder()
            return "Select model.tflite + vocab.txt, or model.tflite + sentencepiece.bpe.model. For Telugu/English semantic recall use multilingual-e5-small (512 tokens, 384 dimensions). Mitra will not download files."
        }
        if (normalized.isEmpty()) return if (isTelugu()) "ఏదైనా టైప్ చేయండి లేదా మాట్లాడండి." else "Type or say something to begin."
        // Plan a complete ordered workflow in one request; every step remains approval-gated.
        val planSequence = Regex("^agent plan sequence\\s+(.+)$", RegexOption.IGNORE_CASE).find(normalized)
        if (planSequence != null) {
            val request = TenglishCommandNormalizer.normalize(
                Regex("^agent\\s+plan\\s+sequence\\s+", RegexOption.IGNORE_CASE).replace(text, "")
            )
            val plans = AgentTaskPlanner.planSequence(request)
                ?: return "I couldn't safely parse that workflow. Use 2–10 supported steps separated by 'then' or semicolons, such as: agent plan sequence remind me in 10 minutes to call mom then set timer for 5 minutes."
            return try {
                AgentTaskStore(this).use { tasks ->
                    val ids = tasks.enqueueSequence(plans)
                    val list = ids.joinToString(",") { "#$it" }
                    "Queued workflow steps $list for approval. Approve all together with 'agent approve sequence $list', then run with 'agent run sequence $list'."
                }
            } catch (t: Throwable) {
                "Could not queue the complete workflow: ${t.message ?: "error"}"
            }
        }
        // Offline automation agent: planning is separate from approval and execution.
        if (normalized.startsWith("agent plan ")) {
            val plan = AgentTaskPlanner.plan(TenglishCommandNormalizer.normalize(Regex("^agent\\s+plan\\s+", RegexOption.IGNORE_CASE).replace(text, "")))
                ?: return if (isTelugu()) "ఈ agent reminders, apps, timers మరియు alarms support చేస్తుంది. ఉదా: agent plan remind me in 10 minutes to call mom; agent plan open app YouTube; agent plan timer pettu 5 nimishalu; agent plan alarm pettu 7:30 pm" else "Supported plans: reminders, local app launches, Clock timers and alarms. Examples: agent plan remind me in 10 minutes to call mom; agent plan open app YouTube; agent plan set timer for 5 minutes; agent plan set alarm for 7:30 pm"
            return try {
                AgentTaskStore(this).use { tasks ->
                    val id = tasks.enqueue(plan.title, plan.action, AgentTaskPlanner.encode(plan))
                    if (isTelugu()) "Task #$id approval కోసం queue చేశాను. అదే task అమలు చేయడానికి 'agent approve #$id' తర్వాత 'agent run #$id' చెప్పండి." else "Queued task #$id for approval. To execute this exact task, say 'agent approve #$id' and then 'agent run #$id'."
                }
            } catch (t: Throwable) {
                "Could not queue agent task: ${t.message ?: "error"}"
            }
        }
        if (normalized in setOf("agent tasks", "show agent tasks", "automation tasks")) {
            return AgentTaskStore(this).use { tasks ->
                val items = tasks.list(30)
                if (items.isEmpty()) "No automation tasks queued."
                else items.joinToString("\n") { "#${it.id} · ${it.title} · ${it.state}" + (it.lastError?.let { error -> " · $error" } ?: "") }
            }
        }
        val statusAgentTask = Regex("^agent status #?([0-9]+)$", RegexOption.IGNORE_CASE).find(normalized)
        if (statusAgentTask != null) {
            val id = statusAgentTask.groupValues[1].toLongOrNull() ?: -1L
            return AgentTaskStore(this).use { tasks ->
                val task = if (id > 0) tasks.get(id) else null
                if (task == null) "I couldn't find agent task #$id."
                else buildString {
                    append("Task #${task.id}: ${task.title}\n")
                    append("Status: ${task.state} · Attempts: ${task.attempts}/${AgentTaskStore.MAX_ATTEMPTS}")
                    task.lastError?.let { append("\nLast error: $it") }
                }
            }
        }
        val approveSequence = Regex("^agent approve sequence\\s+(.+)$", RegexOption.IGNORE_CASE).find(normalized)
        if (approveSequence != null) {
            val tokens = approveSequence.groupValues[1].split(",", ";").map { it.trim() }
            val ids = tokens.mapNotNull { Regex("#?([0-9]+)").matchEntire(it)?.groupValues?.get(1)?.toLongOrNull() }
            if (ids.size != tokens.size) return "Workflow IDs are invalid. Use: agent approve sequence #1,#2."
            return AgentTaskStore(this).use { tasks ->
                if (tasks.approveSequence(ids)) "Approved all workflow steps: " + ids.joinToString(", ") { "#$it" } + ". Run with 'agent run sequence " + ids.joinToString(",") { "#$it" } + "'."
                else "Workflow approval failed. Every listed task must exist and still be waiting for approval; no steps were approved."
            }
        }
        val approveAgentTask = Regex("^agent approve #?([0-9]+)$", RegexOption.IGNORE_CASE).find(normalized)
        if (approveAgentTask != null) {
            val id = approveAgentTask.groupValues[1].toLongOrNull() ?: -1L
            return AgentTaskStore(this).use { tasks ->
                if (id > 0 && tasks.approve(id)) "Task #$id approved and queued. Say 'agent run #$id' to execute this exact task."
                else "Task #$id could not be approved. Check its current state with 'agent tasks'."
            }
        }
        val cancelAgentTask = Regex("^agent cancel #?([0-9]+)$", RegexOption.IGNORE_CASE).find(normalized)
        if (cancelAgentTask != null) {
            val id = cancelAgentTask.groupValues[1].toLongOrNull() ?: -1L
            return AgentTaskStore(this).use { tasks ->
                if (id > 0 && tasks.cancel(id)) "Cancelled agent task #$id."
                else "Task #$id could not be cancelled. Only waiting or queued tasks can be cancelled."
            }
        }
        val retryAgentTask = Regex("^agent retry #?([0-9]+)$", RegexOption.IGNORE_CASE).find(normalized)
        if (retryAgentTask != null) {
            val id = retryAgentTask.groupValues[1].toLongOrNull() ?: -1L
            return AgentTaskStore(this).use { tasks ->
                if (id > 0 && tasks.retry(id)) "Task #$id re-queued for a bounded retry. Say 'agent run #$id' to execute this task."
                else "Task #$id cannot be retried. It may not be failed or may have reached the attempt limit."
            }
        }
        val runSequence = Regex("^agent run sequence\\s+(.+)$", RegexOption.IGNORE_CASE).find(normalized)
        if (runSequence != null) {
            val tokens = runSequence.groupValues[1].split(",", ";").map { it.trim() }
            val ids = tokens.mapNotNull { Regex("#?([0-9]+)").matchEntire(it)?.groupValues?.get(1)?.toLongOrNull() }
            if (ids.size != tokens.size) return "Workflow IDs are invalid. Use: agent run sequence #1,#2."
            val result = AutomationWorkflowRunner.run(
                ids = ids,
                loadTask = { id -> AgentTaskStore(this).use { it.get(id) } },
                execute = { id -> AutomationAgent(this).run(id) }
            )
            return result.error ?: "Workflow completed in order: " + result.completedIds.joinToString(", ") { "#$it" } + "."
        }
        val runSpecificAgentTask = Regex("^agent run #?([0-9]+)$", RegexOption.IGNORE_CASE).find(normalized)
        if (runSpecificAgentTask != null) {
            val id = runSpecificAgentTask.groupValues[1].toLongOrNull() ?: -1L
            val result = (if (id > 0) AutomationAgent(this).run(id) else null)
                ?: return "Task #$id is not queued for execution. Approve it first or inspect 'agent status #$id'."
            return if (result.state == AgentTaskStore.State.SUCCEEDED)
                "Agent completed task #${result.id}: ${result.title}" + (result.resultMessage?.let { " $it" } ?: "")
            else "Agent task #${result.id} failed: ${result.lastError ?: "unknown error"}"
        }
        if (normalized in setOf("agent run", "run agent task", "execute approved task")) {
            val result = AutomationAgent(this).runNext()
                ?: return "No approved automation tasks are waiting to run."
            return if (result.state == AgentTaskStore.State.SUCCEEDED)
                "Agent completed task #${result.id}: ${result.title}" + (result.resultMessage?.let { " $it" } ?: "")
            else "Agent task #${result.id} failed: ${result.lastError ?: "unknown error"}"
        }


        if (normalized in setOf("browse files", "open file manager", "choose files folder", "ఫైల్స్ చూపించు")) {
            browseLocalFiles()
            return "Select a folder. I can list/search names inside it only; I will not modify or delete files."
        }
        if (normalized in setOf("list files", "show files", "నా files చూపించు", "ఫైళ్లు చూపించు")) return describeLocalFiles()
        val fileSearch = Regex("""^(?:search files|find file|find files)\s+(.+)$""", RegexOption.IGNORE_CASE).find(text)
        if (fileSearch != null) return describeLocalFiles(fileSearch.groupValues[1].trim())

        val replyRequest = Regex("^(?:reply notification with|reply to notification)\\s+(.+)$", RegexOption.IGNORE_CASE).find(text)
        if (replyRequest != null) {
            val message = replyRequest.groupValues[1].trim()
            if (message.isBlank()) return if (isTelugu()) "Reply message ఖాళీగా ఉంది." else "The reply message is empty."
            val target = NotificationReplyBridge.target
                ?: return if (isTelugu()) "ఇటీవల reply చేయగల notification లేదు. ఆ notification ఇంకా active లో ఉందో చూడండి." else "No active notification with an inline-reply action is available."
            AlertDialog.Builder(this)
                .setTitle("Review notification reply")
                .setMessage("App: ${target.packageName}\nTo: ${target.title}\n\nMessage:\n$message\n\nSend only after you confirm.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Send reply") { _, _ ->
                    try {
                        val fillIn = Intent()
                        val results = android.os.Bundle().apply {
                            putCharSequence(target.remoteInputs.first().resultKey, message)
                        }
                        RemoteInput.addResultsToIntent(target.remoteInputs, fillIn, results)
                        target.pendingIntent.send(this, 0, fillIn)
                        status.text = "Reply sent to ${target.packageName}."
                    } catch (_: Exception) {
                        status.text = "Reply could not be sent. The notification may have expired."
                    }
                }
                .show()
            return if (isTelugu()) "Reply పంపే ముందు preview చూపించాను. Send reply నొక్కితేనే పంపబడుతుంది." else "Reply preview is ready. Nothing is sent until you tap Send reply."
        }
        if (normalized in setOf("notification reply status", "can i reply", "reply availability")) {
            val target = NotificationReplyBridge.target
            return if (target == null) "No active notification currently exposes an inline reply action."
            else "Reply available for ${target.packageName}: ${target.title}. A confirmation dialog is required before sending."
        }

        val help = normalized in setOf("help", "sahayam", "సహాయం", "సహాయము") ||
            normalized.contains("commands") || normalized.contains("ఏం చేయగలవు")
        if (help) return if (isTelugu())
            "నేను ఈ ఫోన్‌లో సంభాషణలను ఆటోమేటిక్‌గా భద్రపరుస్తాను. పాత విషయాల కోసం 'search memory <విషయం>' లేదా 'మనం ఏం మాట్లాడాం' అని అడగండి. గుర్తుపెట్టుకో <విషయం>, జ్ఞాపకాలు చూపించు, జ్ఞాపకాలు తొలగించు, సమయం, తేదీ, బ్యాటరీ కూడా అందుబాటులో ఉన్నాయి."
        else "I keep this conversation on this device. Ask 'search memory <topic>' or 'what did we discuss about <topic>?'. Also available: remember <note>, show memories, clear memories, time, date and battery."

        if (normalized in setOf("time", "what time is it", "current time", "సమయం", "ఇప్పుడు సమయం ఎంత", "టైమ్ ఎంత")) {
            val time = LocalDateTime.now().format(DateTimeFormatter.ofPattern("hh:mm a", if (isTelugu()) Locale.forLanguageTag("te-IN") else Locale("en", "IN")))
            return if (isTelugu()) "ఇప్పుడు సమయం $time." else "The time is $time."
        }
        if (normalized in setOf("date", "today", "today's date", "what is the date", "ఈరోజు తేదీ", "తేదీ", "ఈ రోజు తేదీ ఎంత")) {
            val date = LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd-MM-yyyy", Locale.ROOT))
            return if (isTelugu()) "ఈరోజు తేదీ $date." else "Today's date is $date."
        }
        if (normalized in setOf("battery", "battery status", "battery level", "బ్యాటరీ", "బ్యాటరీ స్థితి", "బ్యాటరీ ఎంత ఉంది")) {
            val battery = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val level = battery?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = battery?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
            val percent = if (level >= 0 && scale > 0) (level * 100 / scale) else -1
            val charging = (battery?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1) in setOf(BatteryManager.BATTERY_STATUS_CHARGING, BatteryManager.BATTERY_STATUS_FULL)
            if (percent < 0) return if (isTelugu()) "బ్యాటరీ వివరాలు అందుబాటులో లేవు." else "Battery information is unavailable."
            return if (isTelugu()) "బ్యాటరీ $percent శాతం. " + if (charging) "చార్జింగ్ అవుతోంది." else "చార్జింగ్‌లో లేదు."
            else "Battery is at $percent%. " + if (charging) "Charging." else "Not charging."
        }

        val recurringReminder = RecurringReminderCommand.parse(text)
        if (recurringReminder != null) {
            if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 52)
                return if (isTelugu()) "ముందుగా notifications permission allow చేయండి. Recurring reminder ఇంకా save కాలేదు; permission ఇచ్చాక ఇదే command మళ్లీ చెప్పండి." else "Please allow notifications first. The recurring reminder is not saved yet; repeat the command after granting permission."
            }
            return try {
                val exactDelivery = ReminderStore(this).use { store ->
                    val id = store.add(recurringReminder.task, System.currentTimeMillis() + recurringReminder.intervalMs, recurringReminder.intervalMs)
                    ReminderScheduler.schedule(this, store.active().first { it.id == id }) == ReminderScheduler.Precision.EXACT
                }
                val base = if (isTelugu()) "ప్రతి ${recurringReminder.label}కి గుర్తు చేస్తాను: ${recurringReminder.task}" else "I'll remind you every ${recurringReminder.label}: ${recurringReminder.task}"
                if (exactDelivery) base else "$base (approximate timing; Android exact-alarm access is unavailable)."
            } catch (t: Throwable) {
                if (isTelugu()) "Recurring reminder save కాలేదు: ${t.message ?: "error"}" else "I couldn't save that recurring reminder: ${t.message ?: "error"}"
            }
        }

        val reminderMatch = Regex("^(?:remind me in|set reminder in)\\s+(\\d+)\\s+(minutes?|mins?|hours?|hrs?)\\s+(?:to\\s+)?(.+)$", RegexOption.IGNORE_CASE).find(text)
            ?: Regex("^(\\d+)\\s*(నిమిషాల్లో|నిమిషాలకు|గంటల్లో|గంటలకు)\\s*(?:నాకు\\s*)?(.+)$").find(text)
            ?: Regex("^(\\d+)\\s*(nimishallo|nimishalaki|gantallo|gantalaki)\\s+(.+)$", RegexOption.IGNORE_CASE).find(text)
        if (reminderMatch != null) {
            val amount = reminderMatch.groupValues[1].toLongOrNull() ?: 0L
            val unit = reminderMatch.groupValues[2].lowercase(Locale.ROOT)
            val isHours = unit.startsWith("h") || unit.startsWith("గంట") || unit.startsWith("ganta")
            val task = reminderMatch.groupValues[3].trim()
            val maxAmount = if (isHours) 720L else 43_200L
            if (amount <= 0 || amount > maxAmount || task.isBlank()) return if (isTelugu()) "గరిష్ఠంగా 30 రోజుల లోపు reminder పెట్టండి." else "Please set a reminder within 30 days."
            val duration = amount * 60_000L * if (isHours) 60L else 1L
            if (duration <= 0L || duration > 30L * 24 * 60 * 60 * 1000)
                return if (isTelugu()) "Reminder time లేదా విషయం సరిగా లేదు." else "Please check the reminder time and task (maximum 30 days)."
            if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 52)
                return if (isTelugu()) "ముందుగా notifications permission allow చేయండి. Reminder ఇంకా save కాలేదు; permission ఇచ్చాక ఇదే command మళ్లీ చెప్పండి." else "Please allow notifications first. I have not saved this reminder yet; repeat the same command after granting permission."
            }
            return try {
                val exactDelivery = ReminderStore(this).use { store ->
                    val id = store.add(task, System.currentTimeMillis() + duration)
                    ReminderScheduler.schedule(this, store.active().first { it.id == id }) == ReminderScheduler.Precision.EXACT
                }
                val base = if (isTelugu() || unit.startsWith("నిమిష") || unit.startsWith("గంట") || unit.startsWith("nimisha") || unit.startsWith("ganta")) "$amount $unit తర్వాత గుర్తు చేస్తాను: $task" else "I'll remind you in $amount $unit: $task"
                if (exactDelivery) base else if (isTelugu()) "$base (సుమారు సమయం; Android exact alarm access ఇవ్వలేదు)." else "$base (approximate timing; Android exact-alarm access is unavailable)."
            } catch (t: Throwable) {
                if (isTelugu()) "Reminder save కాలేదు: ${t.message ?: "error"}" else "I couldn't save that reminder: ${t.message ?: "error"}"
            }
        }

        if (normalized in setOf("show reminders", "list reminders", "నా reminders చూపించు", "రిమైండర్లు చూపించు", "reminders chupinchu", "reminders choopinchu")) {
            return ReminderStore(this).use { store ->
                val items = store.active()
                val blocked = store.blocked()
                if (items.isEmpty() && blocked.isEmpty()) {
                    if (isTelugu()) "ప్రస్తుతం reminders ఏవీ లేవు." else "You have no active reminders."
                } else {
                    val pendingLines = items.map { " #${it.id} · ${it.text} · ${java.text.DateFormat.getDateTimeInstance().format(java.util.Date(it.triggerAt))}" + if (it.repeatIntervalMs > 0L) " · repeats every ${RecurringReminderCommand.labelFor(it.repeatIntervalMs)}" else "" }
                    val blockedLines = blocked.map { " #${it.id} · ${it.text} · notifications disabled; delivery stopped after ${it.deliveryAttempts} retries." }
                    (pendingLines + blockedLines).joinToString("\n")
                }
            }
        }

        val cancelReminder = Regex("^(?:cancel|delete|remove)\\s+reminder\\s+#?(\\d+)$", RegexOption.IGNORE_CASE).find(text)
        if (cancelReminder != null) {
            val id = cancelReminder.groupValues[1].toLongOrNull() ?: -1L
            if (id <= 0L) return if (isTelugu()) "Reminder ID సరిగా లేదు." else "That reminder ID is invalid."
            return ReminderStore(this).use { store ->
                val existed = store.active().any { it.id == id } || store.blocked().any { it.id == id }
                if (existed) { ReminderScheduler.cancel(this, id); store.delete(id) }
                if (existed) if (isTelugu()) "Reminder #$id తొలగించాను." else "Cancelled reminder #$id."
                else if (isTelugu()) "ఆ ID తో active reminder దొరకలేదు." else "No active reminder found with that ID."
            }
        }

        if (normalized in setOf("enable notification access", "notification access", "నోటిఫికేషన్ యాక్సెస్")) {
            return try {
                startActivity(Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"))
                if (isTelugu()) "Settings లో Mitra Notification Access enable చేయండి." else "Enable Mitra under Notification Access in Settings."
            } catch (_: Exception) {
                if (isTelugu()) "Notification Access Settings తెరవలేకపోయాను." else "Could not open Notification Access settings."
            }
        }

        if (normalized in setOf("hide notification content", "notification privacy on", "నోటిఫికేషన్ వివరాలు దాచు")) {
            val p = getSharedPreferences("notification_inbox", MODE_PRIVATE)
            val editor = p.edit().putBoolean("hide_content", true).putString("latest_text", "")
            val count = p.getInt("history_count", 0).coerceIn(0, 30)
            for (index in 0 until count) editor.putString("history_${index}_text", "")
            editor.apply()
            return if (isTelugu()) "Notification message content దాచాను. పాత history లోని message text కూడా clear చేశాను." else "Notification content is now hidden. Existing stored message text was also cleared."
        }
        if (normalized in setOf("show notification content", "notification privacy off", "నోటిఫికేషన్ వివరాలు చూపించు")) {
            getSharedPreferences("notification_inbox", MODE_PRIVATE).edit().putBoolean("hide_content", false).apply()
            return if (isTelugu()) "కొత్త notifications message content capture అవుతుంది." else "Notification content capture is enabled for future notifications only."
        }
        val blockApp = Regex("^block notification app\\s+([A-Za-z0-9_.]+)$", RegexOption.IGNORE_CASE).find(text)
        if (blockApp != null) {
            val app = blockApp.groupValues[1]
            val p = getSharedPreferences("notification_inbox", MODE_PRIVATE)
            val blocked = p.getStringSet("blocked_packages", emptySet()).orEmpty().toMutableSet()
            blocked.add(app)
            p.edit().putStringSet("blocked_packages", blocked).apply()
            return "Blocked notification capture from $app."
        }
        val unblockApp = Regex("^unblock notification app\\s+([A-Za-z0-9_.]+)$", RegexOption.IGNORE_CASE).find(text)
        if (unblockApp != null) {
            val app = unblockApp.groupValues[1]
            val p = getSharedPreferences("notification_inbox", MODE_PRIVATE)
            val blocked = p.getStringSet("blocked_packages", emptySet()).orEmpty().toMutableSet()
            blocked.remove(app)
            p.edit().putStringSet("blocked_packages", blocked).apply()
            return "Allowed notification capture from $app."
        }
        if (normalized == "list blocked notification apps") {
            val blocked = getSharedPreferences("notification_inbox", MODE_PRIVATE).getStringSet("blocked_packages", emptySet()).orEmpty()
            return if (blocked.isEmpty()) "No notification apps are blocked." else blocked.sorted().joinToString("\n")
        }

        if (normalized in setOf("pause notification capture", "stop notification capture", "నోటిఫికేషన్ క్యాప్చర్ ఆపు")) {
            getSharedPreferences("notification_inbox", MODE_PRIVATE).edit().putBoolean("capture_enabled", false).apply()
            return if (isTelugu()) "Notification capture pause చేశాను." else "Notification capture paused. Existing local history is unchanged."
        }
        if (normalized in setOf("resume notification capture", "start notification capture", "నోటిఫికేషన్ క్యాప్చర్ ప్రారంభించు")) {
            getSharedPreferences("notification_inbox", MODE_PRIVATE).edit().putBoolean("capture_enabled", true).apply()
            return if (isTelugu()) "Notification capture మళ్లీ ప్రారంభించాను." else "Notification capture resumed."
        }
        if (normalized in setOf("clear notification history", "delete notification history", "నోటిఫికేషన్ చరిత్ర తొలగించు")) {
            val p = getSharedPreferences("notification_inbox", MODE_PRIVATE)
            // Clear only notification records. Keep the user's capture, privacy and app-block settings.
            val editor = p.edit()
                .remove("latest_package")
                .remove("latest_title")
                .remove("latest_text")
                .remove("latest_time")
                .remove("history_count")
            for (index in 0 until 30) {
                editor.remove("history_${index}_package")
                    .remove("history_${index}_title")
                    .remove("history_${index}_text")
                    .remove("history_${index}_time")
            }
            editor.apply()
            NotificationReplyBridge.clearAll()
            return if (isTelugu()) "Local notification history తొలగించాను. Privacy, blocked apps, capture settings అలాగే ఉన్నాయి." else "Local notification history cleared. Privacy, blocked-app and capture settings were kept."
        }
        if (normalized in setOf("show notification history", "list notifications", "notification history", "నోటిఫికేషన్ చరిత్ర చూపించు")) {
            val p = getSharedPreferences("notification_inbox", MODE_PRIVATE)
            val count = p.getInt("history_count", 0).coerceIn(0, 30)
            if (count == 0) return if (isTelugu()) "Notification history ఖాళీగా ఉంది." else "Notification history is empty."
            return (0 until count).joinToString("\n") { index ->
                val title = p.getString("history_${index}_title", "").orEmpty()
                val body = p.getString("history_${index}_text", "").orEmpty()
                val time = p.getLong("history_${index}_time", 0L)
                val stamp = java.text.DateFormat.getDateTimeInstance().format(java.util.Date(time))
                "${index + 1}. $title: $body · $stamp"
            }
        }

        if (normalized in setOf("show notifications", "read notifications", "read notifications aloud", "notifications chupinchu", "నోటిఫికేషన్లు చూపించు", "నోటిఫికేషన్లు చదువు")) {
            val p = getSharedPreferences("notification_inbox", MODE_PRIVATE)
            val title = p.getString("latest_title", "").orEmpty()
            val body = p.getString("latest_text", "").orEmpty()
            if (title.isBlank() && body.isBlank()) return if (isTelugu()) "ఇటీవలి నోటిఫికేషన్ లేదు లేదా Notification Access enable చేయలేదు." else "No recent notification captured, or Notification Access is not enabled."
            return "$title: $body"
        }

        val note = Regex("^(remember|gurthupettuko|gurthu pettuko|gurthunchuko|గుర్తుపెట్టుకో|గుర్తుంచుకో)\\s+(.+)$", RegexOption.IGNORE_CASE).find(text)
        if (note != null) {
            val old = prefs.getString("notes", "").orEmpty()
            prefs.edit().putString("notes", (old + "\n" + note.groupValues[2]).trim()).apply()
            return if (isTelugu()) "ఈ ఫోన్‌లో భద్రపరిచాను." else "Saved on this phone."
        }

        if (normalized in setOf("show memories", "memories chupinchu", "జ్ఞాపకాలు చూపించు", "నా జ్ఞాపకాలు చూపించు")) {
            val notes = prefs.getString("notes", "").orEmpty()
            val recent = memory.recent(40).filter { it.role == "user" && it.text.lowercase(Locale.ROOT) !in setOf("show memories", "memories chupinchu", "జ్ఞాపకాలు చూపించు", "నా జ్ఞాపకాలు చూపించు") }.takeLast(12).joinToString("\n") { "• ${it.text}" }
            val combined = listOf(notes, recent).filter { it.isNotBlank() }.joinToString("\n")
            return if (combined.isBlank()) {
                if (isTelugu()) "ఇంకా సంభాషణలు లేవు." else "No saved conversations yet."
            } else combined
        }

        if (normalized in setOf("clear memories", "clear memory", "జ్ఞాపకాలు తొలగించు", "జ్ఞాపకాలు చెరిపేయి")) {
            prefs.edit().remove("notes").apply()
            memory.clear()
            return if (isTelugu()) "ఈ పరికరంలోని జ్ఞాపకాలు, సంభాషణ చరిత్ర తొలగించాను." else "Local memories and conversation history cleared."
        }

        val recallPhrases = listOf("search memory", "what did we discuss", "what we discussed", "remember when", "last time", "previous discussion", "manam appudu", "manam em matladam", "appudu discuss", "gurthunda", "gurthu unda", "మనం ఏం మాట్లాడాం", "అప్పుడు మాట్లాడిన", "గుర్తుందా", "పాత సంభాషణ")
        if (recallPhrases.any { normalized.contains(it) }) {
            val queryText = text.replace(Regex("(?i)search memory|what did we discuss( about)?|what we discussed( about)?|manam appudu|manam em matladam|appudu discuss|gurthunda|gurthu unda"), "")
                .replace(Regex("మనం ఏం మాట్లాడాం|అప్పుడు మాట్లాడిన|గుర్తుందా|పాత సంభాషణ"), "").trim()
            val matches = memory.search(queryText, 10)
            return if (matches.isEmpty()) {
                if (isTelugu()) "ఆ విషయం గురించి పాత సంభాషణలో సరిపడ సమాచారం దొరకలేదు. ఇంకొంచెం వివరంగా చెప్పగలవా?" else "I couldn't find a matching earlier discussion in local memory. Can you give me another detail?"
            } else {
                val heading = if (isTelugu()) "మన పాత సంభాషణలో దొరికినవి:" else "I found these earlier messages:"
                heading + "\n" + matches.joinToString("\n") { "• ${it.text}" }
            }
        }

        return if (isTelugu())
            "నీ మాటను ఈ పరికరంలో భద్రపరిచాను. పాత విషయాన్ని గుర్తు చేసుకోవాలంటే దాని topic చెప్పు. విస్తృతమైన సహజ సంభాషణ కోసం ఇంకా local language model జోడించాలి."
        else
            "I've kept this message in local conversation history. Mention a topic whenever you want to revisit it. A full natural-language offline model still needs to be added."
    }

    private fun renderConversation() {
        val messages = memory.recent(80)
        val lines = messages.joinToString("\n\n") { message ->
            val who = if (message.role == "user") "YOU" else "ANJI"
            "$who  ·  ${message.text}"
        }
        output.text = lines.ifBlank { if (isTelugu()) "ఇక్కడ మన సంభాషణ కనిపిస్తుంది." else "Your conversation will appear here." }
        conversationList.removeAllViews()
        if (messages.isEmpty()) {
            conversationList.addView(makeText(
                if (isTelugu()) "నమస్కారం! ఏ విషయం నుంచైనా మొదలుపెట్టు. మన సంభాషణలు ఈ ఫోన్‌లోనే ఉంటాయి." else "Hello. Start anywhere — your conversation history stays on this device.",
                14f, Color.rgb(165, 174, 192)
            ).apply { setPadding(dp(6), dp(18), dp(6), dp(18)) })
        } else {
            messages.forEach { message ->
                val isUser = message.role == "user"
                val row = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = if (isUser) Gravity.END else Gravity.START
                    setPadding(0, dp(4), 0, dp(4))
                }
                val bubble = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    background = GradientDrawable().apply {
                        setColor(if (isUser) Color.rgb(211, 164, 91) else Color.rgb(39, 45, 61))
                        cornerRadius = dp(17).toFloat()
                    }
                    setPadding(dp(13), dp(9), dp(13), dp(10))
                }
                bubble.addView(makeText(if (isUser) "YOU" else "ANJI", 10f,
                    if (isUser) Color.rgb(45, 36, 23) else Color.rgb(255, 196, 105), true))
                bubble.addView(makeText(message.text, 14f,
                    if (isUser) Color.rgb(25, 25, 28) else Color.rgb(238, 241, 248)))
                val bubbleWidth = minOf(dp(300), resources.displayMetrics.widthPixels - dp(96))
                row.addView(bubble, LinearLayout.LayoutParams(bubbleWidth, -2).apply {
                    if (isUser) leftMargin = dp(38) else rightMargin = dp(38)
                })
                conversationList.addView(row, LinearLayout.LayoutParams(-1, -2))
            }
        }
        memoryCount.text = "${memory.count()} saved messages · on this device"
        conversationScroll.post { conversationScroll.fullScroll(View.FOCUS_DOWN) }
    }

    private fun handle(text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        val clearRequest = clean.lowercase(Locale.ROOT) in setOf("clear memories", "clear memory", "జ్ఞాపకాలు తొలగించు", "జ్ఞాపకాలు చెరిపేయి")
        if (clearRequest) {
            prefs.edit().remove("notes").apply()
            memory.clear()
            val reply = if (isTelugu()) "ఈ పరికరంలోని జ్ఞాపకాలు, సంభాషణ చరిత్ర తొలగించాను." else "Local memories and conversation history cleared."
            renderConversation()
            output.text = reply
            speakOffline(reply)
            return
        }
        val deviceAction = DeviceActionRouter.create(this, clean)
        if (deviceAction != null) {
            saveMessage("user", clean)
            val reply = deviceAction.reply
            saveMessage("assistant", reply)
            renderConversation()
            status.text = "Opening requested phone action…"
            try {
                if (deviceAction.intent.action == Intent.ACTION_PICK &&
                    deviceAction.intent.data == android.provider.ContactsContract.CommonDataKinds.Phone.CONTENT_URI) {
                    startActivityForResult(deviceAction.intent, 45)
                } else {
                    startActivity(deviceAction.intent)
                }
            } catch (_: Exception) {
                status.text = "This action is not supported by an installed app."
            }
            return
        }
        saveMessage("user", clean)
        if (isMemoryRecallRequest(clean) && semanticEmbedder != null) {
            val query = memoryRecallQuery(clean)
            val embedder = semanticEmbedder
            val modelId = semanticModelId
            renderConversation()
            status.text = "Searching local semantic memory…"
            activityScope.launch {
                val matches = withContext(Dispatchers.IO) {
                    val semantic = try {
                        if (query.isBlank()) emptyList() else memory.semanticSearch(embedder!!.embedQuery(query), modelId, 12)
                    } catch (_: Throwable) { emptyList() }
                    val lexical = memory.search(query, 12)
                    (semantic + lexical).distinctBy { it.id }.filter { it.text != clean }.take(12)
                }
                val reply = if (matches.isEmpty()) {
                    if (isTelugu()) "ఆ విషయం గురించి semantic memoryలో సరిపడ సమాచారం దొరకలేదు." else "I couldn't find a matching earlier discussion in semantic memory."
                } else {
                    (if (isTelugu()) "మన పాత సంభాషణలో దొరికినవి:" else "I found these earlier messages:") +
                        "\\n" + matches.joinToString("\\n") { "• ${it.text}" }
                }
                saveMessage("assistant", reply)
                renderConversation()
                speakOffline(reply)
            }
            return
        }
        val conversation = ConversationPolicy.reply(clean, previousConversationIntent)
        if (conversation != null) {
            previousConversationIntent = conversation.intent
            saveMessage("assistant", conversation.text)
            renderConversation()
            speakOffline(conversation.text)
            return
        }
        // A new, unrelated turn ends the previous short conversational thread.
        // This prevents a stale playful/supportive intent from hijacking a later "inka cheppu".
        previousConversationIntent = null
        if (localBrain.state == LocalBrain.State.READY && !isBuiltInCommand(clean)) {
            renderConversation()
            status.text = "Generating privately on this device…"
            val recentContext = memory.recent(14).dropLast(1)
                .map { "${it.role.uppercase(Locale.ROOT)}: ${it.text}" }
            activityScope.launch {
                // Query expansion is optional and strictly local to the imported LiteRT model.
                // If it fails, the original query still receives the existing offline lexical search.
                val recallQueries = try {
                    localBrain.expandMemoryQuery(clean)
                } catch (_: Throwable) {
                    listOf(clean)
                }
                val lexicalMemory = recallQueries.flatMap { memory.search(it, 8) }
                val semanticMemory = try {
                    val embedder = semanticEmbedder
                    if (embedder == null || semanticModelId.isBlank()) emptyList()
                    else withContext(Dispatchers.IO) {
                        memory.semanticSearch(embedder.embedQuery(clean), semanticModelId, 12)
                    }
                } catch (_: Throwable) { emptyList() }
                val relatedMemory = (semanticMemory + lexicalMemory)
                    .distinctBy { it.id }
                    .filter { it.text != clean }
                    .take(12)
                    .map { "RELATED PAST MESSAGE (${it.role}): ${it.text}" }
                val context = (recentContext + relatedMemory).distinct().takeLast(20)
                try {
                    val tools = listOf(
                        LocalAgentTool("search_memory", "Search saved local conversation memory by topic") { args ->
                            val query = args.optString("query").trim().take(240)
                            if (query.isBlank()) "Provide a topic to search."
                            else withContext(Dispatchers.IO) {
                                val semantic = try {
                                    val embedder = semanticEmbedder
                                    if (embedder == null || semanticModelId.isBlank()) emptyList()
                                    else memory.semanticSearch(embedder.embedQuery(query), semanticModelId, 8)
                                } catch (_: Throwable) { emptyList() }
                                val lexical = memory.search(query, 8)
                                (semantic + lexical).distinctBy { it.id }.take(8)
                                    .joinToString("\n") { it.text }
                                    .ifBlank { "No matching local memory was found." }
                            }
                        },
                        LocalAgentTool("get_local_time", "Read the current local date and time") {
                            LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))
                        },
                        LocalAgentTool("search_files", "Search names in the folder the user explicitly selected; read-only") { args ->
                            withContext(Dispatchers.IO) {
                                describeLocalFiles(args.optString("query").trim().take(120))
                            }
                        },
                        LocalAgentTool("read_selected_text_file", "Read an exact TXT, MD, CSV, JSON, XML or LOG filename in the selected SAF folder; read-only and limited to 64 KB") { args ->
                            withContext(Dispatchers.IO) {
                                readSelectedTextFile(args.optString("filename").trim())
                            }
                        },
                        LocalAgentTool("recent_conversation", "Read recent local conversation messages") {
                            withContext(Dispatchers.IO) {
                                memory.recent(8).dropLast(1).joinToString("\n") { "${it.role}: ${it.text}" }
                                    .ifBlank { "No earlier conversation is available." }
                            }
                        }
                    )
                    val agentResult = LocalAgentLoop(
                        planner = { goal, agentContext, availableTools, previousResults ->
                            localBrain.planAgentStep(goal, agentContext, availableTools, previousResults)
                        },
                        tools = tools,
                        maxSteps = 8
                    ).run(clean, context)
                    val reply = if (agentResult.answer.isNotBlank()) agentResult.answer else
                        localBrain.reply(clean, context, AssistantIdentity.personaInstructions(selectedLanguage) + "\n" + AssistantModePolicy.instructions(selectedAssistantMode()))
                    saveMessage("assistant", reply)
                    status.text = "Offline AI ready · conversation saved locally"
                    renderConversation()
                    speakOffline(reply)
                } catch (t: Throwable) {
                    val fallback = if (isTelugu()) "Local AI response లో సమస్య వచ్చింది: ${t.message ?: "తెలియని లోపం"}" else "The local AI had a problem: ${t.message ?: "unknown error"}"
                    saveMessage("assistant", fallback)
                    status.text = "Offline AI error"
                    renderConversation()
                    speakOffline(fallback)
                }
            }
            return
        }
        val reply = respond(clean)
        saveMessage("assistant", reply)
        renderConversation()
        speakOffline(reply)
    }

    private fun isBuiltInCommand(text: String): Boolean {
        val value = TenglishCommandNormalizer.normalize(text).lowercase(Locale.ROOT)
        if (TenglishCommandNormalizer.isAgentControlCommand(value)) return true
        return value in setOf(
            "browse files", "open file manager", "choose files folder", "ఫైల్స్ చూపించు", "list files", "show files", "నా files చూపించు", "ఫైళ్లు చూపించు", "help", "sahayam", "సహాయం", "సహాయము", "time", "what time is it",
            "current time", "సమయం", "ఇప్పుడు సమయం ఎంత", "టైమ్ ఎంత", "date", "today",
            "today's date", "what is the date", "ఈరోజు తేదీ", "తేదీ", "ఈ రోజు తేదీ ఎంత",
            "battery", "battery status", "battery level", "బ్యాటరీ", "బ్యాటరీ స్థితి",
            "బ్యాటరీ ఎంత ఉంది", "show memories", "memories chupinchu",
            "జ్ఞాపకాలు చూపించు", "నా జ్ఞాపకాలు చూపించు",
            "show notifications", "read notifications", "read notifications aloud", "notifications chupinchu", "నోటిఫికేషన్లు చూపించు", "నోటిఫికేషన్లు చదువు",
            "notification reply status", "can i reply", "reply availability",
            "hide notification content", "notification privacy on", "show notification content", "notification privacy off",
            "list blocked notification apps", "నోటిఫికేషన్ వివరాలు దాచు", "నోటిఫికేషన్ వివరాలు చూపించు",
            "show notification history", "list notifications", "notification history",
            "clear notification history", "delete notification history",
            "pause notification capture", "stop notification capture",
            "resume notification capture", "start notification capture",
            "నోటిఫికేషన్ చరిత్ర చూపించు", "నోటిఫికేషన్ చరిత్ర తొలగించు",
            "నోటిఫికేషన్ క్యాప్చర్ ఆపు", "నోటిఫికేషన్ క్యాప్చర్ ప్రారంభించు",
            "enable notification access", "notification access", "నోటిఫికేషన్ యాక్సెస్",
            "show reminders", "list reminders", "నా reminders చూపించు", "రిమైండర్లు చూపించు", "import semantic model", "semantic memory model", "import embeddings"
        ) || Regex("^(?:cancel|delete|remove) reminder\\s+#?\\d+$", RegexOption.IGNORE_CASE).matches(text.trim()) || Regex("^(?:reply notification with|reply to notification)\\s+.+$", RegexOption.IGNORE_CASE).matches(text.trim()) || Regex("^(?:block|unblock) notification app\\s+[A-Za-z0-9_.]+$", RegexOption.IGNORE_CASE).matches(text.trim()) || (Regex("^(?:remind me in|set reminder in)\\s+\\d+\\s+(?:minutes?|mins?|hours?|hrs?)\\s+(?:to\\s+)?.+$", RegexOption.IGNORE_CASE).matches(text.trim()) || Regex("^\\d+\\s*(?:నిమిషాల్లో|నిమిషాలకు|గంటల్లో|గంటలకు|nimishallo|nimishalaki|gantallo|gantalaki)\\s*.+$", RegexOption.IGNORE_CASE).matches(text.trim())) || Regex("^(?:remind me )?every\\s+(?:\\d+\\s*)?(?:minutes?|mins?|hours?|hrs?|days?|weeks?)\\s+(?:to\\s+)?.+$", RegexOption.IGNORE_CASE).matches(text.trim()) || value in setOf("show notifications", "read notifications", "notifications chupinchu", "నోటిఫికేషన్లు చూపించు", "enable notification access", "notification access", "నోటిఫికేషన్ యాక్సెస్", "show notification history", "list notifications", "notification history", "clear notification history", "delete notification history", "pause notification capture", "stop notification capture", "resume notification capture", "start notification capture", "నోటిఫికేషన్ చరిత్ర చూపించు", "నోటిఫికేషన్ చరిత్ర తొలగించు", "నోటిఫికేషన్ క్యాప్చర్ ఆపు", "నోటిఫికేషన్ క్యాప్చర్ ప్రారంభించు") || Regex("^(remember|gurthupettuko|gurthu pettuko|gurthunchuko|గుర్తుపెట్టుకో|గుర్తుంచుకో)\\s+.+$", RegexOption.IGNORE_CASE).matches(text.trim()) ||
            listOf("search memory", "what did we discuss", "what we discussed", "remember when", "last time", "previous discussion", "manam appudu", "manam em matladam", "appudu discuss", "gurthunda", "gurthu unda", "మనం ఏం మాట్లాడాం", "అప్పుడు మాట్లాడిన", "గుర్తుందా", "పాత సంభాషణ").any { value.contains(it) } || Regex("^(?:search files|find file|find files)\\s+.+$", RegexOption.IGNORE_CASE).matches(text.trim())
    }

    private fun chooseSemanticModelFolder() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        }
        startActivityForResult(intent, 48)
    }

    private fun createSemanticEmbedder(directory: File): SemanticTextEmbedder {
        val model = File(directory, "model.tflite")
        val sentencePiece = File(directory, "sentencepiece.bpe.model")
        return if (sentencePiece.isFile) SentencePieceLiteTextEmbedder(model, sentencePiece)
        else LiteTextEmbedder(model, File(directory, "vocab.txt"))
    }

    private fun importSemanticModel(folderUri: android.net.Uri) {
        status.text = "Importing local semantic embedding model…"
        activityScope.launch {
            try {
                val target = withContext(Dispatchers.IO) {
                    val folder = DocumentFile.fromTreeUri(this@MainActivity, folderUri)
                        ?: throw IllegalArgumentException("Selected model folder cannot be opened.")
                    val files = folder.listFiles().filter { it.isFile }
                    val model = files.firstOrNull { it.name.equals("model.tflite", true) }
                        ?: throw IllegalArgumentException("Folder must contain model.tflite.")
                    val sentencePiece = files.firstOrNull { it.name.equals("sentencepiece.bpe.model", true) }
                    val vocab = files.firstOrNull { it.name.equals("vocab.txt", true) }
                    require(sentencePiece != null || vocab != null) {
                        "Folder must contain sentencepiece.bpe.model (multilingual E5) or vocab.txt (WordPiece)."
                    }
                    val destination = File(filesDir, "semantic-model")
                    ModelDirectoryInstaller.install(destination, populate = { staging ->
                        fun copy(source: DocumentFile) {
                            val name = source.name ?: throw IllegalArgumentException("A model file has no name.")
                            contentResolver.openInputStream(source.uri).use { input ->
                                requireNotNull(input) { "Cannot read $name." }
                                FileOutputStream(File(staging, name)).use { output -> input.copyTo(output, 64 * 1024) }
                            }
                        }
                        copy(model)
                        copy(sentencePiece ?: vocab!!)
                    }, validate = { staging ->
                        createSemanticEmbedder(staging).use {
                            val vector = it.embed("Mitra local semantic memory validation")
                            require(vector.isNotEmpty() && vector.size <= 16384 &&
                                vector.all { value -> value.isFinite() }) {
                                "The selected embedding model did not return a valid finite vector."
                            }
                        }
                    })
                    destination
                }
                val loaded = withContext(Dispatchers.IO) {
                    createSemanticEmbedder(target).also { it.embed("Mitra local semantic memory validation") }
                }
                semanticEmbedder?.close()
                semanticEmbedder = loaded
                val tokenizerFile = File(target, "sentencepiece.bpe.model").takeIf { it.isFile }
                    ?: File(target, "vocab.txt")
                semanticModelId = "semantic-v2:" + File(target, "model.tflite").length() + ":" +
                    tokenizerFile.length() + ":" + File(target, "model.tflite").lastModified()
                status.text = "Local semantic memory model ready. Indexing existing conversations…"
                backfillSemanticMemory()
            } catch (t: Throwable) {
                status.text = "Semantic model import failed: " + (t.message ?: t.javaClass.simpleName)
            }
        }
    }

    private fun chooseLocalBrainFolder() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivityForResult(intent, 43)
    }

    private fun importLocalBrainModel(folderUri: android.net.Uri) {
        status.text = "Copying local AI model into private app storage…"
        activityScope.launch {
            try {
                val modelDirectory = withContext(Dispatchers.IO) {
                    val folder = DocumentFile.fromTreeUri(this@MainActivity, folderUri)
                        ?: throw IllegalArgumentException("Selected folder cannot be opened")
                    val model = folder.listFiles().firstOrNull {
                        it.isFile && it.name?.endsWith(".litertlm", true) == true
                    } ?: throw IllegalArgumentException("Folder must contain a .litertlm model file")
                    val target = File(filesDir, "local-brain").apply { mkdirs() }
                    val destination = File(target, model.name ?: "assistant.litertlm")
                    contentResolver.openInputStream(model.uri).use { input ->
                        requireNotNull(input) { "Cannot read selected model file" }
                        FileOutputStream(destination).use { output -> input.copyTo(output, 64 * 1024) }
                    }
                    target
                }
                status.text = "Loading offline AI model…"
                localBrain.initialize(modelDirectory)
                status.text = "Offline AI ready · model loaded locally"
            } catch (t: Throwable) {
                status.text = "AI model not loaded: ${t.message ?: t.javaClass.simpleName}"
            }
        }
    }

    private fun speakOffline(text: String) {
        if (selectedAssistantMode() == AssistantMode.SILENT) {
            status.text = "Silent mode · text reply only"
            return
        }
        if (sherpaTts.isReady) {
            activityScope.launch {
                setOrbMode(OrbMode.SPEAKING)
                try {
                    withContext(Dispatchers.IO) { sherpaTts.speak(text) { level -> runOnUiThread { voiceOrb?.setInputLevel(level) } } }
                } catch (t: Throwable) {
                    status.text = "Sherpa TTS failed: ${t.message ?: "unknown error"}. Trying installed Android offline voice."
                    speakWithAndroidOfflineVoice(text)
                } finally {
                    setOrbMode(if (wakeWordActive) OrbMode.LISTENING else OrbMode.IDLE)
                }
            }
            return
        }
        speakWithAndroidOfflineVoice(text)
    }

    private fun speakWithAndroidOfflineVoice(text: String) {
        val engine = tts ?: return
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) { setOrbMode(OrbMode.SPEAKING) }
            override fun onDone(utteranceId: String?) { setOrbMode(if (wakeWordActive) OrbMode.LISTENING else OrbMode.IDLE) }
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) { setOrbMode(OrbMode.IDLE) }
        })
        val wantedLanguage = if (isTelugu()) "te" else "en"
        engine.setLanguage(Locale.forLanguageTag(selectedLanguage))
        val voice: Voice? = engine.voices?.firstOrNull { it.locale.language == wantedLanguage && !it.isNetworkConnectionRequired }
        if (voice == null) {
            status.text = if (isTelugu()) "ఆఫ్‌లైన్ తెలుగు వాయిస్ లేదు; text mode active. Import a compatible Sherpa VITS voice folder to enable local neural TTS." else "Offline voice unavailable; text mode active. Import a compatible Sherpa VITS voice folder for local neural TTS."
            return
        }
        engine.voice = voice
        engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "assistant_reply")
    }

    private fun chooseSherpaTtsFolder() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        }
        startActivityForResult(intent, 47)
    }

    private fun importSherpaTtsModel(folderUri: android.net.Uri) {
        val requiredLanguage = if (isTelugu()) "te-IN" else "en-IN"
        if (requiredLanguage == "te-IN") {
            AlertDialog.Builder(this)
                .setTitle("Confirm Telugu VITS model")
                .setMessage("Continue only if this folder contains a Telugu Sherpa-ONNX VITS voice. If it has no Mitra language manifest, Mitra will record your confirmation. This does not verify pronunciation quality.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Confirm & import") { _, _ ->
                    importSherpaTtsModelFiles(folderUri, requiredLanguage, declareTelugu = true)
                }
                .show()
        } else {
            importSherpaTtsModelFiles(folderUri, requiredLanguage, declareTelugu = false)
        }
    }

    private fun importSherpaTtsModelFiles(
        folderUri: android.net.Uri,
        requiredLanguage: String,
        declareTelugu: Boolean
    ) {
        status.text = "Importing offline speech-output model…"
        Thread {
            try {
                val folder = DocumentFile.fromTreeUri(this, folderUri)
                    ?: throw IllegalArgumentException("Selected folder cannot be opened")
                val files = folder.listFiles().filter { it.isFile }
                val model = files.filter { it.name?.endsWith(".onnx", true) == true }
                    .maxByOrNull { it.length() }
                    ?: throw IllegalArgumentException("Folder must contain a VITS .onnx model.")
                val tokens = files.firstOrNull { it.name.equals("tokens.txt", true) }
                    ?: throw IllegalArgumentException("Folder must contain tokens.txt.")
                val lexicon = files.firstOrNull { it.name.equals("lexicon.txt", true) }
                val metadata = files.firstOrNull { it.name.equals("mitra-tts.properties", true) }
                val attributionFiles = files.filter { file ->
                    file.name.equals("LICENSE", true) ||
                        file.name.equals("ATTRIBUTION", true) ||
                        file.name.equals("voice.json", true)
                }
                val target = File(filesDir, "speech-models/tts-vits")
                ModelDirectoryInstaller.install(
                    target,
                    populate = { staging ->
                        fun copy(source: DocumentFile) {
                            val name = source.name ?: throw IllegalArgumentException("A model file has no name.")
                            contentResolver.openInputStream(source.uri).use { input ->
                                requireNotNull(input) { "Cannot read $name" }
                                FileOutputStream(File(staging, name)).use { output -> input.copyTo(output, 64 * 1024) }
                            }
                        }
                        copy(model)
                        copy(tokens)
                        lexicon?.let { copy(it) }
                        metadata?.let { copy(it) }
                        if (declareTelugu) {
                            SherpaTtsImportMetadata.ensureTeluguDeclaration(staging, userConfirmed = true)
                        }
                        attributionFiles.forEach { copy(it) }
                    },
                    validate = { staging ->
                        SherpaOfflineTts().use { validator ->
                            validator.initialize(staging, requiredLanguage)
                        }
                    }
                )
                // Native model initialization can be expensive; keep it off the UI thread.
                sherpaTts.initialize(target, requiredLanguage)
                runOnUiThread {
                    status.text = "Sherpa offline TTS model loaded locally for $requiredLanguage."
                }
            } catch (t: Throwable) {
                runOnUiThread { status.text = "TTS import failed: ${t.message ?: t.javaClass.simpleName}" }
            }
        }.start()
    }

    private fun showVoiceDisclosure() {
        android.app.AlertDialog.Builder(this)
            .setTitle("Voice input privacy")
            .setMessage("Voice starts only after you tap Continue. If you import a Sherpa model, transcription runs inside this app on this phone; otherwise the app requests Android's on-device speech service. The app does not save raw audio. Android/OEM speech service privacy terms may apply to the fallback. You can use typed chat without microphone permission.")
            .setNegativeButton("Cancel", null)
            .setNeutralButton("Import Sherpa model") { _, _ -> chooseSherpaModelFolder() }
            .setPositiveButton("Continue") { _, _ -> startListening() }
            .show()
    }

    private fun chooseSherpaModelFolder() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivityForResult(intent, 42)
    }

    private fun importSherpaModel(folderUri: android.net.Uri) {
        status.text = "Importing offline model into private app storage…"
        Thread {
            try {
                val folder = DocumentFile.fromTreeUri(this, folderUri)
                    ?: throw IllegalArgumentException("Selected folder cannot be opened")
                val files = folder.listFiles().filter { it.isFile }
                fun choose(prefix: String): DocumentFile = files
                    .filter { it.name?.lowercase(Locale.ROOT)?.contains(prefix) == true && it.name?.endsWith(".onnx", true) == true }
                    .sortedBy { if (it.name?.contains("int8", true) == true) 0 else 1 }
                    .firstOrNull() ?: throw IllegalArgumentException("Missing $prefix ONNX file")
                val encoder = choose("encoder")
                val decoder = choose("decoder")
                val tokens = files.firstOrNull { it.name?.endsWith("tokens.txt", true) == true }
                    ?: throw IllegalArgumentException("Missing tokens.txt")
                val target = File(filesDir, "speech-models/whisper-multilingual")
                ModelDirectoryInstaller.install(
                    target,
                    populate = { staging ->
                        fun copy(source: DocumentFile, name: String) {
                            val inputStream = contentResolver.openInputStream(source.uri)
                                ?: throw IllegalStateException("Cannot read ${source.name}")
                            inputStream.use { input ->
                                FileOutputStream(File(staging, name)).use { output -> input.copyTo(output, 64 * 1024) }
                            }
                        }
                        copy(encoder, "encoder.onnx")
                        copy(decoder, "decoder.onnx")
                        copy(tokens, "tokens.txt")
                    },
                    validate = { staging ->
                        SherpaOfflineAsr(this).use { validator ->
                            require(validator.initialize("en-IN")) {
                                "The selected ASR model is not a valid multilingual Telugu/English Whisper model."
                            }
                        }
                    }
                )
                runOnUiThread {
                    status.text = "Sherpa multilingual model imported. Voice now uses fully local ASR."
                    continuePendingHandsFreeStart()
                }
            } catch (error: LinkageError) {
                // Native Sherpa/JNI load failures are Errors, not Exceptions.
                // Keep the previous installed model intact and report the failure in-app.
                runOnUiThread {
                    status.text = "Offline speech engine unavailable: ${error.message ?: error.javaClass.simpleName}. Check the app build/device ABI and try again."
                }
            } catch (error: Exception) {
                runOnUiThread {
                    status.text = "Model import failed: ${error.message ?: "check selected folder"}"
                }
            }
        }.start()
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 42 && resultCode == RESULT_OK) {
            data?.data?.let { importSherpaModel(it) }
        }
        if (requestCode == 43 && resultCode == RESULT_OK) {
            data?.data?.let { importLocalBrainModel(it) }
        }
        if (requestCode == 44 && resultCode == RESULT_OK) {
            data?.data?.let { importWakeWordModel(it) }
        }
        if (requestCode == 48 && resultCode == RESULT_OK) {
            data?.data?.let { uri ->
                try { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Exception) { }
                importSemanticModel(uri)
            }
        }
        if (requestCode == 47 && resultCode == RESULT_OK) {
            data?.data?.let { uri ->
                try { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Exception) { }
                importSherpaTtsModel(uri)
            }
        }
        if (requestCode == 46 && resultCode == RESULT_OK) {
            val treeUri = data?.data
            if (treeUri != null) {
                try {
                    contentResolver.takePersistableUriPermission(treeUri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    prefs.edit().putString("file_tree_uri", treeUri.toString()).apply()
                    status.text = "Folder access saved locally. Say 'list files' or 'search files <name>'."
                } catch (t: Exception) {
                    status.text = "Folder access could not be saved: ${t.message ?: "permission error"}"
                }
            }
        }
        if (requestCode == 45 && resultCode == RESULT_OK) {
            val contactUri = data?.data
            if (contactUri == null) {
                status.text = "No contact selected."
            } else {
                val projection = arrayOf(android.provider.ContactsContract.CommonDataKinds.Phone.NUMBER)
                contentResolver.query(contactUri, projection, null, null, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val number = cursor.getString(0)?.trim().orEmpty()
                        if (number.isNotBlank()) {
                            val dial = Intent(Intent.ACTION_DIAL, android.net.Uri.fromParts("tel", number, null))
                            try {
                                startActivity(dial)
                                status.text = "Dialer opened. Review the number and place the call yourself."
                            } catch (_: Exception) {
                                status.text = "No dialer app is available."
                            }
                        } else status.text = "Selected contact has no phone number."
                    } else status.text = "Could not read the selected contact."
                } ?: run { status.text = "Could not access the selected contact." }
            }
        }
    }

    private fun chooseWakeWordFolder() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivityForResult(intent, 44)
    }

    private fun importWakeWordModel(folderUri: android.net.Uri) {
        status.text = "Importing offline Hey Mitra wake-word model…"
        Thread {
            try {
                val folder = DocumentFile.fromTreeUri(this, folderUri)
                    ?: throw IllegalArgumentException("Selected folder cannot be opened")
                val files = folder.listFiles().filter { it.isFile }
                fun find(name: String): DocumentFile = files.firstOrNull {
                    it.name.equals(name, ignoreCase = true)
                } ?: throw IllegalArgumentException("Missing $name")
                val required = listOf(
                    "encoder-epoch-12-avg-2-chunk-16-left-64.onnx",
                    "decoder-epoch-12-avg-2-chunk-16-left-64.onnx",
                    "joiner-epoch-12-avg-2-chunk-16-left-64.onnx",
                    "tokens.txt",
                    "keywords.txt"
                )
                val target = File(filesDir, "wake-word/english-kws")
                ModelDirectoryInstaller.install(
                    target,
                    populate = { staging ->
                        required.forEach { name ->
                            val source = find(name)
                            contentResolver.openInputStream(source.uri).use { input ->
                                requireNotNull(input) { "Cannot read $name" }
                                FileOutputStream(File(staging, name)).use { output -> input.copyTo(output, 64 * 1024) }
                            }
                        }
                    },
                    validate = { staging ->
                        require(required.all { File(staging, it).isFile && File(staging, it).length() > 0L }) {
                            "The selected wake-word model files are incomplete."
                        }
                        require(WakeWordKeywordSupport.containsValidHeyMitraKeyword(
                            File(staging, "keywords.txt").readText(),
                            File(staging, "tokens.txt").readText()
                        )) {
                            "This model is not configured for Hey Mitra. Regenerate keywords.txt with the HEY_MITRA tag and import it again."
                        }
                    }
                )
                runOnUiThread {
                    wakeWordDetector?.close()
                    wakeWordDetector = SherpaWakeWordDetector(target)
                    val imported = wakeWordDetector?.isModelInstalled == true
                    status.text = if (imported)
                        "Wake-word model imported. Continuing hands-free setup…"
                    else "Wake-word model import incomplete."
                    if (imported) continuePendingHandsFreeStart()
                }
            } catch (t: Throwable) {
                runOnUiThread { status.text = "Wake-word model import failed: ${t.message ?: "check selected folder"}" }
            }
        }.start()
    }

    private fun showHandsFreeDisclosure(button: Button) {
        val preferences = getSharedPreferences("wake_word", MODE_PRIVATE)
        if (wakeWordActive || preferences.getBoolean("active", false) ||
            preferences.getBoolean("permissions_explained", false)) {
            toggleWakeWord(button)
            return
        }
        AlertDialog.Builder(this)
            .setTitle("Set up Hey Mitra")
            .setMessage(
                "Hands-free mode needs microphone access to hear the wake phrase, notifications to show its ongoing listening status, and phone-state access to pause the microphone during cellular calls. " +
                    "These permissions are requested by Android one at a time. Wake-word, speech and AI model files must also be imported separately. " +
                    "Notification reading is a separate optional feature and can be enabled later in Android Settings."
            )
            .setNegativeButton("Not now", null)
            .setPositiveButton("Continue") { _, _ ->
                preferences.edit().putBoolean("permissions_explained", true).apply()
                toggleWakeWord(button)
            }
            .show()
    }

    private fun continuePendingHandsFreeStart() {
        if (!pendingHandsFreeStart) return
        pendingHandsFreeStart = false
        wakeButton?.let { toggleWakeWord(it) }
    }

    private fun toggleWakeWord(button: Button) {
        val wakePrefs = getSharedPreferences("wake_word", MODE_PRIVATE)
        if (wakeWordActive || wakePrefs.getBoolean("active", false)) {
            stopService(Intent(this, WakeWordForegroundService::class.java).setAction(WakeWordForegroundService.ACTION_STOP))
            wakeWordActive = false
            voiceOrb?.setMode(OrbMode.IDLE)
            wakePrefs.edit().putBoolean("active", false).apply()
            button.text = "Wake: Off"
            status.text = "Wake-word listening stopped."
            return
        }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 43)
            status.text = "Allow microphone permission to start Hey Mitra hands-free listening."
            return
        }
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 42)
            status.text = "Allow notifications so Android can show microphone-listening status and wake alerts. Then tap Wake again."
            return
        }
        if (checkSelfPermission(Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.READ_PHONE_STATE), 44)
            status.text = "Allow phone-state access so Hey Mitra can pause its microphone during cellular calls."
            return
        }
        val detector = SherpaWakeWordDetector(File(filesDir, "wake-word/english-kws"))
        if (!detector.isModelInstalled) {
            pendingHandsFreeStart = true
            chooseWakeWordFolder()
            return
        }
        detector.close()
        if (!sherpaAsr.isModelInstalled) {
            pendingHandsFreeStart = true
            status.text = "Import the offline multilingual ASR model to finish hands-free setup."
            chooseSherpaModelFolder()
            return
        }
        try {
            val serviceIntent = Intent(this, WakeWordForegroundService::class.java)
                .setAction(WakeWordForegroundService.ACTION_START)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(serviceIntent)
            else startService(serviceIntent)
            wakeWordActive = true
            wakePrefs.edit().putBoolean("active", true).apply()
            button.text = "Hands-free: On"
            status.text = "Hands-free active: wake word → command → local response → spoken reply. No notification tap required."
        } catch (error: Exception) {
            wakeWordActive = false
            button.text = "Hands-free: Off"
            status.text = "Could not start hands-free service: ${error.message ?: error.javaClass.simpleName}"
        }
    }

    private fun showPrivacyDialog() {
        val privacyText = """
ANJI OFFLINE ASSISTANT — PRIVACY

• Conversations and saved notes are stored in this app's private SQLite database and preferences on this device.
• The app does not request Internet access and has no account, advertising, analytics, or cloud-sync feature in this build.
• Conversation text is used to display chat history and perform local keyword-based memory search. If you import a compatible multilingual TFLite embedding model, local vector embeddings are stored in the same private database for semantic recall.
• An optional .litertlm language model can be imported from local storage; inference runs on-device through LiteRT-LM with no cloud fallback.
• Optional Sherpa-ONNX VITS speech output can be imported from local storage; installed model files are restored on the next app launch and synthesis stays on-device.
• Push-to-talk voice input is optional. Hands-free voice is separately user-started and uses the imported Sherpa-ONNX multilingual ASR model locally; raw audio is not saved or uploaded.
• Offline speech output is used only when a suitable non-network voice is installed.
• Optional sherpa-onnx hands-free voice runs locally in a microphone foreground service only after you tap Hands-free. The loop is wake word → command capture → offline ASR → local command/AI response → spoken reply → wake-word listening again. Android shows an ongoing notification with a Stop control. No wake notification tap is needed; raw audio is not saved or uploaded.
• Notification Access is optional and must be enabled by you in Android Settings. It is used to expose notification reply actions and, only after you explicitly start notification capture, keep a bounded local history of up to 30 notifications. Capture is off by default; you can hide message content, block individual apps, pause capture, or clear the local history. Replies always require an on-screen confirmation.
• Use “clear memories” to erase local notes and conversation history. Uninstalling the app also removes its private app data.
• Device backups are disabled by this app build.

No account is created, so account deletion is not applicable. This notice describes the current app build; any future network, account, or third-party feature must be disclosed before release.
        """.trimIndent()
        android.app.AlertDialog.Builder(this)
            .setTitle("Privacy & data")
            .setMessage(privacyText)
            .setPositiveButton("Close", null)
            .show()
    }

    private fun startListening() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 41); return
        }
        // Prefer the bundled-in-app Sherpa runtime when the user has imported its model.
        // Otherwise retain Android's offline recognizer as a zero-download fallback.
        if (sherpaAsr.isModelInstalled) {
            startSherpaListening()
            return
        }
        if (Build.VERSION.SDK_INT < 33) {
            status.text = "On-device speech API requires Android 13+. Typed chat remains available."; return
        }
        if (!SpeechRecognizer.isOnDeviceRecognitionAvailable(this)) {
            status.text = "No on-device speech service. Cloud fallback is disabled."; return
        }
        recognizer?.destroy()
        recognizer = SpeechRecognizer.createOnDeviceSpeechRecognizer(this).also { speech ->
            speech.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) { status.text = "Listening locally…"; setOrbMode(OrbMode.LISTENING) }
                override fun onBeginningOfSpeech() { setOrbMode(OrbMode.LISTENING) }
                override fun onRmsChanged(rmsdB: Float) {
                    voiceOrb?.setInputLevel((rmsdB + 2f).coerceIn(0f, 14f) / 65f)
                }
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() { status.text = "Processing on device…"; setOrbMode(OrbMode.PROCESSING) }
                override fun onError(error: Int) { status.text = "Offline speech error $error. Check installed $selectedLanguage model."; setOrbMode(if (wakeWordActive) OrbMode.LISTENING else OrbMode.IDLE) }
                override fun onResults(results: Bundle?) {
                    val phrase = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                    if (phrase.isNullOrBlank()) { status.text = "No speech recognized."; setOrbMode(if (wakeWordActive) OrbMode.LISTENING else OrbMode.IDLE) }
                    else { status.text = "Recognized locally."; setOrbMode(OrbMode.PROCESSING); handle(phrase) }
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


    /**
     * Captures microphone PCM locally and transcribes it with the imported Sherpa model.
     * Recording is user-triggered, bounded to 15 seconds, and stops after a short silence.
     */
    private fun startSherpaListening() {
        if (sherpaRecording) return
        sherpaRecording = true
        status.text = "Preparing offline Telugu/English model…"
        Thread {
            var recorder: AudioRecord? = null
            try {
                if (!sherpaAsr.initialize(selectedLanguage)) {
                    runOnUiThread { status.text = "Sherpa model files are incomplete; use Android offline voice or import a valid model." }
                    return@Thread
                }
                val rate = 16000
                val minBytes = AudioRecord.getMinBufferSize(
                    rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT
                )
                if (minBytes <= 0) throw IllegalStateException("Microphone buffer is unavailable")
                recorder = AudioRecord(
                    MediaRecorder.AudioSource.MIC,
                    rate,
                    AudioFormat.CHANNEL_IN_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    maxOf(minBytes, rate * 2)
                )
                if (recorder.state != AudioRecord.STATE_INITIALIZED) {
                    throw IllegalStateException("Could not initialize microphone")
                }
                val audio = ArrayList<Float>(rate * 8)
                val buffer = ShortArray(2048)
                var voiced = false
                var silenceSamples = 0
                var capturedSamples = 0
                runOnUiThread { status.text = "Listening offline… speak now (max 15 seconds)."; voiceOrb?.setMode(OrbMode.LISTENING) }
                recorder.startRecording()
                while (capturedSamples < rate * 15 && sherpaRecording) {
                    val count = recorder.read(buffer, 0, buffer.size)
                    if (count <= 0) continue
                    var energy = 0.0
                    for (i in 0 until count) {
                        val sample = buffer[i] / 32768.0f
                        audio.add(sample)
                        energy += sample * sample
                    }
                    capturedSamples += count
                    val rms = kotlin.math.sqrt(energy / count).toFloat()
                    runOnUiThread { voiceOrb?.setInputLevel(rms) }
                    if (rms > 0.012f) {
                        voiced = true
                        silenceSamples = 0
                    } else if (voiced) {
                        silenceSamples += count
                    }
                    if (voiced && silenceSamples >= rate * 1.2) break
                }
                recorder.stop()
                if (!sherpaRecording) return@Thread
                if (!voiced || audio.isEmpty()) {
                    runOnUiThread { status.text = "No speech detected. Tap Voice and try again." }
                    return@Thread
                }
                runOnUiThread { status.text = "Transcribing on this phone…"; voiceOrb?.setMode(OrbMode.PROCESSING) }
                val transcript = sherpaAsr.transcribe(audio.toFloatArray(), rate)
                runOnUiThread {
                    if (transcript.isBlank()) status.text = "No words recognized. Try speaking clearly."
                    else {
                        status.text = "Recognized with Sherpa-ONNX offline."
                        handle(transcript)
                    }
                }
            } catch (error: Exception) {
                runOnUiThread { status.text = "Offline recognition failed: ${error.message ?: "unknown error"}" }
            } finally {
                try { recorder?.release() } catch (_: Exception) {}
                sherpaRecording = false
                runOnUiThread { voiceOrb?.setMode(if (wakeWordActive) OrbMode.LISTENING else OrbMode.IDLE) }
            }
        }.start()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        when (requestCode) {
            41 -> {
                if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) startListening()
                else status.text = "Microphone permission denied. Voice input remains off."
            }
            42, 43, 44 -> {
                if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
                    wakeButton?.let { toggleWakeWord(it) }
                } else {
                    status.text = when (requestCode) {
                        43 -> "Microphone permission denied. Hey Mitra hands-free listening was not started."
                        44 -> "Phone-state permission denied. Hands-free mode was not started because call-aware microphone pausing cannot be guaranteed."
                        else -> "Notification permission denied. Enable notifications before starting hands-free listening."
                    }
                }
            }
            52 -> {
                status.text = if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
                    "Notifications enabled. Repeat your reminder command; it has not been saved yet."
                } else {
                    "Notification permission denied. No reminder was saved. Enable Mitra notifications in Android Settings, then repeat the reminder command."
                }
            }
        }
    }

    override fun onInit(result: Int) {
        if (!::status.isInitialized) return
        status.text = if (result == TextToSpeech.SUCCESS) "Local speech output ready when an offline voice is installed." else "TTS unavailable; text chat is ready."
    }

    /**
     * Restore optional user-installed inference models after process/activity recreation.
     * Model weights remain in app-private storage; this never downloads or contacts a service.
     */
    private fun restoreInstalledModels() {
        activityScope.launch {
            val messages = mutableListOf<String>()
            try {
                withContext(Dispatchers.IO) {
                    val brainDirectory = File(filesDir, "local-brain")
                    if (brainDirectory.isDirectory && brainDirectory.listFiles()?.any {
                            it.isFile && it.extension.equals("litertlm", true)
                        } == true
                    ) {
                        localBrain.initialize(brainDirectory)
                    }
                    val semanticDirectory = File(filesDir, "semantic-model")
                    val semanticModel = File(semanticDirectory, "model.tflite")
                    val semanticTokenizerPresent = File(semanticDirectory, "sentencepiece.bpe.model").isFile ||
                        File(semanticDirectory, "vocab.txt").isFile
                    if (semanticModel.isFile && semanticTokenizerPresent) {
                        val restored = createSemanticEmbedder(semanticDirectory)
                        restored.embed("Mitra semantic memory restore check")
                        semanticEmbedder?.close()
                        semanticEmbedder = restored
                        val tokenizerFile = File(semanticDirectory, "sentencepiece.bpe.model").takeIf { it.isFile }
                            ?: File(semanticDirectory, "vocab.txt")
                        semanticModelId = "semantic-v2:" + semanticModel.length() + ":" +
                            tokenizerFile.length() + ":" + semanticModel.lastModified()
                    }
                    val ttsDirectory = File(filesDir, "speech-models/tts-vits")
                    if (ttsDirectory.isDirectory && ttsDirectory.listFiles()?.any {
                            it.isFile && it.extension.equals("onnx", true)
                        } == true
                    ) {
                        sherpaTts.initialize(ttsDirectory, if (isTelugu()) "te-IN" else "en-IN")
                    }
                }
                if (localBrain.state == LocalBrain.State.READY) messages.add("Offline AI model restored")
                if (semanticEmbedder != null) {
                    messages.add("Semantic memory model restored")
                    backfillSemanticMemory()
                }
                if (sherpaTts.isReady) messages.add("Offline neural TTS restored")
            } catch (t: Throwable) {
                messages.add("A saved local model could not be restored: ${t.message ?: t.javaClass.simpleName}")
            }
            if (messages.isNotEmpty() && ::status.isInitialized) {
                status.text = messages.joinToString(" · ")
            }
        }
    }


    /**
     * First-run setup hub. Android grants dangerous permissions individually; special
     * notification access and SAF folder grants must be completed in their own system UI.
     * No broad storage permission is requested.
     */
    private fun showGuidedSetup() {
        val choices = arrayOf(
            "Start hands-free setup (microphone, notifications, phone-state, wake + ASR models)",
            "Enable notification reading and quick replies (optional)",
            "Choose a files folder (optional, read-only)",
            "Import offline AI model (optional)",
            "Import offline speech-output voice (optional)",
            "Import multilingual semantic memory model (optional)"
        )
        AlertDialog.Builder(this)
            .setTitle("Mitra · Guided setup")
            .setMessage(
                "Complete the setup steps you want. Android will ask for permissions separately. " +
                    "Hands-free mode needs microphone, notification and phone-state permissions plus compatible wake-word and speech models. " +
                    "Notification reading is a separate optional Settings access. File access is limited to the folder you choose. " +
                    "AI and TTS models are optional and stay on this device. You can return here any time."
            )
            .setItems(choices) { dialog, which ->
                dialog.dismiss()
                when (which) {
                    0 -> wakeButton?.let { toggleWakeWord(it) }
                    1 -> {
                        if (!BuildConfig.NOTIFICATION_ACCESS_ENABLED) {
                            status.text = "Notification access is unavailable in this sideload-safe build."
                        } else {
                            try {
                                startActivity(Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                            } catch (_: Exception) {
                                status.text = "Android notification access settings are unavailable on this device."
                            }
                        }
                    }
                    2 -> browseLocalFiles()
                    3 -> chooseLocalBrainFolder()
                    4 -> chooseSherpaTtsFolder()
                    5 -> chooseSemanticModelFolder()
                }
            }
            .setNegativeButton("Not now", null)
            .show()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        selectedLanguage = prefs.getString("language", "en-IN") ?: "en-IN"
        memory = ConversationMemory(this)
        AgentTaskStore(this).use { it.recoverInterruptedTasks() }
        tts = TextToSpeech(this, this)

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(15, 17, 25))
            setPadding(dp(18), dp(24), dp(18), dp(14))
        }
        val header = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(4), dp(4), dp(4), dp(14)) }
        header.addView(makeText("MITRA", 13f, Color.rgb(255, 196, 105), true))
        header.addView(makeText("Offline Assistant", 27f, Color.WHITE, true))
        header.addView(makeText("Your private conversations, remembered locally.", 13f, Color.rgb(167, 174, 190)))
        root.addView(header)

        voiceOrb = VoiceOrbView().apply {
            contentDescription = "Mitra golden voice orb. Animates while listening and speaking."
            setMode(if (wakeWordActive) OrbMode.LISTENING else OrbMode.IDLE)
        }
        root.addView(voiceOrb, LinearLayout.LayoutParams(-1, dp(220)).apply {
            bottomMargin = dp(8)
        })

        val statusCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; background = panel()
            setPadding(dp(14), dp(11), dp(14), dp(11))
        }
        status = makeText("Starting local services…", 12f, Color.rgb(180, 190, 207)).apply { id = R.id.assistant_status }
        memoryCount = makeText("0 saved messages · on this device", 12f, Color.rgb(255, 196, 105), true)
        statusCard.addView(status); statusCard.addView(memoryCount)
        root.addView(statusCard, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(12) })

        val languageRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val english = makeButton("English", R.id.english_button, selectedLanguage.startsWith("en"))
        val telugu = makeButton("తెలుగు", R.id.telugu_button, selectedLanguage.startsWith("te"))
        english.setOnClickListener { selectedLanguage = "en-IN"; prefs.edit().putString("language", selectedLanguage).apply(); styleLanguageButton(english, true); styleLanguageButton(telugu, false); status.text = "Language: English (India)" }
        telugu.setOnClickListener { selectedLanguage = "te-IN"; prefs.edit().putString("language", selectedLanguage).apply(); styleLanguageButton(english, false); styleLanguageButton(telugu, true); status.text = "భాష: తెలుగు (భారతదేశం)" }
        languageRow.addView(english, LinearLayout.LayoutParams(0, -2, 1f).apply { rightMargin = dp(6) })
        languageRow.addView(telugu, LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = dp(6) })
        root.addView(languageRow)

        val chatCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; background = panel()
            setPadding(dp(14), dp(14), dp(14), dp(10))
        }
        chatCard.addView(makeText("CONVERSATION", 11f, Color.rgb(255, 196, 105), true))
        output = makeText("", 15f, Color.rgb(231, 235, 244)).apply { id = R.id.command_output }
        output.setLineSpacing(dp(4).toFloat(), 1f)
        conversationList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        conversationScroll = ScrollView(this).apply { isFillViewport = false; addView(conversationList) }
        chatCard.addView(conversationScroll, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = dp(8) })
        output.visibility = View.GONE
        chatCard.addView(output)
        root.addView(chatCard, LinearLayout.LayoutParams(-1, 0, 1f).apply { topMargin = dp(12); bottomMargin = dp(12) })

        input = EditText(this).apply {
            id = R.id.command_input; hint = "Message in Telugu, English or Tenglish…"
            textSize = 15f; setTextColor(Color.WHITE); setHintTextColor(Color.rgb(130, 139, 158))
            setPadding(dp(14), dp(12), dp(14), dp(12)); background = panel()
        }
        root.addView(input, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) })
        val actionRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val run = makeButton("Send", R.id.run_command, true)
        run.setOnClickListener { val value = input.text.toString(); input.setText(""); handle(value) }
        val listen = makeButton("🎙  Voice", R.id.listen_button)
        listen.setOnClickListener { showVoiceDisclosure() }
        val history = makeButton("Memory", null)
        history.setOnClickListener {
            input.setText("show memories")
            handle("show memories")
        }
        val aiModel = makeButton("AI Model", null)
        aiModel.setOnClickListener { chooseLocalBrainFolder() }
        actionRow.addView(run, LinearLayout.LayoutParams(0, -2, 1.1f).apply { rightMargin = dp(3) })
        actionRow.addView(listen, LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = dp(3); rightMargin = dp(3) })
        actionRow.addView(history, LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = dp(3); rightMargin = dp(3) })
        actionRow.addView(aiModel, LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = dp(3) })
        root.addView(actionRow)
        val wakeRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val wake = makeButton(if (getSharedPreferences("wake_word", MODE_PRIVATE).getBoolean("active", false)) "Hands-free: On" else "Hands-free: Off")
        wakeButton = wake
        wake.setOnClickListener { showHandsFreeDisclosure(wake) }
        val ttsModelButton = makeButton("TTS Model")
        ttsModelButton.setOnClickListener { chooseSherpaTtsFolder() }
        wakeRow.addView(wake, LinearLayout.LayoutParams(0, -2, 1f).apply { rightMargin = dp(4) })
        wakeRow.addView(ttsModelButton, LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = dp(4) })
        root.addView(wakeRow, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6) })
        val mode = AssistantMode.fromStored(prefs.getString("assistant_mode", null))
        val modeControl = makeButton("Mode: ${mode.label}")
        modeButton = modeControl
        modeControl.setOnClickListener { showAssistantModeDialog() }
        root.addView(modeControl, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6) })
        val setup = makeButton("Setup & permissions")
        setup.tag = "mitra_setup_button"
        setup.contentDescription = "Open Mitra guided setup"
        setup.setOnClickListener { showGuidedSetup() }
        root.addView(setup, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(4) })
        val privacy = makeText("Privacy & data controls", 12f, Color.rgb(177, 187, 207)).apply {
            id = R.id.privacy_button
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(12), dp(8), dp(6))
            contentDescription = "Open privacy and data controls"
            setOnClickListener { showPrivacyDialog() }
        }
        root.addView(privacy)
        status.text = if (isTelugu()) "భాష: తెలుగు · Local memory active" else "Language: English · Local memory active"
        renderConversation()
        window.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        root.setOnApplyWindowInsetsListener { view, insets ->
            view.setPadding(dp(18), dp(24) + insets.systemWindowInsetTop, dp(18), dp(14) + insets.systemWindowInsetBottom)
            insets
        }
        setContentView(root)
        root.requestApplyInsets()
        restoreInstalledModels()
        val setupPrefs = getSharedPreferences("mitra_setup", MODE_PRIVATE)
        if (!setupPrefs.getBoolean("first_run_hub_shown", false) &&
            intent?.action != WakeWordForegroundService.ACTION_WAKE_DETECTED) {
            setupPrefs.edit().putBoolean("first_run_hub_shown", true).apply()
            window.decorView.post { if (!isFinishing) showGuidedSetup() }
        }
        when (intent?.action) {
            WakeWordForegroundService.ACTION_WAKE_DETECTED -> {
                status.text = "Hey Mitra detected. Listening for your command…"
                startListening()
            }
            WakeWordForegroundService.ACTION_OPEN_UI -> {
                status.text = "Hands-free is active. Mitra continues listening in the background."
            }
        }
    }

    override fun onResume() {
        super.onResume()
        wakeWordActive = getSharedPreferences("wake_word", MODE_PRIVATE).getBoolean("active", false)
        wakeButton?.text = if (wakeWordActive) "Hands-free: On" else "Hands-free: Off"
        modeButton?.text = "Mode: ${AssistantMode.fromStored(prefs.getString("assistant_mode", null)).label}"
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        when (intent.action) {
            WakeWordForegroundService.ACTION_WAKE_DETECTED -> {
                status.text = "Hey Mitra detected. Listening for your command…"
                startListening()
            }
            WakeWordForegroundService.ACTION_OPEN_UI -> {
                status.text = "Hands-free is active. Mitra continues listening in the background."
            }
        }
    }

    override fun onPause() {
        super.onPause()
    }

    override fun onDestroy() {
        sherpaRecording = false
        wakeWordDetector?.close()
        wakeWordDetector = null
        recognizer?.destroy()
        try { sherpaAsr.close() } catch (_: Exception) {}
        try { sherpaTts.close() } catch (_: Exception) {}
        tts?.stop()
        tts?.shutdown()
        if (::memory.isInitialized) memory.close()
        activityScope.cancel()
        localBrain.close()
        semanticEmbedder?.close()
        semanticEmbedder = null
        super.onDestroy()
    }
}
