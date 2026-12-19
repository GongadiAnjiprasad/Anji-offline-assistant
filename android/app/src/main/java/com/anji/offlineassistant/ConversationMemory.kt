package com.anji.offlineassistant

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sqrt

/**
 * Private, on-device transcript memory. No network access or third-party service.
 * Messages are stored as plain text with timestamps so they can be searched later.
 */
class ConversationMemory(
    context: Context,
    databaseName: String = "conversation_memory.db"
) : SQLiteOpenHelper(context, databaseName, null, 5) {
    data class Message(val id: Long, val role: String, val text: String, val createdAt: Long)

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE messages (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "role TEXT NOT NULL, body TEXT NOT NULL, created_at INTEGER NOT NULL)"
        )
        db.execSQL("CREATE INDEX messages_created_at ON messages(created_at)")
        createSearchIndex(db)
        createSemanticIndex(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 3) createSearchIndex(db, rebuild = true)
        if (oldVersion < 4) createSemanticIndex(db)
        if (oldVersion < 5) migrateSemanticIndexToCompositeKey(db)
    }

    fun add(role: String, text: String): Long {
        val body = text.trim()
        if (body.isEmpty()) return 0L
        val values = ContentValues().apply {
            put("role", role)
            put("body", body)
            put("created_at", System.currentTimeMillis())
        }
        return writableDatabase.insertOrThrow("messages", null, values)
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

    /** Store a normalized local embedding for one transcript message. */
    fun saveEmbedding(messageId: Long, modelId: String, vector: FloatArray) {
        require(messageId > 0L && modelId.isNotBlank() && modelId.length <= 160)
        require(vector.isNotEmpty() && vector.size <= 16384 && vector.all { it.isFinite() })
        val bytes = ByteBuffer.allocate(vector.size * 4).order(ByteOrder.LITTLE_ENDIAN).apply {
            vector.forEach { putFloat(it) }
        }.array()
        // The transcript may have been cleared while embedding inference was running.
        // Insert only if the source message still exists, preventing orphaned private vectors.
        writableDatabase.execSQL(
            "INSERT OR REPLACE INTO semantic_embeddings(message_id, model_id, dimensions, vector) " +
                "SELECT ?, ?, ?, ? WHERE EXISTS (SELECT 1 FROM messages WHERE id=?)",
            arrayOf(messageId, modelId, vector.size, bytes, messageId)
        )
    }

    /** Return transcript rows not yet indexed by the currently selected model. */
    fun missingEmbeddings(modelId: String, limit: Int = 2000): List<Message> {
        if (modelId.isBlank()) return emptyList()
        return fetchMessages(
            "SELECT m.id, m.role, m.body, m.created_at FROM messages m " +
                "LEFT JOIN semantic_embeddings e ON e.message_id=m.id AND e.model_id=? " +
                "WHERE e.message_id IS NULL ORDER BY m.id ASC LIMIT ?",
            arrayOf(modelId, limit.coerceIn(1, 5000).toString())
        )
    }

    /** Cosine-ranked retrieval from embeddings produced by the same installed model. */
    fun semanticSearch(queryVector: FloatArray, modelId: String, limit: Int = 12): List<Message> {
        if (queryVector.isEmpty() || modelId.isBlank()) return emptyList()
        val ranked = mutableListOf<Pair<Message, Float>>()
        readableDatabase.rawQuery(
            "SELECT m.id, m.role, m.body, m.created_at, e.dimensions, e.vector " +
                "FROM semantic_embeddings e JOIN messages m ON m.id=e.message_id " +
                "WHERE e.model_id=? ORDER BY m.id DESC LIMIT 2000",
            arrayOf(modelId)
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val dimensions = cursor.getInt(4)
                val bytes = cursor.getBlob(5)
                if (dimensions != queryVector.size || bytes.size != dimensions * 4) continue
                val stored = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
                var dot = 0.0
                var leftNorm = 0.0
                var rightNorm = 0.0
                for (index in 0 until dimensions) {
                    val value = stored.getFloat()
                    val query = queryVector[index]
                    if (!value.isFinite() || !query.isFinite()) { dot = Double.NaN; break }
                    dot += value * query
                    leftNorm += value * value
                    rightNorm += query * query
                }
                if (!dot.isFinite() || leftNorm <= 1e-12 || rightNorm <= 1e-12) continue
                val score = (dot / (sqrt(leftNorm) * sqrt(rightNorm))).toFloat()
                if (score >= 0.20f) {
                    ranked += Message(cursor.getLong(0), cursor.getString(1), cursor.getString(2), cursor.getLong(3)) to score
                }
            }
        }
        return ranked.sortedWith(compareByDescending<Pair<Message, Float>> { it.second }.thenByDescending { it.first.id })
            .take(limit.coerceIn(1, 50)).map { it.first }
    }

    fun clear() {
        writableDatabase.delete("semantic_embeddings", null, null)
        writableDatabase.delete("messages", null, null)
    }

    fun count(): Int {
        readableDatabase.rawQuery("SELECT COUNT(*) FROM messages", null).use { cursor ->
            return if (cursor.moveToFirst()) cursor.getInt(0) else 0
        }
    }

    private fun createSemanticIndex(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS semantic_embeddings (" +
                "message_id INTEGER NOT NULL, model_id TEXT NOT NULL, " +
                "dimensions INTEGER NOT NULL, vector BLOB NOT NULL, " +
                "PRIMARY KEY(message_id, model_id))"
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS semantic_embeddings_model ON semantic_embeddings(model_id)")
    }

    /** Preserve embeddings from multiple model versions for the same transcript row. */
    private fun migrateSemanticIndexToCompositeKey(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE semantic_embeddings_v5 (" +
                "message_id INTEGER NOT NULL, model_id TEXT NOT NULL, " +
                "dimensions INTEGER NOT NULL, vector BLOB NOT NULL, " +
                "PRIMARY KEY(message_id, model_id))"
        )
        db.execSQL(
            "INSERT OR REPLACE INTO semantic_embeddings_v5(message_id, model_id, dimensions, vector) " +
                "SELECT message_id, model_id, dimensions, vector FROM semantic_embeddings"
        )
        db.execSQL("DROP TABLE semantic_embeddings")
        db.execSQL("ALTER TABLE semantic_embeddings_v5 RENAME TO semantic_embeddings")
        db.execSQL("CREATE INDEX semantic_embeddings_model ON semantic_embeddings(model_id)")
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
