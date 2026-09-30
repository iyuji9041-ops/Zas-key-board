package com.example

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context

/**
 * Pro Clipboard Manager & Privacy Guard:
 * - Persists copied clips with Room DAO pattern via [ClipboardDatabase]
 * - Supports Pinning items permanently at the top
 * - Password Guard: Pauses history logging in password fields
 * - OTP Auto-Expire: Auto-expires 4-8 digit OTPs after 60 seconds
 * - Anti-Resurrection Blacklist: Deleted items cannot be resurrected by system clipboard
 */
object ClipboardHistoryHelper {

    const val MAX_HISTORY_ITEMS = 30
    private const val OTP_EXPIRY_MS = 60000L // 60 seconds

    private const val PREFS_BLACKLIST = "clipboard_blacklist"
    private const val KEY_DELETED_TEXTS = "deleted_texts"

    @Volatile
    var isPasswordGuardActive: Boolean = false

    private fun getDao(context: Context): ClipboardDao {
        return ClipboardDatabase.getInstance(context).clipboardDao
    }

    private fun getBlacklist(context: Context): MutableSet<String> {
        return try {
            val prefs = context.getSharedPreferences(PREFS_BLACKLIST, Context.MODE_PRIVATE)
            prefs.getStringSet(KEY_DELETED_TEXTS, emptySet())?.toMutableSet() ?: mutableSetOf()
        } catch (_: Exception) {
            mutableSetOf()
        }
    }

    private fun saveBlacklist(context: Context, set: Set<String>) {
        try {
            val prefs = context.getSharedPreferences(PREFS_BLACKLIST, Context.MODE_PRIVATE)
            prefs.edit().putStringSet(KEY_DELETED_TEXTS, set).apply()
        } catch (_: Exception) {}
    }

    /**
     * Determines if a copied text appears to be an authentication OTP or 2FA code.
     */
    fun isOtpCode(text: String): Boolean {
        val trimmed = text.trim()
        if (trimmed.matches(Regex("^[0-9]{4,8}$"))) return true
        if (trimmed.length <= 12 && trimmed.contains(Regex("(OTP|code|verification|passcode)", RegexOption.IGNORE_CASE))) {
            return true
        }
        return false
    }

    /**
     * Returns the list of recent clipboard entities (sorted by pinned first, then newest).
     * Purges expired OTP codes automatically.
     */
    fun getRecentEntities(context: Context): List<ClipboardEntity> {
        val dao = getDao(context)
        // Auto-purge any OTP codes older than 60 seconds
        try {
            dao.purgeExpiredOtps(OTP_EXPIRY_MS)
        } catch (_: Exception) {}

        val blacklist = getBlacklist(context)

        // Check active system clipboard if not password guard
        if (!isPasswordGuardActive) {
            try {
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                if (clipboard?.hasPrimaryClip() == true) {
                    val clipItem = clipboard.primaryClip?.getItemAt(0)?.text?.toString()?.trim()
                    if (!clipItem.isNullOrEmpty() && !blacklist.contains(clipItem)) {
                        // Insert system clip into DB if not already present
                        val isOtp = isOtpCode(clipItem)
                        dao.insert(clipItem, isOtp)
                    }
                }
            } catch (_: Exception) {}
        }

        val allItems = try {
            dao.getAll().filter { !blacklist.contains(it.text) }
        } catch (_: Exception) {
            emptyList()
        }

        return allItems.take(MAX_HISTORY_ITEMS)
    }

    /**
     * Convenience method returning only strings for backward compatibility.
     */
    fun getRecentClips(context: Context): List<String> {
        return getRecentEntities(context).map { it.text }
    }

    /**
     * Adds a new string to the top of the clipboard history database.
     * Blocked if Password Guard is currently active.
     */
    fun saveClip(context: Context, text: String, isPasswordMode: Boolean = false) {
        if (isPasswordMode || isPasswordGuardActive) return
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return

        // Remove from blacklist if user explicitly re-copied it
        val blacklist = getBlacklist(context)
        if (blacklist.remove(trimmed)) {
            saveBlacklist(context, blacklist)
        }

        val isOtp = isOtpCode(trimmed)
        try {
            getDao(context).insert(trimmed, isOtp)
        } catch (_: Exception) {}
    }

    /**
     * Toggles the pinned status of a clipboard item.
     */
    fun togglePin(context: Context, id: Long, isPinned: Boolean) {
        try {
            getDao(context).togglePin(id, isPinned)
        } catch (_: Exception) {}
    }

    /**
     * Removes a specific item by ID and text permanently.
     */
    fun removeItem(context: Context, id: Long, text: String) {
        val trimmed = text.trim()
        try {
            getDao(context).delete(id)
        } catch (_: Exception) {}

        // Clear active system clipboard if it matches
        try {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            if (clipboard?.hasPrimaryClip() == true) {
                val current = clipboard.primaryClip?.getItemAt(0)?.text?.toString()?.trim()
                if (current == trimmed) {
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                        clipboard.clearPrimaryClip()
                    } else {
                        clipboard.setPrimaryClip(ClipData.newPlainText("", ""))
                    }
                }
            }
        } catch (_: Exception) {}

        if (trimmed.isNotEmpty()) {
            val blacklist = getBlacklist(context)
            blacklist.add(trimmed)
            saveBlacklist(context, blacklist)
        }
    }

    /**
     * Removes by text (for backwards compatibility).
     */
    fun removeClip(context: Context, text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        try {
            getDao(context).deleteByText(trimmed)
        } catch (_: Exception) {}

        try {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            if (clipboard?.hasPrimaryClip() == true) {
                val current = clipboard.primaryClip?.getItemAt(0)?.text?.toString()?.trim()
                if (current == trimmed) {
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                        clipboard.clearPrimaryClip()
                    } else {
                        clipboard.setPrimaryClip(ClipData.newPlainText("", ""))
                    }
                }
            }
        } catch (_: Exception) {}

        val blacklist = getBlacklist(context)
        blacklist.add(trimmed)
        saveBlacklist(context, blacklist)
    }

    /**
     * Instantly flushes and clears all saved clipboard history.
     */
    fun clearHistory(context: Context) {
        try {
            getDao(context).clearAll()
        } catch (_: Exception) {}

        try {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                clipboard?.clearPrimaryClip()
            } else {
                clipboard?.setPrimaryClip(ClipData.newPlainText("", ""))
            }
        } catch (_: Exception) {}

        try {
            context.getSharedPreferences(PREFS_BLACKLIST, Context.MODE_PRIVATE)
                .edit().clear().apply()
        } catch (_: Exception) {}
    }

    /**
     * Sets the active system clipboard text and saves it to local database.
     */
    fun copyToSystemClipboard(context: Context, text: String) {
        try {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            val clip = ClipData.newPlainText("Copied Text", text)
            clipboard?.setPrimaryClip(clip)
            saveClip(context, text)
        } catch (_: Exception) {}
    }
}
