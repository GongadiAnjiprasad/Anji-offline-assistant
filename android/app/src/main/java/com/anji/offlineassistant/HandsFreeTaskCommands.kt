package com.anji.offlineassistant

import android.content.Context
import java.text.DateFormat
import java.util.Date
import java.util.Locale

/**
 * Deterministic command path shared by the hands-free service.
 * It deliberately mirrors the approval gate used by typed chat: planning never executes.
 */
internal object HandsFreeTaskCommands {
    fun handle(context: Context, raw: String, language: String): String? {
        val text = raw.trim()
        val normalized = TenglishCommandNormalizer.normalize(text).lowercase(Locale.ROOT)
        val telugu = language.startsWith("te")

        val planSequence = Regex("^agent plan sequence\\s+(.+)$", RegexOption.IGNORE_CASE).find(normalized)
        if (planSequence != null) {
            val request = TenglishCommandNormalizer.normalize(
                Regex("^agent\\s+plan\\s+sequence\\s+", RegexOption.IGNORE_CASE).replace(text, "")
            )
            val plans = AgentTaskPlanner.planSequence(request)
                ?: return "I couldn't safely parse that workflow. Use 2–10 supported steps separated by 'then' or semicolons."
            return try {
                AgentTaskStore(context).use { tasks ->
                    val ids = tasks.enqueueSequence(plans)
                    val list = ids.joinToString(",") { "#$it" }
                    "Queued workflow steps $list for approval. Approve all with 'agent approve sequence $list', then run 'agent run sequence $list'."
                }
            } catch (t: Throwable) {
                "I couldn't queue the complete workflow: ${t.message ?: "error"}"
            }
        }

        if (normalized.startsWith("agent plan ")) {
            val request = TenglishCommandNormalizer.normalize(
                Regex("^agent\\s+plan\\s+", RegexOption.IGNORE_CASE).replace(text, "")
            )
            val plan = AgentTaskPlanner.plan(request)
                ?: return if (telugu)
                    "ఈ agent reminders, apps, timers మరియు alarms support చేస్తుంది. Task వివరాలు మళ్లీ చెప్పండి."
                else "I can plan reminders, app launches, timers and alarms. Please check the task details."
            return try {
                AgentTaskStore(context).use { tasks ->
                    val id = tasks.enqueue(plan.title, plan.action, AgentTaskPlanner.encode(plan))
                    if (telugu) "Task #$id approval కోసం queue చేశాను. అమలు చేయడానికి 'agent approve #$id' తర్వాత 'agent run #$id' చెప్పండి."
                    else "Queued task #$id for approval. Say 'agent approve #$id' and then 'agent run #$id' to execute it."
                }
            } catch (t: Throwable) {
                "I couldn't queue that task: ${t.message ?: "error"}"
            }
        }

        if (normalized in setOf("agent tasks", "show agent tasks", "automation tasks")) {
            return AgentTaskStore(context).use { tasks ->
                val items = tasks.list(20)
                if (items.isEmpty()) "No automation tasks queued."
                else items.joinToString(". ") { "Task #${it.id}: ${it.title}, ${it.state}" }
            }
        }

        val status = Regex("^agent status #?(\\d+)$").find(normalized)
        if (status != null) {
            val id = status.groupValues[1].toLongOrNull() ?: return "Invalid task ID."
            return AgentTaskStore(context).use { tasks ->
                val task = tasks.get(id) ?: return@use "I couldn't find task #$id."
                "Task #$id: ${task.title}. Status: ${task.state}. Attempts: ${task.attempts}/${AgentTaskStore.MAX_ATTEMPTS}." +
                    (task.lastError?.let { " Last error: $it." } ?: "")
            }
        }

        val approveSequence = Regex("^agent approve sequence\\s+(.+)$", RegexOption.IGNORE_CASE).find(normalized)
        if (approveSequence != null) {
            val tokens = approveSequence.groupValues[1].split(",", ";").map { it.trim() }
            val ids = tokens.mapNotNull { Regex("#?(\\d+)").matchEntire(it)?.groupValues?.get(1)?.toLongOrNull() }
            if (ids.size != tokens.size) return "Workflow IDs are invalid. Use: agent approve sequence #1,#2."
            return AgentTaskStore(context).use { tasks ->
                if (tasks.approveSequence(ids)) "Approved all workflow steps: " + ids.joinToString(", ") { "#$it" } + ". Say 'agent run sequence " + ids.joinToString(",") { "#$it" } + "'."
                else "Workflow approval failed. Every listed task must still be waiting for approval; no steps were approved."
            }
        }

        val approve = Regex("^agent approve #?(\\d+)$").find(normalized)
        if (approve != null) {
            val id = approve.groupValues[1].toLongOrNull() ?: return "Invalid task ID."
            return AgentTaskStore(context).use { tasks ->
                if (tasks.approve(id)) "Task #$id approved. Say 'agent run #$id' to execute it."
                else "Task #$id could not be approved. Check its status first."
            }
        }

        val cancel = Regex("^agent cancel #?(\\d+)$").find(normalized)
        if (cancel != null) {
            val id = cancel.groupValues[1].toLongOrNull() ?: return "Invalid task ID."
            return AgentTaskStore(context).use { tasks ->
                if (tasks.cancel(id)) "Cancelled task #$id."
                else "Task #$id cannot be cancelled in its current state."
            }
        }

        val retry = Regex("^agent retry #?(\\d+)$").find(normalized)
        if (retry != null) {
            val id = retry.groupValues[1].toLongOrNull() ?: return "Invalid task ID."
            return AgentTaskStore(context).use { tasks ->
                if (tasks.retry(id)) "Task #$id queued for a bounded retry. Say 'agent run #$id' to execute it."
                else "Task #$id cannot be retried. It may not be failed or may have reached the retry limit."
            }
        }

        val run = Regex("^agent run(?: #?(\\d+))?$").find(normalized)
        if (run != null || normalized in setOf("run agent task", "execute approved task")) {
            val id = run?.groupValues?.getOrNull(1)?.toLongOrNull()
            val result = (if (id != null) AutomationAgent(context).run(id) else AutomationAgent(context).runNext())
                ?: return "No approved automation task is waiting to run."
            return if (result.state == AgentTaskStore.State.SUCCEEDED)
                "Completed task #${result.id}: ${result.title}." + (result.resultMessage ?: "")
            else "Task #${result.id} failed: ${result.lastError ?: "unknown error"}."
        }


        val workflow = Regex("^agent run sequence\\s+(.+)$", RegexOption.IGNORE_CASE).find(normalized)
        if (workflow != null) {
            val tokens = workflow.groupValues[1].split(",", ";").map { it.trim() }
            val ids = tokens.mapNotNull { token ->
                Regex("#?(\\d+)").matchEntire(token)?.groupValues?.get(1)?.toLongOrNull()
            }
            if (ids.size != tokens.size) return "Workflow IDs are invalid. Use: agent run sequence #1,#2."
            val result = AutomationWorkflowRunner.run(
                ids = ids,
                loadTask = { id -> AgentTaskStore(context).use { it.get(id) } },
                execute = { id -> AutomationAgent(context).run(id) }
            )
            return when {
                result.error != null -> result.error
                else -> "Workflow completed in order: " + result.completedIds.joinToString(", ") { "#$it" } + "."
            }
        }

        val wallClock = WallClockRecurringReminder.parse(text)
        if (wallClock != null && !ReminderAccess.canPostNotifications(context)) {
            ReminderAccess.markNotificationSettingsPending(context)
            return if (telugu) "Notifications permission off ఉంది. Reminder save చేయలేదు. Mitra open చేసినప్పుడు notifications enable చేయండి; తర్వాత command మళ్లీ చెప్పండి."
            else "Notifications are disabled. I did not save the reminder. Open Mitra to enable notifications, then repeat the command."
        }
        if (wallClock != null) {
            return try {
                ReminderStore(context).use { store ->
                    val due = WallClockRecurringReminder.nextOccurrence(wallClock.minuteOfDay, System.currentTimeMillis())
                    val id = store.add(wallClock.task, due, wallClockMinute = wallClock.minuteOfDay)
                    val reminder = store.active().first { it.id == id }
                    val exact = ReminderAccess.schedule(context, reminder)
                    val message = "I'll remind you every day at ${wallClock.label}: ${wallClock.task}"
                    if (exact) message else "$message (approximate timing; Android exact-alarm access is unavailable)."
                }
            } catch (t: Throwable) { "I couldn't save that daily reminder: ${t.message ?: "error"}" }
        }

        val recurring = RecurringReminderCommand.parse(text)
        if (recurring != null && !ReminderAccess.canPostNotifications(context)) {
            ReminderAccess.markNotificationSettingsPending(context)
            return if (telugu) "Notifications permission off ఉంది. Reminder save చేయలేదు. Mitra open చేసినప్పుడు notifications enable చేయండి; తర్వాత command మళ్లీ చెప్పండి."
            else "Notifications are disabled. I did not save the reminder. Open Mitra to enable notifications, then repeat the command."
        }
        if (recurring != null) {
            return try {
                ReminderStore(context).use { store ->
                    val id = store.add(recurring.task, System.currentTimeMillis() + recurring.intervalMs, recurring.intervalMs)
                    val reminder = store.active().first { it.id == id }
                    val exact = ReminderAccess.schedule(context, reminder)
                    val base = "I'll remind you every ${recurring.label}: ${recurring.task}"
                    if (exact) base else "$base (approximate timing; Android exact-alarm access is unavailable)."
                }
            } catch (t: Throwable) { "I couldn't save that recurring reminder: ${t.message ?: "error"}" }
        }

        val reminderMatch = Regex(
            "^(?:remind me in|set reminder in)\\s+(\\d+)\\s+(minutes?|mins?|hours?|hrs?)\\s+(?:to\\s+)?(.+)$",
            RegexOption.IGNORE_CASE
        ).find(text)
            ?: Regex("^(\\d+)\\s*(నిమిషాల్లో|నిమిషాలకు|గంటల్లో|గంటలకు)\\s*(?:నాకు\\s*)?(.+)$").find(text)
            ?: Regex("^(\\d+)\\s*(nimishallo|nimishalaki|gantallo|gantalaki)\\s+(.+)$", RegexOption.IGNORE_CASE).find(text)
        if (reminderMatch != null && !ReminderAccess.canPostNotifications(context)) {
            ReminderAccess.markNotificationSettingsPending(context)
            return if (telugu) "Notifications permission off ఉంది. Reminder save చేయలేదు. Mitra open చేసినప్పుడు notifications enable చేయండి; తర్వాత command మళ్లీ చెప్పండి."
            else "Notifications are disabled. I did not save the reminder. Open Mitra to enable notifications, then repeat the command."
        }
        if (reminderMatch != null) {
            val amount = reminderMatch.groupValues[1].toLongOrNull() ?: 0L
            val unit = reminderMatch.groupValues[2].lowercase(Locale.ROOT)
            val hours = unit.startsWith("h") || unit.startsWith("గంట") || unit.startsWith("ganta")
            val task = reminderMatch.groupValues[3].trim().take(240)
            val max = if (hours) 720L else 43_200L
            if (amount !in 1..max || task.isBlank())
                return "Please set a reminder within 30 days and include what I should remind you about."
            val triggerAt = System.currentTimeMillis() + amount * (if (hours) 3_600_000L else 60_000L)
            return try {
                ReminderStore(context).use { store ->
                    val id = store.add(task, triggerAt)
                    val reminder = store.active().first { it.id == id }
                    val exact = ReminderAccess.schedule(context, reminder)
                    val base = if (telugu || unit.startsWith("నిమిష") || unit.startsWith("గంట") || unit.startsWith("nimisha") || unit.startsWith("ganta"))
                        "$amount $unit తర్వాత గుర్తు చేస్తాను: $task"
                    else "I'll remind you in $amount $unit: $task"
                    if (exact) base else "$base (approximate timing; Android exact-alarm access is unavailable)."
                }
            } catch (t: Throwable) {
                "I couldn't save that reminder: ${t.message ?: "error"}"
            }
        }

        if (normalized in setOf("show reminders", "list reminders", "నా reminders చూపించు", "రిమైండర్లు చూపించు", "reminders chupinchu", "reminders choopinchu")) {
            return ReminderStore(context).use { store ->
                val items = store.active()
                val blocked = store.blocked()
                if (items.isEmpty() && blocked.isEmpty()) "You have no active reminders."
                else {
                    val pending = items.map {
                        "Reminder #${it.id}: ${it.text}, ${DateFormat.getDateTimeInstance().format(Date(it.triggerAt))}" + when { it.wallClockMinute != null -> ", repeats daily at ${WallClockRecurringReminder.label(it.wallClockMinute)}"; it.repeatIntervalMs > 0L -> ", repeats every ${RecurringReminderCommand.labelFor(it.repeatIntervalMs)}"; else -> "" }
                    }
                    val stopped = blocked.map {
                        "Reminder #${it.id}: ${it.text}; notifications disabled, delivery stopped after ${it.deliveryAttempts} retries."
                    }
                    (pending + stopped).joinToString(". ")
                }
            }
        }

        val cancelReminder = Regex("^(?:cancel|delete|remove)\\s+reminder\\s+#?(\\d+)$", RegexOption.IGNORE_CASE).find(text)
        if (cancelReminder != null) {
            val id = cancelReminder.groupValues[1].toLongOrNull() ?: return "Invalid reminder ID."
            return ReminderStore(context).use { store ->
                val exists = store.active().any { it.id == id } || store.blocked().any { it.id == id }
                if (exists) {
                    ReminderScheduler.cancel(context, id)
                    store.delete(id)
                    "Cancelled reminder #$id."
                } else "No active reminder found with ID #$id."
            }
        }
        return null
    }
}
