package com.anji.offlineassistant

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/**
 * Private, on-device transcript memory. No network access or third-party service.
 * Messages are stored as plain text with timestamps so they can be searched later.
 */
class ConversationMemory(
    context: Context,
    databaseName: String = "conversation_memory.db"
) : SQLiteOpenHelper(context, databaseName, null, 3) {
    data class Message(val id: Long, val role: String, val text: String, val createdAt: Long)

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE messages (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "role TEXT NOT NULL, body TEXT NOT NULL, created_at INTEGER NOT NULL)"
        )
        db.execSQL("CREATE INDEX messages_created_at ON messages(created_at)")
        createSearchIndex(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 3) createSearchIndex(db, rebuild = true)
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
     * Indexed, offline full-text retrieval with Telugu/Tenglish synonym expansion.
     * Returns original messages only; it does not fabricate summaries or embeddings.
     */
    fun search(query: String, limit: Int = 12): List<Message> {
        val terms = MemoryRelevance.searchTerms(query)
        if (terms.isEmpty()) return recent(limit)
        val match = terms.joinToString(" OR ") { term -> "\"$term\"" }
        val candidates = try {
            fetchMessages(
                "SELECT m.id, m.role, m.body, m.created_at FROM messages_fts f " +
                    "JOIN messages m ON m.id=f.docid WHERE messages_fts MATCH ? ORDER BY m.id DESC LIMIT 1500",
                arrayOf(match)
            )
        } catch (_: android.database.sqlite.SQLiteException) {
            emptyList()
        }
        val all = if (candidates.isNotEmpty()) candidates else fetchMessages(
            "SELECT id, role, body, created_at FROM messages ORDER BY id DESC LIMIT 1500",
            emptyArray()
        )
        return all.mapNotNull { message ->
            val score = MemoryRelevance.score(query, message.text)
            if (score == 0) null else message to score
        }.sortedWith(compareByDescending<Pair<Message, Int>> { it.second }.thenByDescending { it.first.id })
            .take(limit.coerceIn(1, 50)).map { it.first }.sortedBy { it.id }
    }

    fun clear() {
        writableDatabase.delete("messages", null, null)
    }

    fun count(): Int {
        readableDatabase.rawQuery("SELECT COUNT(*) FROM messages", null).use { cursor ->
            return if (cursor.moveToFirst()) cursor.getInt(0) else 0
        }
    }

    private fun createSearchIndex(db: SQLiteDatabase, rebuild: Boolean = false) {
        if (rebuild) {
            db.execSQL("DROP TRIGGER IF EXISTS messages_ai")
            db.execSQL("DROP TRIGGER IF EXISTS messages_ad")
            db.execSQL("DROP TRIGGER IF EXISTS messages_au")
            db.execSQL("DROP TABLE IF EXISTS messages_fts")
        }
        // Keep FTS4 self-contained. Android's SQLite FTS4 external-content delete
        // protocol is inconsistent across platform builds; explicit row deletes
        // keep clear/update operations reliable on supported Android versions.
        db.execSQL("CREATE VIRTUAL TABLE IF NOT EXISTS messages_fts USING fts4(body, tokenize=unicode61)")
        db.execSQL("CREATE TRIGGER IF NOT EXISTS messages_ai AFTER INSERT ON messages BEGIN " +
            "INSERT INTO messages_fts(docid, body) VALUES (new.id, new.body); END")
        db.execSQL("CREATE TRIGGER IF NOT EXISTS messages_ad AFTER DELETE ON messages BEGIN " +
            "DELETE FROM messages_fts WHERE docid=old.id; END")
        db.execSQL("CREATE TRIGGER IF NOT EXISTS messages_au AFTER UPDATE ON messages BEGIN " +
            "DELETE FROM messages_fts WHERE docid=old.id; " +
            "INSERT INTO messages_fts(docid, body) VALUES (new.id, new.body); END")
        if (rebuild) {
            db.execSQL("INSERT INTO messages_fts(docid, body) SELECT id, body FROM messages")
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
