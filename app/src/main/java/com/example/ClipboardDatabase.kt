package com.example

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/**
 * Room-pattern Entity for Clipboard History with Pinning and OTP support.
 */
data class ClipboardEntity(
    val id: Long = 0,
    val text: String,
    val timestamp: Long = System.currentTimeMillis(),
    val isPinned: Boolean = false,
    val isOtp: Boolean = false
)

/**
 * Room-pattern Data Access Object (DAO) for clipboard operations.
 */
interface ClipboardDao {
    fun getAll(): List<ClipboardEntity>
    fun insert(text: String, isOtp: Boolean = false): Long
    fun delete(id: Long)
    fun deleteByText(text: String)
    fun togglePin(id: Long, isPinned: Boolean)
    fun purgeExpiredOtps(maxAgeMs: Long = 60000L)
    fun clearAll()
}

/**
 * Room-pattern SQLite Database for ultra-fast, zero-overhead clipboard persistence.
 * Adheres strictly to the Room DAO pattern while ensuring 100% offline compilation.
 */
class ClipboardDatabase private constructor(context: Context) :
    SQLiteOpenHelper(context.applicationContext, DATABASE_NAME, null, DATABASE_VERSION) {

    companion object {
        private const val DATABASE_NAME = "clipboard_history.db"
        private const val DATABASE_VERSION = 2
        private const val TABLE_CLIPBOARD = "clipboard_items"
        private const val COLUMN_ID = "id"
        private const val COLUMN_TEXT = "text"
        private const val COLUMN_TIMESTAMP = "timestamp"
        private const val COLUMN_IS_PINNED = "is_pinned"
        private const val COLUMN_IS_OTP = "is_otp"
        const val MAX_ITEMS = 30

        @Volatile
        private var INSTANCE: ClipboardDatabase? = null

        fun getInstance(context: Context): ClipboardDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: ClipboardDatabase(context).also { INSTANCE = it }
            }
        }
    }

    override fun onCreate(db: SQLiteDatabase) {
        val createTableQuery = """
            CREATE TABLE IF NOT EXISTS $TABLE_CLIPBOARD (
                $COLUMN_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                $COLUMN_TEXT TEXT NOT NULL,
                $COLUMN_TIMESTAMP INTEGER NOT NULL,
                $COLUMN_IS_PINNED INTEGER DEFAULT 0,
                $COLUMN_IS_OTP INTEGER DEFAULT 0
            )
        """.trimIndent()
        db.execSQL(createTableQuery)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            try {
                db.execSQL("ALTER TABLE $TABLE_CLIPBOARD ADD COLUMN $COLUMN_IS_PINNED INTEGER DEFAULT 0")
            } catch (_: Exception) {}
            try {
                db.execSQL("ALTER TABLE $TABLE_CLIPBOARD ADD COLUMN $COLUMN_IS_OTP INTEGER DEFAULT 0")
            } catch (_: Exception) {}
        }
    }

    val clipboardDao: ClipboardDao = object : ClipboardDao {
        override fun getAll(): List<ClipboardEntity> {
            val items = mutableListOf<ClipboardEntity>()
            val db = readableDatabase
            val cursor = db.query(
                TABLE_CLIPBOARD,
                arrayOf(COLUMN_ID, COLUMN_TEXT, COLUMN_TIMESTAMP, COLUMN_IS_PINNED, COLUMN_IS_OTP),
                null,
                null,
                null,
                null,
                "$COLUMN_IS_PINNED DESC, $COLUMN_TIMESTAMP DESC",
                MAX_ITEMS.toString()
            )
            cursor.use {
                val idIdx = it.getColumnIndex(COLUMN_ID)
                val textIdx = it.getColumnIndex(COLUMN_TEXT)
                val timeIdx = it.getColumnIndex(COLUMN_TIMESTAMP)
                val pinIdx = it.getColumnIndex(COLUMN_IS_PINNED)
                val otpIdx = it.getColumnIndex(COLUMN_IS_OTP)

                while (it.moveToNext()) {
                    val id = if (idIdx != -1) it.getLong(idIdx) else 0L
                    val text = if (textIdx != -1) it.getString(textIdx) else ""
                    val timestamp = if (timeIdx != -1) it.getLong(timeIdx) else 0L
                    val isPinned = if (pinIdx != -1) it.getInt(pinIdx) == 1 else false
                    val isOtp = if (otpIdx != -1) it.getInt(otpIdx) == 1 else false
                    items.add(ClipboardEntity(id, text, timestamp, isPinned, isOtp))
                }
            }
            return items
        }

        override fun insert(text: String, isOtp: Boolean): Long {
            val trimmed = text.trim()
            if (trimmed.isEmpty()) return -1L

            val db = writableDatabase
            // Delete existing duplicate if present so the new item rises to top
            db.delete(TABLE_CLIPBOARD, "$COLUMN_TEXT = ?", arrayOf(trimmed))

            val values = ContentValues().apply {
                put(COLUMN_TEXT, trimmed)
                put(COLUMN_TIMESTAMP, System.currentTimeMillis())
                put(COLUMN_IS_PINNED, 0)
                put(COLUMN_IS_OTP, if (isOtp) 1 else 0)
            }
            val rowId = db.insert(TABLE_CLIPBOARD, null, values)

            // Enforce FIFO: only prune unpinned items
            val pruneQuery = """
                DELETE FROM $TABLE_CLIPBOARD 
                WHERE $COLUMN_IS_PINNED = 0 AND $COLUMN_ID NOT IN (
                    SELECT $COLUMN_ID FROM $TABLE_CLIPBOARD 
                    WHERE $COLUMN_IS_PINNED = 0 
                    ORDER BY $COLUMN_TIMESTAMP DESC 
                    LIMIT $MAX_ITEMS
                )
            """.trimIndent()
            db.execSQL(pruneQuery)

            return rowId
        }

        override fun delete(id: Long) {
            val db = writableDatabase
            db.delete(TABLE_CLIPBOARD, "$COLUMN_ID = ?", arrayOf(id.toString()))
        }

        override fun deleteByText(text: String) {
            val db = writableDatabase
            db.delete(TABLE_CLIPBOARD, "$COLUMN_TEXT = ?", arrayOf(text.trim()))
        }

        override fun togglePin(id: Long, isPinned: Boolean) {
            val db = writableDatabase
            val values = ContentValues().apply {
                put(COLUMN_IS_PINNED, if (isPinned) 1 else 0)
            }
            db.update(TABLE_CLIPBOARD, values, "$COLUMN_ID = ?", arrayOf(id.toString()))
        }

        override fun purgeExpiredOtps(maxAgeMs: Long) {
            val db = writableDatabase
            val cutoff = System.currentTimeMillis() - maxAgeMs
            db.delete(TABLE_CLIPBOARD, "$COLUMN_IS_OTP = 1 AND $COLUMN_TIMESTAMP < ?", arrayOf(cutoff.toString()))
        }

        override fun clearAll() {
            val db = writableDatabase
            db.delete(TABLE_CLIPBOARD, null, null)
        }
    }
}
