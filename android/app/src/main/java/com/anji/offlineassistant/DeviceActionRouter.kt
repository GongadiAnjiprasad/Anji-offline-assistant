package com.anji.offlineassistant

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.provider.Settings
import java.util.Locale

/** Offline Android actions. Calls open in the dialer and SMS opens the composer; nothing is sent automatically. */
object DeviceActionRouter {
    data class Action(val reply: String, val intent: Intent)

    fun create(context: Context, raw: String): Action? {
        // Run the shared deterministic alias layer before routing so Tenglish aliases
        // reach the same guarded Android intents as their English equivalents.
        val text = TenglishCommandNormalizer.normalize(raw).trim()
        val lower = text.lowercase(Locale.ROOT)
        when {
            lower in setOf("open settings", "settings open", "settings తెరువు", "సెట్టింగ్స్ తెరువు") ->
                return Action("Opening Android Settings.", Intent(Settings.ACTION_SETTINGS))
            lower in setOf("open wifi settings", "wifi settings", "wi-fi settings", "wifi open chey", "వైఫై సెట్టింగ్స్") ->
                return Action("Opening Wi-Fi settings.", Intent(Settings.ACTION_WIFI_SETTINGS))
            lower in setOf("open bluetooth settings", "bluetooth settings", "bluetooth open chey", "బ్లూటూత్ సెట్టింగ్స్") ->
                return Action("Opening Bluetooth settings.", Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
            lower in setOf("open display settings", "display settings", "డిస్ప్లే సెట్టింగ్స్") ->
                return Action("Opening display settings.", Intent(Settings.ACTION_DISPLAY_SETTINGS))
            lower in setOf("open battery settings", "battery settings", "బ్యాటరీ సెట్టింగ్స్") ->
                return Action("Opening battery settings.", Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS))
        }

        val contactCall = Regex("^(?:call|dial|phone|కాల్)\\s+(?:to\\s+)?([A-Za-z][A-Za-z .'-]{0,39})$", RegexOption.IGNORE_CASE).find(text)
        if (contactCall != null) {
            val contactName = contactCall.groupValues[1].trim()
            val picker = Intent(context, ContactCallPickerActivity::class.java)
                .putExtra(ContactCallPickerActivity.EXTRA_CONTACT_NAME, contactName)
            return Action("Choose $contactName from your contacts. I will open the dialer for your review; no call is placed automatically.", picker)
        }

        val dial = Regex("^(?:call|dial|phone|కాల్)\\s+([+0-9][0-9 -]{4,20})$", RegexOption.IGNORE_CASE).find(text)
        if (dial != null) {
            val number = dial.groupValues[1].replace(" ", "").replace("-", "")
            return Action("Opening the dialer with " + number + ". Review and place the call yourself.",
                Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number, null)))
        }

        // Named-contact SMS requires an explicit separator so contact names and message
        // text are not guessed from ambiguous speech.
        val contactMessage = Regex(
            "^(?:sms|text|message|మెసేజ్)\\s+(.+?)\\s+(?:saying|that|:)\\s+(.+)$",
            RegexOption.IGNORE_CASE
        ).find(text)
        if (contactMessage != null) {
            val contactName = contactMessage.groupValues[1].trim()
            val body = contactMessage.groupValues[2].trim()
            if (contactName.isNotBlank() && body.isNotBlank()) {
                val picker = Intent(context, ContactMessagePickerActivity::class.java)
                    .putExtra(ContactMessagePickerActivity.EXTRA_MESSAGE_BODY, body)
                return Action(
                    "Choose $contactName from your contacts. I will open the SMS composer with your message for review; nothing is sent automatically.",
                    picker
                )
            }
        }

        val message = Regex("^(?:sms|text|message|మెసేజ్)\\s+([+0-9][0-9 -]{4,20})(?:\\s+(.+))?$", RegexOption.IGNORE_CASE).find(text)
        if (message != null) {
            val number = message.groupValues[1].replace(" ", "").replace("-", "")
            val body = message.groupValues.getOrNull(2).orEmpty()
            val intent = Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", number, null)).apply {
                if (body.isNotBlank()) putExtra("sms_body", body)
            }
            return Action("Opening your SMS app. Review the message and tap Send yourself.", intent)
        }

        val timer = Regex("^(?:set )?timer(?: for)?\\s+(\\d{1,5})\\s*(seconds?|secs?|minutes?|mins?|hours?|hrs?)$", RegexOption.IGNORE_CASE).find(text)
        if (timer != null) {
            val amount = timer.groupValues[1].toIntOrNull() ?: return null
            val unit = timer.groupValues[2].lowercase(Locale.ROOT)
            val multiplier = when {
                unit.startsWith("h") -> 3600
                unit.startsWith("m") -> 60
                else -> 1
            }
            val seconds = amount.toLong() * multiplier
            if (seconds !in 1L..86_400L) return null
            val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
                putExtra(AlarmClock.EXTRA_LENGTH, seconds.toInt())
                putExtra(AlarmClock.EXTRA_MESSAGE, "Anji Assistant")
                putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            }
            return Action("Opening Clock to review the timer.", intent)
        }

        val alarm = Regex("^(?:set )?alarm(?: for)?\\s+(\\d{1,2})(?::(\\d{2}))?(?:\\s+(am|pm))?$", RegexOption.IGNORE_CASE).find(text)
        if (alarm != null) {
            var hour = alarm.groupValues[1].toIntOrNull() ?: return null
            val minute = alarm.groupValues[2].ifBlank { "0" }.toIntOrNull() ?: return null
            val meridiem = alarm.groupValues[3].lowercase(Locale.ROOT)
            if (minute !in 0..59 || hour !in 0..23) return null
            if (meridiem.isNotBlank()) {
                if (hour !in 1..12) return null
                hour = (hour % 12) + if (meridiem == "pm") 12 else 0
            }
            val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
                putExtra(AlarmClock.EXTRA_HOUR, hour)
                putExtra(AlarmClock.EXTRA_MINUTES, minute)
                putExtra(AlarmClock.EXTRA_MESSAGE, "Anji Assistant")
                putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            }
            return Action("Opening Clock to review the alarm.", intent)
        }

        val open = Regex("^(?:open|launch|start)\\s+(.+)$", RegexOption.IGNORE_CASE).find(text)
        if (open != null) {
            val requested = open.groupValues[1].trim()
            if (requested.isBlank()) return null
            val pm = context.packageManager
            val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val matches = pm.queryIntentActivities(launcher, 0)
            // Never guess from a partial label: "open music" must not launch an
            // arbitrary app whose label happens to contain that word.
            val match = matches.firstOrNull {
                it.loadLabel(pm).toString().trim().equals(requested, ignoreCase = true) ||
                    it.activityInfo.packageName.equals(requested, ignoreCase = true)
            }
            val launchIntent = match?.let { pm.getLaunchIntentForPackage(it.activityInfo.packageName) }
                ?: pm.getLaunchIntentForPackage(requested)
            if (launchIntent != null) {
                launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                return Action("Opening " + (match?.loadLabel(pm) ?: requested) + ".", launchIntent)
            }
            return Action("I couldn't match an installed app named '" + requested + "' exactly. Please say its full app name; I won't guess.",
                Intent(Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS))
        }
        return null
    }
}
