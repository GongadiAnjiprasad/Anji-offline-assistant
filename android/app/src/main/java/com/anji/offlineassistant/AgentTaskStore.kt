package com.anji.offlineassistant

import android.Manifest
import android.app.NotificationManager
import android.content.ContentValues
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationManagerCompat
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import org.json.JSONObject
import java.util.Locale

/** Persistent, local-only task queue. Every task starts behind an approval gate. */
class AgentTaskStore(context: Context, databaseName: String = "automation_agent.db") :
    SQLiteOpenHelper(context, databaseName, null, 2) {

    enum class State { WAITING_APPROVAL, QUEUED, RUNNING, SUCCEEDED, FAILED, CANCELLED }

    data class Task(
        val id: Long,
        val title: String,
        val action: String,
        val payload: String,
        val state: State,
        val attempts: Int,
        val lastError: String?,
        val resultMessage: String?,
        val createdAt: Long,
        val updatedAt: Long
    )

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE agent_tasks (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, title TEXT NOT NULL, action TEXT NOT NULL, " +
                "payload TEXT NOT NULL, state TEXT NOT NULL, attempts INTEGER NOT NULL DEFAULT 0, " +
                "last_error TEXT, result_message TEXT, created_at INTEGER NOT NULL, updated_at INTEGER NOT NULL)"
        )
        db.execSQL("CREATE INDEX agent_tasks_state_created ON agent_tasks(state, created_at)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) db.execSQL("ALTER TABLE agent_tasks ADD COLUMN result_message TEXT")
    }

    fun enqueue(title: String, action: String, payload: String): Long {
        require(title.isNotBlank() && title.length <= 240)
        require(action in setOf(ACTION_CREATE_REMINDER, ACTION_OPEN_APP, ACTION_SET_TIMER, ACTION_SET_ALARM)) { "Unsupported automation action." }
        require(payload.length <= 2000)
        val now = System.currentTimeMillis()
        val values = ContentValues().apply {
            put("title", title.trim())
            put("action", action)
            put("payload", payload)
            put("state", State.WAITING_APPROVAL.name)
            put("created_at", now)
            put("updated_at", now)
        }
        return writableDatabase.insertOrThrow("agent_tasks", null, values)
    }

    /** Queue a complete workflow atomically; no partial sequence is left on failure. */
    fun enqueueSequence(plans: List<AgentTaskPlanner.Plan>): List<Long> {
        require(plans.size in 2..10) { "A workflow must contain 2 to 10 tasks." }
        val db = writableDatabase
        db.beginTransaction()
        try {
            val ids = plans.map { plan ->
                enqueue(plan.title, plan.action, AgentTaskPlanner.encode(plan))
            }
            db.setTransactionSuccessful()
            return ids
        } finally {
            db.endTransaction()
        }
    }

    fun approve(id: Long): Boolean = transition(id, State.WAITING_APPROVAL, State.QUEUED)

    /** Approve all workflow steps together, or approve none of them. */
    fun approveSequence(ids: List<Long>): Boolean {
        if (ids.size !in 2..10 || ids.any { it <= 0L } || ids.distinct().size != ids.size) return false
        val db = writableDatabase
        db.beginTransaction()
        try {
            val tasks = ids.map { id ->
                queryOne(db, "SELECT * FROM agent_tasks WHERE id=?", arrayOf(id.toString()))
                    ?: return false
            }
            if (tasks.any { it.state != State.WAITING_APPROVAL }) return false
            val now = System.currentTimeMillis()
            for (id in ids) {
                val values = ContentValues().apply {
                    put("state", State.QUEUED.name)
                    put("updated_at", now)
                }
                if (db.update("agent_tasks", values, "id=? AND state=?",
                        arrayOf(id.toString(), State.WAITING_APPROVAL.name)) != 1) return false
            }
            db.setTransactionSuccessful()
            return true
        } finally {
            db.endTransaction()
        }
    }

    fun cancel(id: Long): Boolean {
        val values = ContentValues().apply {
            put("state", State.CANCELLED.name)
            put("updated_at", System.currentTimeMillis())
        }
        return writableDatabase.update(
            "agent_tasks", values, "id=? AND state IN (?,?)",
            arrayOf(id.toString(), State.WAITING_APPROVAL.name, State.QUEUED.name)
        ) == 1
    }

    fun claimNext(): Task? = claimQueued(null)

    /** Claim one exact approved task without consuming an earlier queued task. */
    fun claim(id: Long): Task? {
        require(id > 0) { "Task ID must be positive." }
        return claimQueued(id)
    }

    private fun claimQueued(id: Long?): Task? {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val task = if (id == null) {
                queryOne(db, "SELECT * FROM agent_tasks WHERE state=? ORDER BY created_at,id LIMIT 1",
                    arrayOf(State.QUEUED.name))
            } else {
                queryOne(db, "SELECT * FROM agent_tasks WHERE id=? AND state=?",
                    arrayOf(id.toString(), State.QUEUED.name))
            } ?: return null
            val values = ContentValues().apply {
                put("state", State.RUNNING.name)
                put("attempts", task.attempts + 1)
                put("updated_at", System.currentTimeMillis())
            }
            if (db.update("agent_tasks", values, "id=? AND state=?",
                    arrayOf(task.id.toString(), State.QUEUED.name)) != 1) return null
            db.setTransactionSuccessful()
            return task.copy(state = State.RUNNING, attempts = task.attempts + 1)
        } finally {
            db.endTransaction()
        }
    }

    /** A process death must not leave a task permanently RUNNING. */
    fun recoverInterruptedTasks(): Int {
        val values = ContentValues().apply {
            put("state", State.FAILED.name)
            put("last_error", "Interrupted before completion; review before retry.")
            put("updated_at", System.currentTimeMillis())
        }
        return writableDatabase.update("agent_tasks", values, "state=?", arrayOf(State.RUNNING.name))
    }

    /** Explicit, bounded retry. Reminder creation is idempotent by task ID. */
    fun retry(id: Long): Boolean {
        val values = ContentValues().apply {
            put("state", State.QUEUED.name)
            putNull("last_error")
            putNull("result_message")
            put("updated_at", System.currentTimeMillis())
        }
        return writableDatabase.update("agent_tasks", values, "id=? AND state=? AND attempts<?",
            arrayOf(id.toString(), State.FAILED.name, MAX_ATTEMPTS.toString())) == 1
    }

    fun finish(id: Long, success: Boolean, error: String? = null, resultMessage: String? = null) {
        val values = ContentValues().apply {
            put("state", if (success) State.SUCCEEDED.name else State.FAILED.name)
            put("last_error", error?.take(500))
            put("result_message", resultMessage?.take(500))
            put("updated_at", System.currentTimeMillis())
        }
        writableDatabase.update("agent_tasks", values, "id=? AND state=?",
            arrayOf(id.toString(), State.RUNNING.name))
    }

    fun list(limit: Int = 30): List<Task> {
        val out = mutableListOf<Task>()
        readableDatabase.rawQuery(
            "SELECT * FROM agent_tasks ORDER BY id DESC LIMIT ?",
            arrayOf(limit.coerceIn(1, 100).toString())
        ).use { c -> while (c.moveToNext()) out += fromCursor(c) }
        return out
    }

    fun get(id: Long): Task? = queryOne(readableDatabase,
        "SELECT * FROM agent_tasks WHERE id=?", arrayOf(id.toString()))

    private fun transition(id: Long, from: State, to: State): Boolean {
        val values = ContentValues().apply {
            put("state", to.name)
            put("updated_at", System.currentTimeMillis())
        }
        return writableDatabase.update("agent_tasks", values, "id=? AND state=?",
            arrayOf(id.toString(), from.name)) == 1
    }

    private fun queryOne(db: SQLiteDatabase, sql: String, args: Array<String>): Task? =
        db.rawQuery(sql, args).use { c -> if (c.moveToFirst()) fromCursor(c) else null }

    private fun fromCursor(c: android.database.Cursor) = Task(
        id = c.getLong(c.getColumnIndexOrThrow("id")),
        title = c.getString(c.getColumnIndexOrThrow("title")),
        action = c.getString(c.getColumnIndexOrThrow("action")),
        payload = c.getString(c.getColumnIndexOrThrow("payload")),
        state = State.valueOf(c.getString(c.getColumnIndexOrThrow("state"))),
        attempts = c.getInt(c.getColumnIndexOrThrow("attempts")),
        lastError = c.getString(c.getColumnIndexOrThrow("last_error")),
        resultMessage = c.getString(c.getColumnIndexOrThrow("result_message")),
        createdAt = c.getLong(c.getColumnIndexOrThrow("created_at")),
        updatedAt = c.getLong(c.getColumnIndexOrThrow("updated_at"))
    )

    companion object {
        const val ACTION_CREATE_REMINDER = "CREATE_REMINDER"
        const val ACTION_OPEN_APP = "OPEN_APP"
        const val ACTION_SET_TIMER = "SET_TIMER"
        const val ACTION_SET_ALARM = "SET_ALARM"
        const val MAX_ATTEMPTS = 3
    }
}

/** Deterministic planner: it only creates reminder plans; it never executes them. */
object AgentTaskPlanner {
    data class Plan(val title: String, val reminderText: String, val triggerAt: Long, val action: String = AgentTaskStore.ACTION_CREATE_REMINDER)

    fun plan(raw: String, now: Long = System.currentTimeMillis()): Plan? {
        // Local app launches remain approval-gated.
        val app = Regex(
            """^(?:agent\s+)?(?:plan\s+)?(?:open|launch|start)\s+(?:app\s+)?([A-Za-z0-9][A-Za-z0-9 ._-]{0,59})$""",
            RegexOption.IGNORE_CASE
        ).find(raw.trim())
        if (app != null) {
            val appName = app.groupValues[1].trim()
            if (appName.isBlank() || appName.equals("app", ignoreCase = true)) return null
            return Plan("Open app: $appName", appName, 0L, AgentTaskStore.ACTION_OPEN_APP)
        }
        // Clock actions are queued for explicit approval; planning never launches them.
        val timer = Regex(
            """^(?:set\s+)?timer(?:\s+for)?\s+(\d{1,5})\s*(seconds?|secs?|minutes?|mins?|hours?|hrs?)$""",
            RegexOption.IGNORE_CASE
        ).find(raw.trim())
        if (timer != null) {
            val amount = timer.groupValues[1].toLongOrNull() ?: return null
            val unit = timer.groupValues[2].lowercase()
            val multiplier = when {
                unit.startsWith("h") -> 3600L
                unit.startsWith("m") -> 60L
                else -> 1L
            }
            val seconds = amount * multiplier
            if (seconds !in 1L..86_400L) return null
            return Plan("Set timer: $amount $unit", seconds.toString(), 0L, AgentTaskStore.ACTION_SET_TIMER)
        }

        val alarm = Regex(
            """^(?:set\s+)?alarm(?:\s+(?:for|at))?\s+(\d{1,2})(?::(\d{2}))?(?:\s*(am|pm))?$""",
            RegexOption.IGNORE_CASE
        ).find(raw.trim())
        if (alarm != null) {
            var hour = alarm.groupValues[1].toIntOrNull() ?: return null
            val minute = alarm.groupValues[2].ifBlank { "0" }.toIntOrNull() ?: return null
            val meridiem = alarm.groupValues[3].lowercase()
            if (minute !in 0..59 || hour !in 0..23) return null
            if (meridiem.isNotBlank()) {
                if (hour !in 1..12) return null
                hour = (hour % 12) + if (meridiem == "pm") 12 else 0
            }
            val time = "%02d:%02d".format(Locale.ROOT, hour, minute)
            return Plan("Set alarm: $time", time, 0L, AgentTaskStore.ACTION_SET_ALARM)
        }

        // Keep an explicit reminder verb as a safety boundary. Supports English and
        // common Tenglish forms such as "gurthu chey 10 nimishallo call amma".
        val match = Regex(
            """^(?:agent\s+)?(?:plan\s+)?(?:remind me|reminder|gurthu\s+chey|gurthuchey)\s+(?:in\s+)?(\d{1,5})\s+(minutes?|mins?|nimish(?:am|alu|allo|alaki)?|hours?|hrs?|gant(?:am|alu|alo|alaki)?)(?:\s+(?:to\s+)?)?(.+)$""",
            RegexOption.IGNORE_CASE
        ).find(raw.trim()) ?: return null
        val amount = match.groupValues[1].toLongOrNull() ?: return null
        val unit = match.groupValues[2].lowercase()
        val isHours = unit.startsWith("h") || unit.startsWith("gant")
        val max = if (isHours) 720L else 43_200L
        if (amount !in 1..max) return null
        val text = match.groupValues[3].trim().take(240)
        if (text.isBlank()) return null
        val triggerAt = now + amount * (if (isHours) 3_600_000L else 60_000L)
        if (triggerAt <= now) return null
        return Plan("Reminder: $text", text, triggerAt)
    }

    /**
     * Parse a short ordered sequence. Every step must map to an existing safe planner action;
     * one unsupported or ambiguous step rejects the entire workflow before it is queued.
     */
    fun planSequence(raw: String, now: Long = System.currentTimeMillis()): List<Plan>? {
        val steps = raw.split(Regex("(?i)\\\\s+then\\\\s+|\\\\s+tarvatha\\\\s+|\\\\s+tarvata\\\\s+|\\\\s*;\\\\s*"))
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        if (steps.size !in 2..10) return null
        val plans = mutableListOf<Plan>()
        for (step in steps) plans += plan(TenglishCommandNormalizer.normalize(step), now) ?: return null
        return plans
    }

    fun encode(plan: Plan): String = when (plan.action) {
        AgentTaskStore.ACTION_OPEN_APP -> JSONObject().put("appName", plan.reminderText).toString()
        AgentTaskStore.ACTION_SET_TIMER -> JSONObject().put("seconds", plan.reminderText.toLong()).toString()
        AgentTaskStore.ACTION_SET_ALARM -> {
            val parts = plan.reminderText.split(":")
            JSONObject().put("hour", parts[0].toInt()).put("minute", parts[1].toInt()).toString()
        }
        AgentTaskStore.ACTION_CREATE_REMINDER -> JSONObject()
            .put("text", plan.reminderText).put("triggerAt", plan.triggerAt).toString()
        else -> throw IllegalArgumentException("Unsupported automation action.")
    }
}

/** Executes only explicitly approved, allow-listed local reminder tasks. */
class AutomationAgent(private val context: Context) {
    fun runNext(): AgentTaskStore.Task? = runClaimed { tasks -> tasks.claimNext() }

    /** Run only the requested task ID; other approved queue entries remain untouched. */
    fun run(id: Long): AgentTaskStore.Task? = runClaimed { tasks -> tasks.claim(id) }

    private fun runClaimed(claim: (AgentTaskStore) -> AgentTaskStore.Task?): AgentTaskStore.Task? {
        AgentTaskStore(context).use { tasks ->
            val task = claim(tasks) ?: return null
            try {
                val payload = JSONObject(task.payload)
                var resultMessage: String? = null
                when (task.action) {
                    AgentTaskStore.ACTION_CREATE_REMINDER -> {
                        val text = payload.getString("text").trim()
                        val triggerAt = payload.getLong("triggerAt")
                        require(text.isNotBlank() && text.length <= 240) { "Reminder text is invalid." }
                        require(triggerAt > System.currentTimeMillis()) { "Scheduled time has already passed." }
                        if (Build.VERSION.SDK_INT >= 33 &&
                            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                            throw IllegalStateException("Notification permission is not granted. Enable Mitra notifications and retry; no reminder was created.")
                        }
                        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                        if (!NotificationManagerCompat.from(context).areNotificationsEnabled() ||
                            (Build.VERSION.SDK_INT >= 26 &&
                                notificationManager.getNotificationChannel(ReminderReceiver.CHANNEL)?.importance == NotificationManager.IMPORTANCE_NONE)) {
                            throw IllegalStateException("Mitra notifications are disabled. Enable them in Android Settings and retry; no reminder was created.")
                        }
                        ReminderStore(context).use { reminders ->
                            val id = reminders.addForAgent(text, triggerAt, task.id)
                            val reminder = reminders.active().first { it.id == id }
                            val precision = ReminderScheduler.schedule(context, reminder)
                            resultMessage = if (precision == ReminderScheduler.Precision.APPROXIMATE) {
                                "Reminder saved, but Android may deliver it late because exact-alarm access is unavailable."
                            } else {
                                "Reminder saved with exact-alarm scheduling."
                            }
                        }
                    }
                    AgentTaskStore.ACTION_OPEN_APP -> {
                        val appName = payload.getString("appName").trim()
                        require(appName.isNotBlank() && appName.length <= 60) { "App name is invalid." }
                        val action = DeviceActionRouter.create(context, "open $appName")
                            ?: throw IllegalArgumentException("Could not resolve the requested app.")
                        action.intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                        context.startActivity(action.intent)
                    }
                    AgentTaskStore.ACTION_SET_TIMER -> {
                        val seconds = payload.getLong("seconds")
                        require(seconds in 1L..86_400L) { "Timer duration is outside the supported range." }
                        val action = DeviceActionRouter.create(context, "timer for $seconds seconds")
                            ?: throw IllegalArgumentException("Could not create the timer.")
                        action.intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                        context.startActivity(action.intent)
                    }
                    AgentTaskStore.ACTION_SET_ALARM -> {
                        val hour = payload.getInt("hour")
                        val minute = payload.getInt("minute")
                        require(hour in 0..23 && minute in 0..59) { "Alarm time is invalid." }
                        val action = DeviceActionRouter.create(context, "set alarm for $hour:${minute.toString().padStart(2, '0')}")
                            ?: throw IllegalArgumentException("Could not create the alarm.")
                        action.intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                        context.startActivity(action.intent)
                    }
                    else -> throw IllegalArgumentException("Action is not allow-listed.")
                }
                tasks.finish(task.id, success = true, resultMessage = resultMessage)
                return tasks.get(task.id)
            } catch (t: Throwable) {
                tasks.finish(task.id, success = false, error = t.message ?: t.javaClass.simpleName)
                return tasks.get(task.id)
            }
        }
    }
}
