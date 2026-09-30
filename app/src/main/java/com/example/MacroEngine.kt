package com.example

import android.content.Context
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Text Expansion & Custom Macro Engine.
 * Supports:
 * - Built-in dynamic macros: ;date, ;time, ;sh
 * - User-defined custom shortcuts stored in SharedPreferences (e.g. ;email, ;addr)
 */
object MacroEngine {

    data class MacroMatch(
        val trigger: String,
        val expansion: String,
        val triggerLength: Int
    )

    private const val PREFS_NAME = "keyboard_macros"
    private const val KEY_CUSTOM_MACROS = "custom_macros_json"

    // Default built-in dynamic triggers
    val BUILTIN_TRIGGERS = listOf(";date", ";time", ";sh")

    fun getBuiltinExpansion(trigger: String): String? {
        val now = Date()
        return when (trigger.lowercase()) {
            ";date" -> SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(now)
            ";time" -> SimpleDateFormat("HH:mm", Locale.getDefault()).format(now)
            ";sh" -> "#!/bin/bash\n"
            else -> null
        }
    }

    fun getCustomMacros(context: Context): Map<String, String> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val jsonStr = prefs.getString(KEY_CUSTOM_MACROS, null) ?: return defaultCustomMacros()
        val map = mutableMapOf<String, String>()
        try {
            val json = JSONObject(jsonStr)
            val keys = json.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                map[k] = json.getString(k)
            }
        } catch (_: Exception) {
            return defaultCustomMacros()
        }
        return map
    }

    private fun defaultCustomMacros(): Map<String, String> {
        return mapOf(
            ";email" to "user@example.com",
            ";hw" to "Hello, World!",
            ";len" to "(╯°□°)╯︵ ┻━┻"
        )
    }

    fun saveCustomMacros(context: Context, macros: Map<String, String>) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val json = JSONObject()
        for ((k, v) in macros) {
            json.put(k, v)
        }
        prefs.edit().putString(KEY_CUSTOM_MACROS, json.toString()).apply()
    }

    fun addCustomMacro(context: Context, trigger: String, expansion: String) {
        val clean = trigger.trim()
        val current = getCustomMacros(context).toMutableMap()
        current[clean] = expansion
        saveCustomMacros(context, current)
    }

    fun removeCustomMacro(context: Context, trigger: String) {
        val current = getCustomMacros(context).toMutableMap()
        current.remove(trigger)
        current.remove(if (trigger.startsWith(";")) trigger.substring(1) else ";$trigger")
        saveCustomMacros(context, current)
    }

    /**
     * Checks if the text before cursor ends with any known macro trigger.
     * Supports:
     * - Direct trigger (e.g. ;date, ;time, ;sh)
     * - Trailing space trigger (e.g. "omw " -> "On my way! ")
     * - Triggers with or without leading semicolon
     */
    fun checkExpansion(context: Context, textBeforeCursor: String): MacroMatch? {
        if (textBeforeCursor.isEmpty()) return null

        // 1. Check built-ins (;date, ;time, ;sh)
        for (trigger in BUILTIN_TRIGGERS) {
            val expansion = getBuiltinExpansion(trigger) ?: continue
            if (textBeforeCursor.endsWith(trigger, ignoreCase = true)) {
                return MacroMatch(trigger, expansion, trigger.length)
            }
            if (textBeforeCursor.endsWith("$trigger ", ignoreCase = true)) {
                return MacroMatch(trigger, "$expansion ", trigger.length + 1)
            }
        }

        // 2. Check user custom macros
        val custom = getCustomMacros(context)
        for ((rawTrigger, expansion) in custom) {
            val candidates = if (rawTrigger.startsWith(";")) {
                listOf(rawTrigger)
            } else {
                listOf(rawTrigger, ";$rawTrigger")
            }

            for (trigger in candidates) {
                val isSymbolPrefixed = trigger.startsWith(";") || trigger.startsWith("/") || trigger.startsWith(":")

                // Direct match
                if (textBeforeCursor.endsWith(trigger, ignoreCase = true)) {
                    if (isSymbolPrefixed) {
                        return MacroMatch(trigger, expansion, trigger.length)
                    } else {
                        // Word boundary check for plain words
                        val idx = textBeforeCursor.length - trigger.length
                        val charBefore = if (idx > 0) textBeforeCursor[idx - 1] else ' '
                        if (!charBefore.isLetterOrDigit()) {
                            return MacroMatch(trigger, expansion, trigger.length)
                        }
                    }
                }

                // Match with trailing space (e.g. "omw ")
                if (textBeforeCursor.endsWith("$trigger ", ignoreCase = true)) {
                    if (isSymbolPrefixed) {
                        return MacroMatch(trigger, "$expansion ", trigger.length + 1)
                    } else {
                        val idx = textBeforeCursor.length - trigger.length - 1
                        val charBefore = if (idx > 0) textBeforeCursor[idx - 1] else ' '
                        if (!charBefore.isLetterOrDigit()) {
                            return MacroMatch(trigger, "$expansion ", trigger.length + 1)
                        }
                    }
                }
            }
        }

        return null
    }
}
