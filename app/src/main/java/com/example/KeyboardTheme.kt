package com.example

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * User-selectable Keyboard Theme Modes:
 * 1. AMOLED Pitch Black
 * 2. Cyber Neon
 * 3. Slate Dark
 * 4. Frost Light
 */
enum class KeyboardThemeMode(val displayName: String, val description: String) {
    AMOLED_BLACK(
        displayName = "AMOLED Pitch Black",
        description = "True pitch-black canvas with neon accents for zero power on OLEDs"
    ),
    CYBER_NEON(
        displayName = "Cyber Neon",
        description = "Deep night canvas with electric cyan and neon magenta hacker glow"
    ),
    SLATE_DARK(
        displayName = "Slate Dark",
        description = "Clean matte charcoal developer aesthetic with cool teal highlights"
    ),
    FROST_LIGHT(
        displayName = "Frost Light",
        description = "Ultra-clean crisp light mode with high-contrast slate keys"
    ),

    // Backward-compatibility aliases
    CYBER_DARK(
        displayName = "Cyber Neon",
        description = "Deep cyber canvas with neon accents"
    ),
    SLATE(
        displayName = "Slate Dark",
        description = "Clean matte charcoal aesthetic"
    ),
    DARK(
        displayName = "Slate Dark",
        description = "Dark theme"
    ),
    LIGHT(
        displayName = "Frost Light",
        description = "Crisp light theme"
    )
}

/**
 * One-Handed Thumb Ergonomic Modes:
 * Full-Width, Left-Handed, Right-Handed.
 */
enum class OneHandedMode(val displayName: String) {
    FULL_WIDTH("Full Width"),
    LEFT_HANDED("Left Handed"),
    RIGHT_HANDED("Right Handed")
}

/**
 * Dynamic styling and color scheme for the keyboard and its keys.
 */
@Immutable
data class KeyboardColorScheme(
    val mode: KeyboardThemeMode,
    val surfaceBackground: Color,
    val keyBackgroundNormal: Color,
    val keyBackgroundPressed: Color,
    val keyBackgroundModifierActive: Color,
    val keyBorderColor: Color,
    val keyBorderActiveColor: Color,
    val textCenterNormal: Color,
    val textCenterActive: Color,
    val textCornerNormal: Color,
    val textCornerHighlight: Color,
    val isLight: Boolean = false,
    val keyCornerRadius: Dp = 7.dp,
    val keyBorderWidth: Dp = 1.dp
) {
    companion object {
        val OledBlack = KeyboardColorScheme(
            mode = KeyboardThemeMode.AMOLED_BLACK,
            surfaceBackground = Color(0xFF000000),
            keyBackgroundNormal = Color(0xFF111115),
            keyBackgroundPressed = Color(0xFF22242D),
            keyBackgroundModifierActive = Color(0xFF00E5FF),
            keyBorderColor = Color(0xFF1E212B),
            keyBorderActiveColor = Color(0xFF00E5FF),
            textCenterNormal = Color(0xFFF8FAFC),
            textCenterActive = Color(0xFFFFFFFF),
            textCornerNormal = Color(0xFF94A3B8),
            textCornerHighlight = Color(0xFF00E5FF)
        )

        val CyberNeon = KeyboardColorScheme(
            mode = KeyboardThemeMode.CYBER_NEON,
            surfaceBackground = Color(0xFF090A10),
            keyBackgroundNormal = Color(0xFF131622),
            keyBackgroundPressed = Color(0xFF24293D),
            keyBackgroundModifierActive = Color(0xFFFF007F),
            keyBorderColor = Color(0xFF22283D),
            keyBorderActiveColor = Color(0xFF00F0FF),
            textCenterNormal = Color(0xFFE2E8F0),
            textCenterActive = Color(0xFFFFFFFF),
            textCornerNormal = Color(0xFF818CF8),
            textCornerHighlight = Color(0xFF00F0FF)
        )

        val SlateDark = KeyboardColorScheme(
            mode = KeyboardThemeMode.SLATE_DARK,
            surfaceBackground = Color(0xFF181B22),
            keyBackgroundNormal = Color(0xFF222733),
            keyBackgroundPressed = Color(0xFF333B4D),
            keyBackgroundModifierActive = Color(0xFF14B8A6),
            keyBorderColor = Color(0xFF323B4E),
            keyBorderActiveColor = Color(0xFF2DD4BF),
            textCenterNormal = Color(0xFFE2E8F0),
            textCenterActive = Color(0xFFFFFFFF),
            textCornerNormal = Color(0xFF94A3B8),
            textCornerHighlight = Color(0xFF2DD4BF)
        )

        val FrostLight = KeyboardColorScheme(
            mode = KeyboardThemeMode.FROST_LIGHT,
            surfaceBackground = Color(0xFFE2E8F0),
            keyBackgroundNormal = Color(0xFFFFFFFF),
            keyBackgroundPressed = Color(0xFFCBD5E1),
            keyBackgroundModifierActive = Color(0xFF2563EB),
            keyBorderColor = Color(0xFFCBD5E1),
            keyBorderActiveColor = Color(0xFF2563EB),
            textCenterNormal = Color(0xFF0F172A),
            textCenterActive = Color(0xFFFFFFFF),
            textCornerNormal = Color(0xFF64748B),
            textCornerHighlight = Color(0xFF2563EB),
            isLight = true
        )

        fun fromMode(mode: KeyboardThemeMode): KeyboardColorScheme = when (mode) {
            KeyboardThemeMode.AMOLED_BLACK -> OledBlack
            KeyboardThemeMode.CYBER_NEON, KeyboardThemeMode.CYBER_DARK -> CyberNeon
            KeyboardThemeMode.SLATE_DARK, KeyboardThemeMode.SLATE, KeyboardThemeMode.DARK -> SlateDark
            KeyboardThemeMode.FROST_LIGHT, KeyboardThemeMode.LIGHT -> FrostLight
        }
    }
}

/**
 * CompositionLocal providing active keyboard colors down the Compose hierarchy.
 */
val LocalKeyboardColors = staticCompositionLocalOf { KeyboardColorScheme.OledBlack }

/**
 * Shared preferences manager for persisting the user's keyboard settings:
 * Themes, Key Height, Sensitivity, Haptic Feedback, Number Row, One-Handed Mode, and Font Mode.
 */
object KeyboardPreferences {
    private const val PREFS_NAME = "com.zaswix.edition_preferences"
    private const val KEY_THEME_MODE = "keyboard_theme_mode"
    private const val KEY_SHOW_NUMBER_ROW = "keyboard_show_number_row"
    private const val KEY_KEY_HEIGHT = "keyboard_key_height"
    private const val KEY_SWIPE_SENSITIVITY = "keyboard_swipe_sensitivity"
    private const val KEY_HAPTIC_ENABLED = "keyboard_haptic_enabled"
    private const val KEY_HAPTIC_STRENGTH = "keyboard_haptic_strength" // 0=Off, 1=Low, 2=Medium, 3=High
    private const val KEY_ONE_HANDED_MODE = "keyboard_one_handed_mode"
    private const val KEY_UNICODE_FONT_MODE = "keyboard_unicode_font_mode"
    private const val KEY_KEY_REPEAT_ENABLED = "keyboard_key_repeat_enabled"
    private const val KEY_CIRCLE_GESTURES_ENABLED = "keyboard_circle_gestures_enabled"
    private const val KEY_SLIDER_SENSITIVITY = "keyboard_slider_sensitivity"

    const val DEFAULT_KEY_HEIGHT = 70
    const val DEFAULT_SWIPE_SENSITIVITY = 34f
    const val DEFAULT_SLIDER_SENSITIVITY_PCT = 30

    private fun getPrefs(context: Context): SharedPreferences {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    fun getThemeMode(context: Context): KeyboardThemeMode {
        val name = getPrefs(context).getString(KEY_THEME_MODE, KeyboardThemeMode.AMOLED_BLACK.name)
        return try {
            KeyboardThemeMode.valueOf(name ?: KeyboardThemeMode.AMOLED_BLACK.name)
        } catch (_: Exception) {
            KeyboardThemeMode.AMOLED_BLACK
        }
    }

    fun setThemeMode(context: Context, mode: KeyboardThemeMode) {
        getPrefs(context).edit().putString(KEY_THEME_MODE, mode.name).apply()
    }

    fun isNumberRowEnabled(context: Context): Boolean {
        return getPrefs(context).getBoolean(KEY_SHOW_NUMBER_ROW, false)
    }

    fun setNumberRowEnabled(context: Context, enabled: Boolean) {
        getPrefs(context).edit().putBoolean(KEY_SHOW_NUMBER_ROW, enabled).apply()
    }

    fun getKeyHeight(context: Context): Int {
        return getPrefs(context).getInt(KEY_KEY_HEIGHT, DEFAULT_KEY_HEIGHT)
    }

    fun setKeyHeight(context: Context, heightDp: Int) {
        getPrefs(context).edit().putInt(KEY_KEY_HEIGHT, heightDp).apply()
    }

    fun getSwipeSensitivity(context: Context): Float {
        return getPrefs(context).getFloat(KEY_SWIPE_SENSITIVITY, DEFAULT_SWIPE_SENSITIVITY)
    }

    fun setSwipeSensitivity(context: Context, thresholdPx: Float) {
        getPrefs(context).edit().putFloat(KEY_SWIPE_SENSITIVITY, thresholdPx).apply()
    }

    fun isHapticEnabled(context: Context): Boolean {
        return getPrefs(context).getBoolean(KEY_HAPTIC_ENABLED, true)
    }

    fun setHapticEnabled(context: Context, enabled: Boolean) {
        getPrefs(context).edit().putBoolean(KEY_HAPTIC_ENABLED, enabled).apply()
    }

    fun getHapticStrength(context: Context): Int {
        return getPrefs(context).getInt(KEY_HAPTIC_STRENGTH, 2)
    }

    fun setHapticStrength(context: Context, strength: Int) {
        getPrefs(context).edit().putInt(KEY_HAPTIC_STRENGTH, strength).apply()
    }

    fun getOneHandedMode(context: Context): OneHandedMode {
        val name = getPrefs(context).getString(KEY_ONE_HANDED_MODE, OneHandedMode.FULL_WIDTH.name)
        return try {
            OneHandedMode.valueOf(name ?: OneHandedMode.FULL_WIDTH.name)
        } catch (_: Exception) {
            OneHandedMode.FULL_WIDTH
        }
    }

    fun setOneHandedMode(context: Context, mode: OneHandedMode) {
        getPrefs(context).edit().putString(KEY_ONE_HANDED_MODE, mode.name).apply()
    }

    fun getUnicodeFontMode(context: Context): UnicodeFontConverter.UnicodeFontMode {
        val name = getPrefs(context).getString(KEY_UNICODE_FONT_MODE, UnicodeFontConverter.UnicodeFontMode.NORMAL.name)
        return try {
            UnicodeFontConverter.UnicodeFontMode.valueOf(name ?: UnicodeFontConverter.UnicodeFontMode.NORMAL.name)
        } catch (_: Exception) {
            UnicodeFontConverter.UnicodeFontMode.NORMAL
        }
    }

    fun setUnicodeFontMode(context: Context, mode: UnicodeFontConverter.UnicodeFontMode) {
        getPrefs(context).edit().putString(KEY_UNICODE_FONT_MODE, mode.name).apply()
    }

    fun isKeyRepeatEnabled(context: Context): Boolean {
        return getPrefs(context).getBoolean(KEY_KEY_REPEAT_ENABLED, true)
    }

    fun setKeyRepeatEnabled(context: Context, enabled: Boolean) {
        getPrefs(context).edit().putBoolean(KEY_KEY_REPEAT_ENABLED, enabled).apply()
    }

    fun isCircleGesturesEnabled(context: Context): Boolean {
        return getPrefs(context).getBoolean(KEY_CIRCLE_GESTURES_ENABLED, true)
    }

    fun setCircleGesturesEnabled(context: Context, enabled: Boolean) {
        getPrefs(context).edit().putBoolean(KEY_CIRCLE_GESTURES_ENABLED, enabled).apply()
    }

    fun getSliderSensitivity(context: Context): Float {
        val pct = getPrefs(context).getInt(KEY_SLIDER_SENSITIVITY, DEFAULT_SLIDER_SENSITIVITY_PCT)
        return (pct.coerceIn(10, 100) / 100f)
    }

    fun setSliderSensitivityPct(context: Context, pct: Int) {
        getPrefs(context).edit().putInt(KEY_SLIDER_SENSITIVITY, pct.coerceIn(10, 100)).apply()
    }

    fun resetAll(context: Context) {
        getPrefs(context).edit()
            .putString(KEY_THEME_MODE, KeyboardThemeMode.AMOLED_BLACK.name)
            .putBoolean(KEY_SHOW_NUMBER_ROW, false)
            .putInt(KEY_KEY_HEIGHT, DEFAULT_KEY_HEIGHT)
            .putFloat(KEY_SWIPE_SENSITIVITY, DEFAULT_SWIPE_SENSITIVITY)
            .putBoolean(KEY_HAPTIC_ENABLED, true)
            .putString(KEY_ONE_HANDED_MODE, OneHandedMode.FULL_WIDTH.name)
            .putString(KEY_UNICODE_FONT_MODE, UnicodeFontConverter.UnicodeFontMode.NORMAL.name)
            .putBoolean(KEY_KEY_REPEAT_ENABLED, true)
            .putBoolean(KEY_CIRCLE_GESTURES_ENABLED, true)
            .putInt(KEY_SLIDER_SENSITIVITY, DEFAULT_SLIDER_SENSITIVITY_PCT)
            .apply()
    }

    fun registerListener(context: Context, listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        getPrefs(context).registerOnSharedPreferenceChangeListener(listener)
    }

    fun unregisterListener(context: Context, listener: SharedPreferences.OnSharedPreferenceChangeListener) {
        getPrefs(context).unregisterOnSharedPreferenceChangeListener(listener)
    }
}
