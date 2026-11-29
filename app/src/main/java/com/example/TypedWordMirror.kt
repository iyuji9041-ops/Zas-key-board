package com.example

import kotlin.math.abs

/**
 * Local mirror of the last ~60 characters before the cursor plus tracked selection indices.
 * Eliminates per-key InputConnection IPC reads (getTextBeforeCursor / getCursorCapsMode)
 * while keeping macro expansion, math detection, selection tracking, and auto-capitalization
 * responsive. Never stores text from password fields.
 */
class TypedWordMirror(private val maxBufferLength: Int = 60) {
    private val buffer = StringBuilder(maxBufferLength)

    var isPasswordField: Boolean = false
        private set

    var selectionStart: Int = -1
        private set

    var selectionEnd: Int = -1
        private set

    private var pendingSelfUpdates: Int = 0
    private var expectedSelfStart: Int = -1
    private var expectedSelfEnd: Int = -1
    private var lastSelfUpdateMs: Long = 0L

    fun hasSelection(): Boolean =
        selectionStart >= 0 && selectionEnd >= 0 && selectionStart != selectionEnd

    fun isSelectionKnown(): Boolean = selectionStart >= 0 && selectionEnd >= 0

    fun textBeforeCursor(): String = if (isPasswordField) "" else buffer.toString()

    fun isAtStartOfInput(): Boolean {
        if (selectionStart == 0 && selectionEnd == 0) return true
        return !isPasswordField && buffer.isEmpty() && selectionStart <= 0
    }

    fun reset(
        isPassword: Boolean,
        initialTextBeforeCursor: String = "",
        selStart: Int = -1,
        selEnd: Int = -1
    ) {
        isPasswordField = isPassword
        buffer.clear()
        if (!isPassword && initialTextBeforeCursor.isNotEmpty()) {
            val start = (initialTextBeforeCursor.length - maxBufferLength).coerceAtLeast(0)
            buffer.append(initialTextBeforeCursor, start, initialTextBeforeCursor.length)
        }
        selectionStart = selStart
        selectionEnd = selEnd
        pendingSelfUpdates = 0
        expectedSelfStart = -1
        expectedSelfEnd = -1
        lastSelfUpdateMs = 0L
    }

    fun onCommitText(text: String, nowMs: Long = System.currentTimeMillis()) {
        if (!isPasswordField && text.isNotEmpty()) {
            if (hasSelection()) {
                val selLen = abs(selectionEnd - selectionStart)
                if (selLen > 0 && selLen <= buffer.length && maxOf(selectionStart, selectionEnd) >= selLen) {
                    buffer.delete(buffer.length - selLen, buffer.length)
                } else if (selLen > buffer.length) {
                    buffer.clear()
                }
            }
            buffer.append(text)
            trimBuffer()
        }
        if (selectionStart >= 0 && selectionEnd >= 0) {
            val base = minOf(selectionStart, selectionEnd)
            val next = base + text.length
            selectionStart = next
            selectionEnd = next
            markSelfUpdate(next, next, nowMs)
        } else {
            markSelfUpdate(-1, -1, nowMs)
        }
    }

    fun onDeleteBeforeCursor(count: Int, nowMs: Long = System.currentTimeMillis()) {
        if (count <= 0) return
        if (!isPasswordField && buffer.isNotEmpty()) {
            val removeCount = if (hasSelection()) {
                abs(selectionEnd - selectionStart).coerceAtMost(buffer.length)
            } else {
                count.coerceAtMost(buffer.length)
            }
            if (removeCount > 0) {
                buffer.delete(buffer.length - removeCount, buffer.length)
            }
        }
        if (selectionStart >= 0 && selectionEnd >= 0) {
            val next = if (selectionStart != selectionEnd) {
                minOf(selectionStart, selectionEnd)
            } else {
                (selectionStart - count).coerceAtLeast(0)
            }
            selectionStart = next
            selectionEnd = next
            markSelfUpdate(next, next, nowMs)
        } else {
            markSelfUpdate(-1, -1, nowMs)
        }
    }

    fun recordSelfCursorChange(
        newStart: Int,
        newEnd: Int,
        nowMs: Long = System.currentTimeMillis()
    ) {
        selectionStart = newStart
        selectionEnd = newEnd
        markSelfUpdate(newStart, newEnd, nowMs)
    }

    private fun markSelfUpdate(expStart: Int, expEnd: Int, nowMs: Long) {
        pendingSelfUpdates = (pendingSelfUpdates + 1).coerceAtMost(8)
        expectedSelfStart = expStart
        expectedSelfEnd = expEnd
        lastSelfUpdateMs = nowMs
    }

    /**
     * Synchronizes mirror state on InputMethodService.onUpdateSelection.
     * Returns true when the selection change was external (not caused by our own recent edit).
     */
    fun onSelectionUpdated(
        newSelStart: Int,
        newSelEnd: Int,
        nowMs: Long = System.currentTimeMillis(),
        fetchTextBeforeCursor: () -> String
    ): Boolean {
        val prevStart = selectionStart
        val prevEnd = selectionEnd
        selectionStart = newSelStart
        selectionEnd = newSelEnd

        val withinWindow = (nowMs - lastSelfUpdateMs) <= 300L
        val matchesExpected = expectedSelfStart >= 0 &&
            newSelStart == expectedSelfStart &&
            newSelEnd == expectedSelfEnd

        if (pendingSelfUpdates > 0 && withinWindow) {
            if (matchesExpected || (newSelStart <= 0 && newSelEnd <= 0 && prevStart <= 0 && prevEnd <= 0)) {
                pendingSelfUpdates--
                return false
            }
        }
        if (!withinWindow) {
            pendingSelfUpdates = 0
        }

        if (!isPasswordField) {
            val fetched = fetchTextBeforeCursor()
            buffer.clear()
            if (fetched.isNotEmpty()) {
                val start = (fetched.length - maxBufferLength).coerceAtLeast(0)
                buffer.append(fetched, start, fetched.length)
            }
        } else {
            buffer.clear()
        }
        return true
    }

    private fun trimBuffer() {
        if (buffer.length > maxBufferLength) {
            buffer.delete(0, buffer.length - maxBufferLength)
        }
    }

    companion object {
        fun isMacroTriggerChar(text: String): Boolean {
            if (text.isEmpty()) return false
            val last = text.last()
            return last == ' ' || last == '\n' || last == '\r' || last == '\t' ||
                (!last.isLetterOrDigit() && last != '_')
        }

        fun isAutoCapTrigger(typedText: String, bufferAfterCommit: String): Boolean {
            if (bufferAfterCommit.isEmpty()) return true
            if (typedText.contains('\n')) return true
            val last = typedText.lastOrNull() ?: return false
            if (last == '.' || last == '!' || last == '?' || last == '\n') return true
            if (last == ' ') {
                val trimmed = bufferAfterCommit.dropLast(1).trimEnd()
                val prev = trimmed.lastOrNull()
                return prev == '.' || prev == '!' || prev == '?' || prev == '\n' || trimmed.isEmpty()
            }
            return false
        }
    }
}
