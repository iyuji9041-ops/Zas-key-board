package com.example

import android.os.Build
import android.view.KeyCharacterMap
import android.view.KeyEvent
import android.view.inputmethod.InputConnection

/**
 * Hardware KeyEvent, Meta-State, Fn-Layer, and Context-Menu Editing Actions
 * reimplemented from Unexpected Keyboard's KeyEventHandler.java (GPL-3.0).
 */
data class ActiveModifierFlags(
    val shift: Boolean = false,
    val ctrl: Boolean = false,
    val alt: Boolean = false,
    val meta: Boolean = false,
    val fn: Boolean = false
)

sealed interface FnMappedAction {
    data class KeyCode(val code: Int) : FnMappedAction
    data class LiteralText(val text: String) : FnMappedAction
    data object RedoAction : FnMappedAction
    data object PastePlainTextAction : FnMappedAction
}

enum class ContextMenuShortcut {
    COPY,
    CUT,
    PASTE,
    SELECT_ALL,
    UNDO,
    REDO,
    PASTE_AS_PLAIN_TEXT,
    SHARE_TEXT,
    REPLACE_TEXT,
    TEXT_ASSIST,
    AUTOFILL
}

class EditingActionHandler {
    var metaState: Int = 0
        private set

    fun buildKeyEvent(action: Int, code: Int, eventMetaState: Int): KeyEvent {
        return KeyEvent(
            1L,
            1L,
            action,
            code,
            0,
            eventMetaState,
            KeyCharacterMap.VIRTUAL_KEYBOARD,
            0,
            KeyEvent.FLAG_SOFT_KEYBOARD or KeyEvent.FLAG_KEEP_TOUCH_MODE
        )
    }

    fun sendKeyEvent(ic: InputConnection?, action: Int, code: Int, eventMetaState: Int = metaState) {
        ic?.sendKeyEvent(buildKeyEvent(action, code, eventMetaState))
    }

    fun sendDownUpKeyEvent(ic: InputConnection?, code: Int, eventMetaState: Int = metaState) {
        if (ic == null) return
        ic.sendKeyEvent(buildKeyEvent(KeyEvent.ACTION_DOWN, code, eventMetaState))
        ic.sendKeyEvent(buildKeyEvent(KeyEvent.ACTION_UP, code, eventMetaState))
    }

    /**
     * Synchronizes Android modifier KeyEvents (ACTION_UP for released, ACTION_DOWN for newly active)
     * while keeping META_*_ON | META_*_LEFT_ON accurate during transitions.
     */
    fun updateMetaState(ic: InputConnection?, mods: ActiveModifierFlags) {
        var target = 0
        if (mods.shift) target = target or SHIFT_MASK
        if (mods.ctrl) target = target or CTRL_MASK
        if (mods.alt) target = target or ALT_MASK
        if (mods.meta) target = target or META_MASK

        if (target == metaState) return

        // Release deactivated modifiers first
        for ((mask, keyCode) in MODIFIER_KEY_PAIRS) {
            if ((metaState and mask) != 0 && (target and mask) == 0) {
                metaState = metaState and mask.inv()
                sendKeyEvent(ic, KeyEvent.ACTION_UP, keyCode, metaState)
            }
        }

        // Press newly activated modifiers
        for ((mask, keyCode) in MODIFIER_KEY_PAIRS) {
            if ((metaState and mask) == 0 && (target and mask) != 0) {
                metaState = metaState or mask
                sendKeyEvent(ic, KeyEvent.ACTION_DOWN, keyCode, metaState)
            }
        }
    }

    fun resetMetaState(ic: InputConnection?) {
        updateMetaState(ic, ActiveModifierFlags())
    }

    /**
     * Sends a key event bracketed by temporary modifier DOWN/UP events (e.g. Ctrl+C fallback).
     */
    fun sendBracketedShortcut(
        ic: InputConnection?,
        keyCode: Int,
        ctrl: Boolean = false,
        alt: Boolean = false,
        shift: Boolean = false,
        meta: Boolean = false
    ) {
        if (ic == null) return
        val prev = metaState
        val targetMods = ActiveModifierFlags(
            shift = shift || (prev and SHIFT_MASK) != 0,
            ctrl = ctrl || (prev and CTRL_MASK) != 0,
            alt = alt || (prev and ALT_MASK) != 0,
            meta = meta || (prev and META_MASK) != 0
        )
        updateMetaState(ic, targetMods)
        sendDownUpKeyEvent(ic, keyCode, metaState)
        val restored = ActiveModifierFlags(
            shift = (prev and SHIFT_MASK) != 0,
            ctrl = (prev and CTRL_MASK) != 0,
            alt = (prev and ALT_MASK) != 0,
            meta = (prev and META_MASK) != 0
        )
        updateMetaState(ic, restored)
    }

    /**
     * Executes an editing shortcut via InputConnection.performContextMenuAction first,
     * falling back to real hardware Ctrl+Key events when unsupported (e.g. Termux/browsers).
     */
    fun performEditingShortcut(
        ic: InputConnection?,
        shortcut: ContextMenuShortcut,
        mirror: TypedWordMirror
    ): Boolean {
        if (ic == null) return false

        // Copy and Cut only call performContextMenuAction when a selection is non-empty
        if (shortcut == ContextMenuShortcut.COPY || shortcut == ContextMenuShortcut.CUT) {
            val hasSelection = mirror.hasSelection() ||
                (!mirror.isSelectionKnown() && !ic.getSelectedText(0).isNullOrEmpty())
            if (hasSelection) {
                val id = if (shortcut == ContextMenuShortcut.COPY) android.R.id.copy else android.R.id.cut
                if (ic.performContextMenuAction(id)) {
                    if (shortcut == ContextMenuShortcut.CUT) {
                        mirror.onDeleteBeforeCursor(1)
                    }
                    return true
                }
            }
            val fallbackCode = if (shortcut == ContextMenuShortcut.COPY) KeyEvent.KEYCODE_C else KeyEvent.KEYCODE_X
            sendBracketedShortcut(ic, fallbackCode, ctrl = true)
            return false
        }

        val actionId: Int? = when (shortcut) {
            ContextMenuShortcut.PASTE -> android.R.id.paste
            ContextMenuShortcut.SELECT_ALL -> android.R.id.selectAll
            ContextMenuShortcut.UNDO -> android.R.id.undo
            ContextMenuShortcut.REDO -> android.R.id.redo
            ContextMenuShortcut.PASTE_AS_PLAIN_TEXT -> android.R.id.pasteAsPlainText
            ContextMenuShortcut.SHARE_TEXT -> android.R.id.shareText
            ContextMenuShortcut.REPLACE_TEXT -> android.R.id.replaceText
            ContextMenuShortcut.TEXT_ASSIST ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) android.R.id.textAssist else null
            ContextMenuShortcut.AUTOFILL ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) android.R.id.autofill else null
            ContextMenuShortcut.COPY, ContextMenuShortcut.CUT -> null
        }

        if (actionId != null && ic.performContextMenuAction(actionId)) {
            return true
        }

        when (shortcut) {
            ContextMenuShortcut.PASTE -> sendBracketedShortcut(ic, KeyEvent.KEYCODE_V, ctrl = true)
            ContextMenuShortcut.PASTE_AS_PLAIN_TEXT -> sendBracketedShortcut(ic, KeyEvent.KEYCODE_V, ctrl = true, shift = true)
            ContextMenuShortcut.SELECT_ALL -> sendBracketedShortcut(ic, KeyEvent.KEYCODE_A, ctrl = true)
            ContextMenuShortcut.UNDO -> sendBracketedShortcut(ic, KeyEvent.KEYCODE_Z, ctrl = true)
            ContextMenuShortcut.REDO -> sendBracketedShortcut(ic, KeyEvent.KEYCODE_Z, ctrl = true, shift = true)
            else -> Unit
        }
        return false
    }

    /**
     * Handles single-char backspace and selection deletion per UB handle_backspace:
     * - Selection active -> commitText("", 1)
     * - Single char -> deleteSurroundingText(1, 0) (or KEYCODE_DEL in terminal apps)
     */
    fun handleBackspace(
        ic: InputConnection?,
        mirror: TypedWordMirror,
        isTerminalApp: Boolean,
        isCtrlActive: Boolean
    ) {
        if (ic == null) return
        if (isCtrlActive) {
            sendBracketedShortcut(ic, KeyEvent.KEYCODE_DEL, ctrl = true)
            return
        }
        if (mirror.hasSelection()) {
            ic.commitText("", 1)
            mirror.onDeleteBeforeCursor(1)
            return
        }
        if (isTerminalApp) {
            sendDownUpKeyEvent(ic, KeyEvent.KEYCODE_DEL, metaState)
            mirror.onDeleteBeforeCursor(1)
            return
        }
        if (!ic.deleteSurroundingText(1, 0)) {
            sendDownUpKeyEvent(ic, KeyEvent.KEYCODE_DEL, metaState)
        }
        mirror.onDeleteBeforeCursor(1)
    }

    companion object {
        const val SHIFT_MASK = KeyEvent.META_SHIFT_ON or KeyEvent.META_SHIFT_LEFT_ON
        const val CTRL_MASK = KeyEvent.META_CTRL_ON or KeyEvent.META_CTRL_LEFT_ON
        const val ALT_MASK = KeyEvent.META_ALT_ON or KeyEvent.META_ALT_LEFT_ON
        const val META_MASK = KeyEvent.META_META_ON or KeyEvent.META_META_LEFT_ON

        private val MODIFIER_KEY_PAIRS = listOf(
            CTRL_MASK to KeyEvent.KEYCODE_CTRL_LEFT,
            ALT_MASK to KeyEvent.KEYCODE_ALT_LEFT,
            SHIFT_MASK to KeyEvent.KEYCODE_SHIFT_LEFT,
            META_MASK to KeyEvent.KEYCODE_META_LEFT
        )

        /**
         * Maps a single typed letter, digit, or punctuation character to its Android KeyCode
         * for Ctrl/Alt/Meta key combination dispatch (Unexpected Keyboard turn_into_keyevent).
         */
        fun turnIntoKeyEvent(ch: Char): Int {
            val lower = ch.lowercaseChar()
            return when (lower) {
                in 'a'..'z' -> KeyEvent.KEYCODE_A + (lower - 'a')
                in '0'..'9' -> KeyEvent.KEYCODE_0 + (lower - '0')
                ',' -> KeyEvent.KEYCODE_COMMA
                '.' -> KeyEvent.KEYCODE_PERIOD
                '/' -> KeyEvent.KEYCODE_SLASH
                '\\' -> KeyEvent.KEYCODE_BACKSLASH
                ';' -> KeyEvent.KEYCODE_SEMICOLON
                '\'' -> KeyEvent.KEYCODE_APOSTROPHE
                '[' -> KeyEvent.KEYCODE_LEFT_BRACKET
                ']' -> KeyEvent.KEYCODE_RIGHT_BRACKET
                '-' -> KeyEvent.KEYCODE_MINUS
                '=' -> KeyEvent.KEYCODE_EQUALS
                '`' -> KeyEvent.KEYCODE_GRAVE
                ' ' -> KeyEvent.KEYCODE_SPACE
                '\n' -> KeyEvent.KEYCODE_ENTER
                '\t' -> KeyEvent.KEYCODE_TAB
                else -> KeyEvent.KEYCODE_UNKNOWN
            }
        }

        /**
         * Fn-layer mapping for hardware/special keys (apply_fn).
         */
        fun applyFnToKeyCode(keyCode: Int): FnMappedAction? {
            return when (keyCode) {
                KeyEvent.KEYCODE_DPAD_LEFT -> FnMappedAction.KeyCode(KeyEvent.KEYCODE_MOVE_HOME)
                KeyEvent.KEYCODE_DPAD_RIGHT -> FnMappedAction.KeyCode(KeyEvent.KEYCODE_MOVE_END)
                KeyEvent.KEYCODE_DPAD_UP -> FnMappedAction.KeyCode(KeyEvent.KEYCODE_PAGE_UP)
                KeyEvent.KEYCODE_DPAD_DOWN -> FnMappedAction.KeyCode(KeyEvent.KEYCODE_PAGE_DOWN)
                KeyEvent.KEYCODE_ESCAPE -> FnMappedAction.KeyCode(KeyEvent.KEYCODE_INSERT)
                KeyEvent.KEYCODE_TAB -> FnMappedAction.LiteralText("\t")
                KeyEvent.KEYCODE_SPACE -> FnMappedAction.LiteralText("\u00A0")
                else -> null
            }
        }

        /**
         * Fn-layer mapping for typed characters (digits -> F1..F10, - -> F11, = -> F12, space -> NBSP,
         * and non-duplicate symbol entries from FN_MAP).
         */
        fun applyFnToChar(ch: Char): FnMappedAction? {
            return when (ch) {
                '1' -> FnMappedAction.KeyCode(KeyEvent.KEYCODE_F1)
                '2' -> FnMappedAction.KeyCode(KeyEvent.KEYCODE_F2)
                '3' -> FnMappedAction.KeyCode(KeyEvent.KEYCODE_F3)
                '4' -> FnMappedAction.KeyCode(KeyEvent.KEYCODE_F4)
                '5' -> FnMappedAction.KeyCode(KeyEvent.KEYCODE_F5)
                '6' -> FnMappedAction.KeyCode(KeyEvent.KEYCODE_F6)
                '7' -> FnMappedAction.KeyCode(KeyEvent.KEYCODE_F7)
                '8' -> FnMappedAction.KeyCode(KeyEvent.KEYCODE_F8)
                '9' -> FnMappedAction.KeyCode(KeyEvent.KEYCODE_F9)
                '0' -> FnMappedAction.KeyCode(KeyEvent.KEYCODE_F10)
                '-' -> FnMappedAction.KeyCode(KeyEvent.KEYCODE_F11)
                '=' -> FnMappedAction.KeyCode(KeyEvent.KEYCODE_F12)
                ' ' -> FnMappedAction.LiteralText("\u00A0")
                '\t' -> FnMappedAction.LiteralText("\t")
                else -> {
                    val mapped = FN_MAP[ch.lowercaseChar().toString()] ?: return null
                    val fCode = F_KEY_CODES[mapped]
                    if (fCode != null) FnMappedAction.KeyCode(fCode) else FnMappedAction.LiteralText(mapped)
                }
            }
        }
    }
}
