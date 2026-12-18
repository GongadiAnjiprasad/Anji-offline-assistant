package com.anji.offlineassistant

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/** Local-only persistent reminder records with bounded notification-delivery retries. */
class ReminderStore(context: Context, databaseName: String = "reminders.db") : SQLiteOpenHelper(context, databaseName, null, 4) {
    data class Reminder(
        val id: Long,
        val text: String,
        val triggerAt: Long,
        val enabled: Boolean,
        val deliveryAttempts: Int = 0,
        val deliveryState: String = STATE_PENDING,
        val repeatIntervalMs: Long = 0L
    )

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE reminders (id INTEGER PRIMARY KEY AUTOINCREMENT, text TEXT NOT NULL, trigger_at INTEGER NOT NULL, enabled INTEGER NOT NULL DEFAULT 1, source_task_id INTEGER, delivery_attempts INTEGER NOT NULL DEFAULT 0, delivery_state TEXT NOT NULL DEFAULT 'pending', repeat_interval_ms INTEGER NOT NULL DEFAULT 0)")
        db.execSQL("CREATE UNIQUE INDEX reminders_source_task ON reminders(source_task_id) WHERE source_task_id IS NOT NULL")
        db.execSQL("CREATE INDEX reminders_trigger ON reminders(enabled, trigger_at)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE reminders ADD COLUMN source_task_id INTEGER")
            db.execSQL("CREATE UNIQUE INDEX reminders_source_task ON reminders(source_task_id) WHERE source_task_id IS NOT NULL")
        }
        if (oldVersion < 3) {
            db.execSQL("ALTER TABLE reminders ADD COLUMN delivery_attempts INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE reminders ADD COLUMN delivery_state TEXT NOT NULL DEFAULT 'pending'")
        }
        if (oldVersion < 4) db.execSQL("ALTER TABLE reminders ADD COLUMN repeat_interval_ms INTEGER NOT NULL DEFAULT 0")
    }

    fun add(text: String, triggerAt: Long, repeatIntervalMs: Long = 0L): Long {
        require(text.isNotBlank() && triggerAt > System.currentTimeMillis())
        require(repeatIntervalMs == 0L || repeatIntervalMs in MIN_REPEAT_INTERVAL_MS..MAX_REPEAT_INTERVAL_MS)
        val values = ContentValues().apply {
            put("text", text.trim()); put("trigger_at", triggerAt); put("enabled", 1)
            put("delivery_attempts", 0); put("delivery_state", STATE_PENDING)
            put("repeat_interval_ms", repeatIntervalMs)
        }
        return writableDatabase.insertOrThrow("reminders", null, values)
    }

    /** Idempotent creation prevents duplicate reminders when an interrupted agent task is retried. */
    fun addForAgent(text: String, triggerAt: Long, taskId: Long): Long {
        require(text.isNotBlank() && triggerAt > System.currentTimeMillis() && taskId > 0)
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.rawQuery("SELECT id FROM reminders WHERE source_task_id=?", arrayOf(taskId.toString())).use { c ->
                if (c.moveToFirst()) {
                    val existingId = c.getLong(0)
                    db.setTransactionSuccessful()
                    return existingId
                }
            }
            val values = ContentValues().apply {
                put("text", text.trim()); put("trigger_at", triggerAt)
                put("enabled", 1); put("source_task_id", taskId)
                put("delivery_attempts", 0); put("delivery_state", STATE_PENDING)
            }
            val id = db.insertOrThrow("reminders", null, values)
            db.setTransactionSuccessful()
            return id
        } finally {
            db.endTransaction()
        }
    }

    fun active(): List<Reminder> = readReminders("enabled=1", null)

    /** Reminders stopped after repeated notification denial remain visible as blocked records. */
    fun blocked(): List<Reminder> = readReminders("delivery_state='blocked'", null)

    private fun readReminders(selection: String, args: Array<String>?): List<Reminder> {
        val out = mutableListOf<Reminder>()
        readableDatabase.rawQuery(
            "SELECT id,text,trigger_at,enabled,delivery_attempts,delivery_state,repeat_interval_ms FROM reminders WHERE $selection ORDER BY trigger_at",
            args
        ).use { c ->
            while (c.moveToNext()) out += Reminder(
                c.getLong(0), c.getString(1), c.getLong(2), c.getInt(3) == 1, c.getInt(4), c.getString(5), c.getLong(6)
            )
        }
        return out
    }

    /** Move an overdue alarm without counting it as a notification-delivery failure. */
    fun postpone(id: Long, triggerAt: Long): Reminder? {
        require(triggerAt > System.currentTimeMillis())
        val current = active().firstOrNull { it.id == id } ?: return null
        val nextAt = if (current.repeatIntervalMs > 0L && current.triggerAt <= System.currentTimeMillis()) {
            nextOccurrence(current.triggerAt, current.repeatIntervalMs, System.currentTimeMillis())
        } else triggerAt
        writableDatabase.update("reminders", ContentValues().apply { put("trigger_at", nextAt) },
            "id=? AND enabled=1", arrayOf(id.toString()))
        return active().firstOrNull { it.id == id }
    }

    /** Returns null after the retry budget is exhausted and marks the record visibly blocked. */
    fun defer(id: Long, triggerAt: Long): Reminder? {
        require(triggerAt > System.currentTimeMillis())
        val db = writableDatabase
        db.beginTransaction()
        try {
            val attempts = db.rawQuery(
                "SELECT delivery_attempts FROM reminders WHERE id=? AND enabled=1",
                arrayOf(id.toString())
            ).use { c -> if (c.moveToFirst()) c.getInt(0) else return null }
            if (attempts >= MAX_DELIVERY_RETRIES) {
                val values = ContentValues().apply {
                    put("enabled", 0); put("delivery_state", STATE_BLOCKED)
                }
                db.update("reminders", values, "id=? AND enabled=1", arrayOf(id.toString()))
                db.setTransactionSuccessful()
                return null
            }
            val values = ContentValues().apply {
                put("trigger_at", triggerAt)
                put("delivery_attempts", attempts + 1)
            }
            db.update("reminders", values, "id=? AND enabled=1", arrayOf(id.toString()))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return active().firstOrNull { it.id == id }
    }

    /** Complete one delivery; recurring reminders advance from their scheduled time without drift. */
    fun complete(id: Long, deliveredAt: Long = System.currentTimeMillis()): Reminder? {
        val current = active().firstOrNull { it.id == id } ?: return null
        if (current.repeatIntervalMs > 0L) {
            val nextAt = nextOccurrence(current.triggerAt, current.repeatIntervalMs, deliveredAt)
            val values = ContentValues().apply {
                put("trigger_at", nextAt); put("delivery_attempts", 0); put("delivery_state", STATE_PENDING)
            }
            writableDatabase.update("reminders", values, "id=? AND enabled=1", arrayOf(id.toString()))
            return active().firstOrNull { it.id == id }
        }
        val values = ContentValues().apply { put("enabled", 0); put("delivery_state", STATE_DELIVERED) }
        writableDatabase.update("reminders", values, "id=? AND enabled=1", arrayOf(id.toString()))
        return null
    }

    private fun nextOccurrence(previousAt: Long, interval: Long, now: Long): Long {
        var next = previousAt + interval
        if (next <= now) next += ((now - next) / interval + 1L) * interval
        return next
    }

    fun delete(id: Long) { writableDatabase.delete("reminders", "id=?", arrayOf(id.toString())) }

    companion object {
        const val MAX_DELIVERY_RETRIES = 3
        const val MIN_REPEAT_INTERVAL_MS = 60_000L
        const val MAX_REPEAT_INTERVAL_MS = 30L * 24L * 60L * 60L * 1000L
        const val STATE_PENDING = "pending"
        const val STATE_BLOCKED = "blocked"
        const val STATE_DELIVERED = "delivered"
    }
}
