package com.anji.offlineassistant

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/** Local-only persistent reminder records. */
class ReminderStore(context: Context, databaseName: String = "reminders.db") : SQLiteOpenHelper(context, databaseName, null, 2) {
    data class Reminder(val id: Long, val text: String, val triggerAt: Long, val enabled: Boolean)
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE reminders (id INTEGER PRIMARY KEY AUTOINCREMENT, text TEXT NOT NULL, trigger_at INTEGER NOT NULL, enabled INTEGER NOT NULL DEFAULT 1, source_task_id INTEGER)")
        db.execSQL("CREATE UNIQUE INDEX reminders_source_task ON reminders(source_task_id) WHERE source_task_id IS NOT NULL")
        db.execSQL("CREATE INDEX reminders_trigger ON reminders(enabled, trigger_at)")
    }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE reminders ADD COLUMN source_task_id INTEGER")
            db.execSQL("CREATE UNIQUE INDEX reminders_source_task ON reminders(source_task_id) WHERE source_task_id IS NOT NULL")
        }
    }
    fun add(text: String, triggerAt: Long): Long {
        require(text.isNotBlank() && triggerAt > System.currentTimeMillis())
        val values = ContentValues().apply { put("text", text.trim()); put("trigger_at", triggerAt); put("enabled", 1) }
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
            }
            val id = db.insertOrThrow("reminders", null, values)
            db.setTransactionSuccessful()
            return id
        } finally {
            db.endTransaction()
        }
    }

    fun active(): List<Reminder> {
        val out = mutableListOf<Reminder>()
        readableDatabase.rawQuery("SELECT id,text,trigger_at,enabled FROM reminders WHERE enabled=1 ORDER BY trigger_at", null).use { c ->
            while (c.moveToNext()) out += Reminder(c.getLong(0), c.getString(1), c.getLong(2), c.getInt(3) == 1)
        }
        return out
    }
    /** Keep a blocked/overdue reminder active and move its next delivery attempt forward. */
    fun defer(id: Long, triggerAt: Long): Reminder? {
        require(triggerAt > System.currentTimeMillis())
        val values = ContentValues().apply { put("trigger_at", triggerAt) }
        writableDatabase.update("reminders", values, "id=? AND enabled=1", arrayOf(id.toString()))
        return active().firstOrNull { it.id == id }
    }

    fun complete(id: Long) { writableDatabase.execSQL("UPDATE reminders SET enabled=0 WHERE id=?", arrayOf(id)) }
    fun delete(id: Long) { writableDatabase.delete("reminders", "id=?", arrayOf(id.toString())) }
}
