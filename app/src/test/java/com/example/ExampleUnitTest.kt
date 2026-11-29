package com.example

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun `test resolveSwipeDirection beneath threshold returns CENTER`() {
        assertEquals(SwipeDirection.CENTER, resolveSwipeDirection(0f, 0f, 40f))
        assertEquals(SwipeDirection.CENTER, resolveSwipeDirection(20f, 20f, 40f)) // hypot ~28.28 < 40
        assertEquals(SwipeDirection.CENTER, resolveSwipeDirection(-15f, 10f, 40f))
    }

    @Test
    fun `test resolveSwipeDirection 4 corner states`() {
        val threshold = 36f

        // TOP_LEFT: dx < 0, dy < 0
        assertEquals(SwipeDirection.TOP_LEFT, resolveSwipeDirection(-50f, -50f, threshold))

        // TOP_RIGHT: dx >= 0, dy < 0
        assertEquals(SwipeDirection.TOP_RIGHT, resolveSwipeDirection(50f, -50f, threshold))

        // BOTTOM_LEFT: dx < 0, dy >= 0
        assertEquals(SwipeDirection.BOTTOM_LEFT, resolveSwipeDirection(-50f, 50f, threshold))

        // BOTTOM_RIGHT: dx >= 0, dy >= 0
        assertEquals(SwipeDirection.BOTTOM_RIGHT, resolveSwipeDirection(50f, 50f, threshold))
    }

    @Test
    fun `test KeyItem character resolution with and without shift`() {
        val key = KeyItem(
            center = "q",
            topLeft = "1",
            topRight = "!",
            bottomLeft = "[",
            bottomRight = "{"
        )

        // Normal lowercase
        assertEquals("q", key.resolveCharacter(SwipeDirection.CENTER, isShifted = false))
        assertEquals("1", key.resolveCharacter(SwipeDirection.TOP_LEFT, isShifted = false))
        assertEquals("!", key.resolveCharacter(SwipeDirection.TOP_RIGHT, isShifted = false))
        assertEquals("[", key.resolveCharacter(SwipeDirection.BOTTOM_LEFT, isShifted = false))
        assertEquals("{", key.resolveCharacter(SwipeDirection.BOTTOM_RIGHT, isShifted = false))
        assertEquals("q", key.resolveCharacter(SwipeDirection.UP, isShifted = false))

        // Shifted (Center becomes uppercase Q; numbers and brackets remain unchanged)
        assertEquals("Q", key.resolveCharacter(SwipeDirection.CENTER, isShifted = true))
        assertEquals("1", key.resolveCharacter(SwipeDirection.TOP_LEFT, isShifted = true))
    }

    @Test
    fun `test keyboard theme color schemes properties`() {
        val light = KeyboardColorScheme.fromMode(KeyboardThemeMode.LIGHT)
        val dark = KeyboardColorScheme.fromMode(KeyboardThemeMode.DARK)
        val oled = KeyboardColorScheme.fromMode(KeyboardThemeMode.AMOLED_BLACK)

        assertEquals(KeyboardThemeMode.FROST_LIGHT, light.mode)
        assertEquals(KeyboardThemeMode.SLATE_DARK, dark.mode)
        assertEquals(KeyboardThemeMode.AMOLED_BLACK, oled.mode)

        // OLED pitch-black background
        assertEquals(androidx.compose.ui.graphics.Color(0xFF000000), oled.surfaceBackground)

        // Light mode clean paper key background
        assertEquals(androidx.compose.ui.graphics.Color(0xFFFFFFFF), light.keyBackgroundNormal)

        // Dark mode slate background
        assertEquals(androidx.compose.ui.graphics.Color(0xFF181B22), dark.surfaceBackground)
    }

    @Test
    fun `test KeyAction sealed interface hierarchy`() {
        val actions: List<KeyAction> = listOf(
            KeyAction.Undo,
            KeyAction.Redo,
            KeyAction.ToggleNumberRow,
            KeyAction.CommitText("a"),
            KeyAction.Backspace(deleteWord = true)
        )
        assertEquals(5, actions.size)
        assertEquals(KeyAction.Undo, actions[0])
        assertEquals(KeyAction.Redo, actions[1])
        assertEquals(KeyAction.ToggleNumberRow, actions[2])
    }
}
