package com.anji.offlineassistant

import android.content.Context
import android.content.Intent
import java.text.DateFormat
import java.util.Date
import java.util.Locale

/** Local memory and opt-in notification commands for the Android hands-free voice path. */
internal object HandsFreeLocalCommands {
    fun handle(
        context: Context,
        raw: String,
        language: String,
        memory: ConversationMemory?,
        onOnlineDisabled: (() -> Unit)? = null
    ): String? {
        val text = raw.trim()
        val normalized = TenglishCommandNormalizer.normalize(text).lowercase(Locale.ROOT)
        val telugu = language.startsWith("te")
        val prefs = context.getSharedPreferences("local_assistant", Context.MODE_PRIVATE)

        if (GuidedSetupCommands.matches(text)) {
            val intent = Intent(context, MainActivity::class.java)
                .setAction(MainActivity.ACTION_OPEN_GUIDED_SETUP)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            return try {
                context.startActivity(intent)
                if (telugu) "Guided setup తెరిచాను. అవసరమైన permissions మాత్రమే enable చేయండి." else "Opening guided setup. Nothing is sent online."
            } catch (_: Exception) {
                if (telugu) "Guided setup తెరవలేకపోయాను." else "Could not open guided setup."
            }
        }

        if (OnlineAiCommands.isSettings(text)) {
            if (!BuildConfig.ONLINE_ENABLED) {
                return if (telugu) "ఈ build offline only. Online variant lo AI settings availability ఉంటుంది." else "This build is offline only. The online variant provides AI settings."
            }
            val intent = Intent(context, MainActivity::class.java)
                .setAction(MainActivity.ACTION_OPEN_ONLINE_SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            return try {
                context.startActivity(intent)
                if (telugu) "Online AI settings తెస్తున్నాను. Enable చేసే ముందు என்ன send అవుతుందో review చెయ్యి." else "Opening online AI settings. Nothing is sent until you enable it."
            } catch (_: Exception) {
                if (telugu) "Online AI settings తెరవలేకపోయాను." else "Could not open online AI settings."
            }
        }
        if (OnlineAiCommands.isDisable(text)) {
            if (BuildConfig.ONLINE_ENABLED) {
                OnlineSettingsStore(context).disable()
                try { onOnlineDisabled?.invoke() } catch (_: Exception) { }
            }
            return if (telugu) "Online AI ఆపేశాను. Replies local ga stay అవుతాయి." else "Online AI disabled. Replies stay on this device."
        }

        val note = Regex(
            "^(?:remember|gurthupettuko|gurthu pettuko|gurthunchuko|గుర్తుపెట్టుకో|గుర్తుంచుకో)\\s+(.+)$",
            RegexOption.IGNORE_CASE
        ).find(text)
        if (note != null) {
            val previous = prefs.getString("notes", "").orEmpty()
            val value = note.groupValues[1].trim().take(500)
            if (value.isBlank()) return "Tell me what you want me to remember."
            prefs.edit().putString("notes", (previous + "\\n" + value).trim()).apply()
            return if (telugu) "ఈ ఫోన్‌లో భద్రపరిచాను." else "Saved on this phone."
        }

        if (normalized in setOf("show memories", "memories chupinchu", "జ్ఞాపకాలు చూపించు", "నా జ్ఞాపకాలు చూపించు")) {
            val notes = prefs.getString("notes", "").orEmpty()
            val recent = memory?.recent(40).orEmpty()
                .filter { it.role == "user" && it.text.lowercase(Locale.ROOT) !in setOf("show memories", "memories chupinchu", "జ్ఞాపకాలు చూపించు", "నా జ్ఞాపకాలు చూపించు") }
                .takeLast(12).joinToString(". ") { it.text }
            val combined = listOf(notes, recent).filter { it.isNotBlank() }.joinToString(". ")
            return if (combined.isBlank()) "No saved conversations yet." else combined
        }

        if (normalized in setOf("clear memories", "clear memory", "జ్ఞాపకాలు తొలగించు", "జ్ఞాపకాలు చెరిపేయి")) {
            prefs.edit().remove("notes").apply()
            memory?.clear()
            return if (telugu) "ఈ పరికరంలోని జ్ఞాపకాలు, సంభాషణ చరిత్ర తొలగించాను." else "Local memories and conversation history cleared."
        }

        val search = Regex("^(?:search memory|find memory)\\s+(.+)$", RegexOption.IGNORE_CASE).find(text)
            ?: Regex("^what did we discuss about\\s+(.+)$", RegexOption.IGNORE_CASE).find(text)
        if (search != null) {
            val query = search.groupValues[1].trim()
            if (query.isBlank()) return "Tell me what topic to search for."
            val matches = memory?.search(query, 8).orEmpty()
            return if (matches.isEmpty()) {
                if (telugu) "ఆ విషయం గురించి పాత సంభాషణ దొరకలేదు." else "I couldn't find an earlier conversation about that."
            } else matches.joinToString(". ") { "${it.role}: ${it.text}" }
        }

        val inbox = context.getSharedPreferences("notification_inbox", Context.MODE_PRIVATE)
        if (normalized == "notification reply status") {
            val replyTarget = NotificationReplyBridge.target
            if (replyTarget != null) {
                val source = replyTarget.title.ifBlank { replyTarget.packageName }
                return "A reply-capable notification is available from $source."
            }
            val title = inbox.getString("latest_title", "").orEmpty()
            val body = inbox.getString("latest_text", "").orEmpty()
            return if (title.isBlank() && body.isBlank()) "No recent notification was captured."
            else "A recent notification is available from $title."
        }

        if (normalized in setOf("show notifications", "read notifications", "read notifications aloud", "notifications chupinchu", "నోటిఫికేషన్లు చూపించు", "నోటిఫికేషన్లు చదువు")) {
            val title = inbox.getString("latest_title", "").orEmpty()
            val body = if (inbox.getBoolean("hide_content", false)) "" else inbox.getString("latest_text", "").orEmpty()
            if (title.isBlank() && body.isBlank())
                return if (telugu) "ఇటీవలి నోటిఫికేషన్ లేదు లేదా message content privacy వల్ల దాచబడింది." else "No recent notification is available, or its content is hidden by your privacy setting."
            return listOf(title, body).filter { it.isNotBlank() }.joinToString(": ")
        }

        if (normalized in setOf("show notification history", "list notifications", "notification history", "నోటిఫికేషన్ చరిత్ర చూపించు")) {
            val count = inbox.getInt("history_count", 0).coerceIn(0, 30)
            if (count == 0) return if (telugu) "Notification history ఖాళీగా ఉంది." else "Notification history is empty."
            return (0 until count).joinToString(". ") { index ->
                val title = inbox.getString("history_${index}_title", "").orEmpty()
                val body = if (inbox.getBoolean("hide_content", false)) "" else inbox.getString("history_${index}_text", "").orEmpty()
                val time = inbox.getLong("history_${index}_time", 0L)
                val stamp = DateFormat.getDateTimeInstance().format(Date(time))
                listOf("${index + 1}. $title", body, stamp).filter { it.isNotBlank() }.joinToString(": ")
            }
        }

        if (normalized in setOf("hide notification content", "notification privacy on", "నోటిఫికేషన్ వివరాలు దాచు")) {
            val editor = inbox.edit().putBoolean("hide_content", true).putString("latest_text", "")
            val count = inbox.getInt("history_count", 0).coerceIn(0, 30)
            for (index in 0 until count) editor.putString("history_${index}_text", "")
            editor.apply()
            return if (telugu) "Notification message content దాచాను." else "Notification message content is now hidden."
        }
        if (normalized in setOf("show notification content", "notification privacy off", "నోటిఫికేషన్ వివరాలు చూపించు")) {
            inbox.edit().putBoolean("hide_content", false).apply()
            return if (telugu) "కొత్త notifications message content capture అవుతుంది." else "Notification content capture is enabled for future notifications."
        }
        if (normalized in setOf("pause notification capture", "stop notification capture", "నోటిఫికేషన్ క్యాప్చర్ ఆపు")) {
            inbox.edit().putBoolean("capture_enabled", false).apply()
            return "Notification capture paused. Existing history is unchanged."
        }
        if (normalized in setOf("resume notification capture", "start notification capture", "నోటిఫికేషన్ క్యాప్చర్ ప్రారంభించు")) {
            inbox.edit().putBoolean("capture_enabled", true).apply()
            return "Notification capture resumed."
        }
        if (normalized in setOf("clear notification history", "delete notification history", "నోటిఫికేషన్ చరిత్ర తొలగించు")) {
            val editor = inbox.edit().remove("latest_package").remove("latest_title")
                .remove("latest_text").remove("latest_time").remove("history_count")
            for (index in 0 until 30) {
                editor.remove("history_${index}_package").remove("history_${index}_title")
                    .remove("history_${index}_text").remove("history_${index}_time")
            }
            editor.apply()
            NotificationReplyBridge.clearAll()
            return "Local notification history cleared. Privacy and capture settings were kept."
        }
        return null
    }
}
