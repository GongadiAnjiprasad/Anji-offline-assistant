package com.anji.offlineassistant

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/**
 * Private, on-device transcript memory. No network access or third-party service.
 * Messages are stored as plain text with timestamps so they can be searched later.
 */
class ConversationMemory(context: Context) : SQLiteOpenHelper(context, "conversation_memory.db", null, 1) {
    data class Message(val id: Long, val role: String, val text: String, val createdAt: Long)

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE messages (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "role TEXT NOT NULL, body TEXT NOT NULL, created_at INTEGER NOT NULL)"
        )
        db.execSQL("CREATE INDEX messages_created_at ON messages(created_at)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Version 1 is the initial local schema. Future migrations must preserve history.
    }

    fun add(role: String, text: String) {
        val body = text.trim()
        if (body.isEmpty()) return
        val values = ContentValues().apply {
            put("role", role)
            put("body", body)
            put("created_at", System.currentTimeMillis())
        }
        writableDatabase.insert("messages", null, values)
    }

    fun recent(limit: Int = 30): List<Message> = fetchMessages(
        "SELECT id, role, body, created_at FROM messages ORDER BY id DESC LIMIT ?",
        arrayOf(limit.coerceIn(1, 200).toString())
    ).reversed()

    /**
     * Simple offline lexical retrieval. It deliberately returns source messages,
     * rather than inventing a summary or pretending to understand missing context.
     */
    fun search(query: String, limit: Int = 12): List<Message> {
        val terms = query.lowercase()
            .split(Regex("[^\\p{L}\\p{N}]+"))
            .filter { it.length >= 2 && it !in setOf("what", "when", "where", "which", "about", "with", "from", "that", "this", "have", "were", "did", "does", "the", "and", "for", "you", "your", "our", "manam", "appudu", "gurthu", "discuss", "matladam", "nenu", "naaku", "cheppu") }
            .distinct()
            .take(12)
        if (terms.isEmpty()) return recent(limit)
        val all = fetchMessages(
            "SELECT id, role, body, created_at FROM messages ORDER BY id DESC LIMIT 1500",
            emptyArray()
        )
        return all.mapNotNull { message ->
            val body = message.text.lowercase()
            val score = terms.count { body.contains(it) }
            if (score == 0) null else message to score
        }.sortedWith(compareByDescending<Pair<Message, Int>> { it.second }.thenByDescending { it.first.id })
            .take(limit).map { it.first }.sortedBy { it.id }
    }

    fun clear() {
        writableDatabase.delete("messages", null, null)
    }

    fun count(): Int {
        readableDatabase.rawQuery("SELECT COUNT(*) FROM messages", null).use { cursor ->
            return if (cursor.moveToFirst()) cursor.getInt(0) else 0
        }
    }

    private fun fetchMessages(sql: String, args: Array<String>): List<Message> {
        val result = mutableListOf<Message>()
        readableDatabase.rawQuery(sql, args).use { cursor ->
            while (cursor.moveToNext()) {
                result += Message(
                    id = cursor.getLong(0),
                    role = cursor.getString(1),
                    text = cursor.getString(2),
                    createdAt = cursor.getLong(3)
                )
            }
        }
        return result
    }
}
