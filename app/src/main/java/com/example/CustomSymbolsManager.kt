package com.example

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

data class SymbolCategory(
    val name: String,
    val icon: String,
    val symbols: List<String>,
    val isCustom: Boolean = false
)

object CustomSymbolsManager {
    private const val PREFS_NAME = "custom_keyboard_symbols_prefs"
    private const val KEY_CUSTOM_CATEGORIES = "user_custom_categories_v2_json"
    private const val KEY_CUSTOM_SYMBOLS_LEGACY = "user_custom_symbols_json"

    val DEFAULT_CUSTOM_SYMBOLS = listOf(
        "★", "✓", "✕", "⚡", "❤", "∞", "≈", "≠", "₹", "₿", "(⁠•⁠‿⁠•⁠)", "(⁠^⁠^⁠)"
    )

    private fun getPrefs(context: Context): SharedPreferences {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    /**
     * Retrieves all user-defined custom categories (each with custom name, icon, and symbols list).
     */
    fun getCustomCategories(context: Context): List<SymbolCategory> {
        val prefs = getPrefs(context)
        val jsonStr = prefs.getString(KEY_CUSTOM_CATEGORIES, null)
        if (jsonStr != null) {
            try {
                val array = JSONArray(jsonStr)
                val list = mutableListOf<SymbolCategory>()
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    val name = obj.getString("name")
                    val icon = obj.optString("icon", "★")
                    val symbolsArray = obj.getJSONArray("symbols")
                    val symbols = mutableListOf<String>()
                    for (j in 0 until symbolsArray.length()) {
                        val s = symbolsArray.getString(j)
                        if (s.isNotBlank()) symbols.add(s)
                    }
                    list.add(SymbolCategory(name, icon, symbols, isCustom = true))
                }
                if (list.isNotEmpty()) return list
            } catch (_: Exception) {
                // fall through
            }
        }

        // Migrate legacy symbols if present
        val legacySymbols = getLegacySymbols(context)
        val defaultCategory = SymbolCategory("My Symbols", "★", legacySymbols, isCustom = true)
        val initialList = listOf(defaultCategory)
        saveCustomCategories(context, initialList)
        return initialList
    }

    fun saveCustomCategories(context: Context, categories: List<SymbolCategory>) {
        val array = JSONArray()
        for (cat in categories) {
            val obj = JSONObject()
            obj.put("name", cat.name)
            obj.put("icon", cat.icon)
            val symArray = JSONArray()
            cat.symbols.forEach { symArray.put(it) }
            obj.put("symbols", symArray)
            array.put(obj)
        }
        getPrefs(context).edit().putString(KEY_CUSTOM_CATEGORIES, array.toString()).apply()
    }

    /**
     * Adds a new custom-named category pack (e.g. "Gaming", "My Kaomoji", "Zaswix Favs").
     */
    fun addCategory(context: Context, name: String, icon: String = "★"): Boolean {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return false
        val current = getCustomCategories(context).toMutableList()
        if (current.none { it.name.equals(trimmed, ignoreCase = true) }) {
            current.add(SymbolCategory(trimmed, icon.ifBlank { "★" }, emptyList(), isCustom = true))
            saveCustomCategories(context, current)
            return true
        }
        return false
    }

    /**
     * Deletes a custom-named category.
     */
    fun deleteCategory(context: Context, name: String): Boolean {
        val current = getCustomCategories(context).toMutableList()
        if (current.size <= 1) {
            // Keep at least one custom category, just clear its symbols
            val first = current[0]
            current[0] = first.copy(symbols = emptyList())
            saveCustomCategories(context, current)
            return true
        }
        val removed = current.removeAll { it.name.equals(name, ignoreCase = true) }
        if (removed) {
            saveCustomCategories(context, current)
        }
        return removed
    }

    /**
     * Adds a symbol to a specific custom-named category.
     */
    fun addSymbolToCategory(context: Context, categoryName: String, symbol: String): Boolean {
        val trimmed = symbol.trim()
        if (trimmed.isEmpty()) return false
        val current = getCustomCategories(context).toMutableList()
        val index = current.indexOfFirst { it.name.equals(categoryName, ignoreCase = true) }
        if (index >= 0) {
            val target = current[index]
            if (!target.symbols.contains(trimmed)) {
                val updatedSymbols = listOf(trimmed) + target.symbols // add to front
                current[index] = target.copy(symbols = updatedSymbols)
                saveCustomCategories(context, current)
                return true
            }
        } else {
            // Create the category if not existing
            val newCat = SymbolCategory(categoryName, "★", listOf(trimmed), isCustom = true)
            current.add(newCat)
            saveCustomCategories(context, current)
            return true
        }
        return false
    }

    /**
     * Removes a symbol from a specific custom-named category.
     */
    fun removeSymbolFromCategory(context: Context, categoryName: String, symbol: String): Boolean {
        val current = getCustomCategories(context).toMutableList()
        val index = current.indexOfFirst { it.name.equals(categoryName, ignoreCase = true) }
        if (index >= 0) {
            val target = current[index]
            val updatedSymbols = target.symbols.filter { it != symbol }
            current[index] = target.copy(symbols = updatedSymbols)
            saveCustomCategories(context, current)
            return true
        }
        return false
    }

    // --- Backward Compatibility methods ---
    fun getCustomSymbols(context: Context): List<String> {
        return getCustomCategories(context).firstOrNull()?.symbols ?: DEFAULT_CUSTOM_SYMBOLS
    }

    fun addCustomSymbol(context: Context, symbol: String): Boolean {
        val firstCatName = getCustomCategories(context).firstOrNull()?.name ?: "My Symbols"
        return addSymbolToCategory(context, firstCatName, symbol)
    }

    fun removeCustomSymbol(context: Context, symbol: String): Boolean {
        val current = getCustomCategories(context).toMutableList()
        var removedAny = false
        for (i in current.indices) {
            val updated = current[i].symbols.filter { it != symbol }
            if (updated.size != current[i].symbols.size) {
                current[i] = current[i].copy(symbols = updated)
                removedAny = true
            }
        }
        if (removedAny) saveCustomCategories(context, current)
        return removedAny
    }

    fun resetToDefaults(context: Context) {
        val defaultList = listOf(SymbolCategory("My Symbols", "★", DEFAULT_CUSTOM_SYMBOLS, isCustom = true))
        saveCustomCategories(context, defaultList)
    }

    private fun getLegacySymbols(context: Context): List<String> {
        val prefs = getPrefs(context)
        val jsonStr = prefs.getString(KEY_CUSTOM_SYMBOLS_LEGACY, null) ?: return DEFAULT_CUSTOM_SYMBOLS
        return try {
            val jsonArray = JSONArray(jsonStr)
            val list = mutableListOf<String>()
            for (i in 0 until jsonArray.length()) {
                val item = jsonArray.optString(i)
                if (item.isNotBlank()) list.add(item)
            }
            if (list.isEmpty()) DEFAULT_CUSTOM_SYMBOLS else list
        } catch (_: Exception) {
            DEFAULT_CUSTOM_SYMBOLS
        }
    }

    /**
     * Returns all category tabs: User's custom-named categories first, then the built-in packs.
     */
    fun getAllCategories(context: Context): List<SymbolCategory> {
        val customCats = getCustomCategories(context)
        val presets = listOf(
            SymbolCategory("Math", "±", listOf(
                "+", "-", "×", "÷", "=", "≠", "≈", "±", "√", "∞",
                "π", "∑", "∫", "≤", "≥", "%", "‰", "°", "′", "″",
                "∂", "∆", "∈", "∉", "∩", "∪", "⊂", "⊃", "∧", "∨",
                "¬", "∝", "∠", "⊥", "∴", "∵", "≡", "⊕", "⊗", "∅"
            )),
            SymbolCategory("Arrows", "➔", listOf(
                "←", "→", "↑", "↓", "↔", "↕", "↖", "↗", "↘", "↙",
                "⇐", "⇒", "⇔", "➔", "➜", "➤", "▲", "▼", "◄", "►",
                "«", "»", "◀", "▶", "▲", "▼", "⇦", "⇨", "⇧", "⇩"
            )),
            SymbolCategory("Currency", "$", listOf(
                "$", "€", "₹", "£", "¥", "₿", "¢", "₽", "₩", "₴",
                "₺", "₱", "₫", "₸", "元", "CHF", "د.إ", "﷼", "₪", "฿"
            )),
            SymbolCategory("Shapes", "◆", listOf(
                "★", "☆", "✦", "✧", "✪", "✫", "◆", "◇", "■", "□",
                "●", "○", "▲", "△", "▼", "▽", "♦", "♥", "♠", "♣",
                "✔", "✖", "❤", "✦", "✿", "❀", "❈", "❖", "✹", "☀", "☁", "☂"
            )),
            SymbolCategory("Quotes", "«»", listOf(
                "«", "»", "‹", "›", "“", "”", "‘", "’", "„", "‟",
                "「", "」", "『", "』", "【", "】", "〔", "〕", "《", "》",
                "·", "•", "—", "–", "…", "¶", "§", "†", "‡", "№"
            )),
            SymbolCategory("Kaomoji", "(^^)", listOf(
                "(⁠•⁠‿⁠•⁠)", "(⁠^⁠^⁠)", "(⁠◠⁠‿⁠◕⁠)", "¯\\_(ツ)_/¯",
                "(⁠╯⁠°⁠□⁠°⁠）⁠╯⁠︵⁠ ⁠┻⁠━⁠┻", "(⁠◕⁠ᴗ⁠◕⁠✿⁠)", "(⁠｡⁠•̀⁠ᴗ⁠-⁠)⁠✧",
                "(⁠づ⁠￣⁠ ⁠³⁠￣⁠)⁠づ", "(⁠*⁠_⁠*⁠)", "ಠ_ಠ", "ʕ•ᴥ•ʔ",
                "(⁠≧⁠▽⁠≦⁠)", "(⁠•⁠ө⁠•⁠)⁠♡", "ლ(ಠ益ಠლ)", "(⁠´⁠ε⁠｀⁠ ⁠)",
                "(⁠・⁠o⁠・⁠)", "(⁠-⁠_⁠-⁠;⁠)", "(⁠~⁠_⁠~⁠;⁠)", "(⁠ﾉ⁠◕⁠ヮ⁠◕⁠)⁠ﾉ⁠*⁠:⁠・ﾟ⁠✧"
            ))
        )
        return customCats + presets
    }
}
