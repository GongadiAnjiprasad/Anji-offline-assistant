package com.anji.offlineassistant

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/** Local-only persistent reminder records. */
class ReminderStore(context: Context, databaseName: String = "reminders.db") : SQLiteOpenHelper(context, databaseName, null, 1) {
    data class Reminder(val id: Long, val text: String, val triggerAt: Long, val enabled: Boolean)
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE reminders (id INTEGER PRIMARY KEY AUTOINCREMENT, text TEXT NOT NULL, trigger_at INTEGER NOT NULL, enabled INTEGER NOT NULL DEFAULT 1)")
        db.execSQL("CREATE INDEX reminders_trigger ON reminders(enabled, trigger_at)")
    }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
    fun add(text: String, triggerAt: Long): Long {
        require(text.isNotBlank() && triggerAt > System.currentTimeMillis())
        val values = ContentValues().apply { put("text", text.trim()); put("trigger_at", triggerAt); put("enabled", 1) }
        return writableDatabase.insertOrThrow("reminders", null, values)
    }
    fun active(): List<Reminder> {
        val out = mutableListOf<Reminder>()
        readableDatabase.rawQuery("SELECT id,text,trigger_at,enabled FROM reminders WHERE enabled=1 ORDER BY trigger_at", null).use { c ->
            while (c.moveToNext()) out += Reminder(c.getLong(0), c.getString(1), c.getLong(2), c.getInt(3) == 1)
        }
        return out
    }
    fun complete(id: Long) { writableDatabase.execSQL("UPDATE reminders SET enabled=0 WHERE id=?", arrayOf(id)) }
    fun delete(id: Long) { writableDatabase.delete("reminders", "id=?", arrayOf(id.toString())) }
}
