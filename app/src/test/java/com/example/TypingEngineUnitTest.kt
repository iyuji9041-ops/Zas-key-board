package com.example

import android.view.KeyEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class TypingEngineUnitTest {

    private class FakeScheduler : PointerScheduler {
        private data class Scheduled(val what: Int, val runAt: Long, val task: () -> Unit)
        private val queue = mutableListOf<Scheduled>()
        var currentTimeMs: Long = 1000L

        override fun schedule(what: Int, delayMs: Long, task: () -> Unit) {
            cancel(what)
            queue.add(Scheduled(what, currentTimeMs + delayMs, task))
        }

        override fun cancel(what: Int) {
            queue.removeAll { it.what == what }
        }

        override fun cancelAll() {
            queue.clear()
        }

        fun advanceBy(ms: Long) {
            val target = currentTimeMs + ms
            while (true) {
                val next = queue.filter { it.runAt <= target }.minByOrNull { it.runAt } ?: break
                queue.remove(next)
                currentTimeMs = next.runAt
                next.task()
            }
            currentTimeMs = target
        }
    }

    private class RecordingListener : PointerEngineListener {
        var modifiers = ActiveModifierFlags()
        var shiftLocked = false
        val committed = mutableListOf<Pair<KeyAction, ActiveModifierFlags>>()
        val sliderSteps = mutableListOf<Triple<SliderKind, Int, ActiveModifierFlags>>()
        var sliderStarted: SliderKind? = null
        var sliderEnded: SliderKind? = null
        var haptics = 0

        override fun onModifiersChanged(modifiers: ActiveModifierFlags, shiftLocked: Boolean) {
            this.modifiers = modifiers
            this.shiftLocked = shiftLocked
        }

        override fun onKeyVisualChanged(
            highlightedKeyId: String?,
            activeSlot: Int?,
            pressedKeyIds: Set<String>
        ) = Unit

        override fun onHapticFeedback() {
            haptics++
        }

        override fun onCommitAction(
            action: KeyAction,
            modifiers: ActiveModifierFlags,
            isLongPressRepeat: Boolean
        ) {
            committed.add(action to modifiers)
        }

        override fun onSliderStart(kind: SliderKind) {
            sliderStarted = kind
        }

        override fun onSliderStep(kind: SliderKind, steps: Int, modifiers: ActiveModifierFlags) {
            sliderSteps.add(Triple(kind, steps, modifiers))
        }

        override fun onSliderEnd(kind: SliderKind) {
            sliderEnded = kind
        }
    }

    @Test
    fun `test 16-sector direction and DIRECTION_TO_INDEX mapping for all sectors`() {
        val expectedSlots = intArrayOf(7, 2, 2, 6, 6, 4, 4, 8, 8, 3, 3, 5, 5, 1, 1, 7)
        assertEquals(16, PointerEngine.DIRECTION_TO_INDEX.size)
        for (i in 0 until 16) {
            assertEquals(expectedSlots[i], PointerEngine.DIRECTION_TO_INDEX[i])
        }

        // Cardinal directions: 0=up, 4=right, 8=down, 12=left
        assertEquals(0, PointerEngine.computeSector16(0f, -100f))
        assertEquals(4, PointerEngine.computeSector16(100f, 0f))
        assertEquals(8, PointerEngine.computeSector16(0f, 100f))
        assertEquals(12, PointerEngine.computeSector16(-100f, 0f))

        // Diagonals
        assertEquals(2, PointerEngine.computeSector16(100f, -100f))
        assertEquals(6, PointerEngine.computeSector16(100f, 100f))
        assertEquals(10, PointerEngine.computeSector16(-100f, 100f))
        assertEquals(14, PointerEngine.computeSector16(-100f, -100f))
    }

    @Test
    fun `test nearestSlotForDirection fallback and slider +-1 sector constraint`() {
        val cornerOnlyKey = KeyItem(
            center = "q",
            topLeft = "1",
            topRight = "~",
            bottomLeft = "Esc"
        )
        // Sector 0 (north=7 is null) -> offset +1 (sector 1 -> slot 2 = NE '~')
        assertEquals(2, PointerEngine.nearestSlotForDirection(cornerOnlyKey, 0))
        // Sector 15 (north=7 is null) -> offset -1 (sector 14 -> slot 1 = NW '1')
        assertEquals(1, PointerEngine.nearestSlotForDirection(cornerOnlyKey, 15))
        // Sector 4 (east=6 is null) -> offset -2 (sector 2 -> slot 2 = NE '~')
        assertEquals(2, PointerEngine.nearestSlotForDirection(cornerOnlyKey, 4))

        val spaceSliderKey = KeyItem(
            center = " ",
            slotActions = mapOf(
                0 to KeySlotBehavior.Text(" "),
                5 to KeySlotBehavior.Slider(SliderKind.CURSOR_LEFT),
                6 to KeySlotBehavior.Slider(SliderKind.CURSOR_RIGHT)
            )
        )
        // Sector 12 (W) and sector 13 (+1 from W) accept slider slot 5
        assertEquals(5, PointerEngine.nearestSlotForDirection(spaceSliderKey, 12))
        assertEquals(5, PointerEngine.nearestSlotForDirection(spaceSliderKey, 13))
        // Sector 0 (straight up) is > +-1 sectors from W/E, so slider is NOT selected
        assertEquals(0, PointerEngine.nearestSlotForDirection(spaceSliderKey, 0))
    }

    @Test
    fun `test latch lock hold and rollover transitions`() {
        val scheduler = FakeScheduler()
        val listener = RecordingListener()
        val engine = PointerEngine(scheduler, listener) { scheduler.currentTimeMs }
        engine.unitKeyWidthPx = 100f

        val shiftKey = KeyItem(
            center = "⇧",
            specialLabel = "Shift",
            isModifierKey = true,
            slotActions = mapOf(0 to KeySlotBehavior.Modifier(EngineModifier.SHIFT))
        )
        val keyA = KeyItem(center = "a")
        val keyB = KeyItem(center = "b")

        engine.registerKey(RegisteredKey("shift", shiftKey, KeyBounds(0f, 0f, 100f, 100f)))
        engine.registerKey(RegisteredKey("a", keyA, KeyBounds(100f, 0f, 200f, 100f)))
        engine.registerKey(RegisteredKey("b", keyB, KeyBounds(200f, 0f, 300f, 100f)))

        // 1. Single tap Shift -> latched for NEXT key only
        engine.onPointerDown(1L, 50f, 50f)
        assertTrue(listener.modifiers.shift)
        engine.onPointerUp(1L)
        assertTrue(listener.modifiers.shift)
        assertFalse(listener.shiftLocked)

        // Rollover: press 'a' then press 'b' while 'a' is down -> 'a' gets Shift, 'b' does NOT
        engine.onPointerDown(2L, 150f, 50f)
        engine.onPointerDown(3L, 250f, 50f)
        engine.onPointerUp(3L) // 'b' up while 'a' was down earlier
        engine.onPointerUp(2L) // 'a' up
        assertEquals(KeyAction.CommitText("b"), listener.committed[0].first)
        assertEquals(KeyAction.CommitText("A"), listener.committed[1].first)
        assertFalse(listener.modifiers.shift)

        // 2. Double tap Shift -> locked until tapped again
        listener.committed.clear()
        engine.onPointerDown(4L, 50f, 50f)
        engine.onPointerUp(4L)
        scheduler.advanceBy(150L)
        engine.onPointerDown(5L, 50f, 50f)
        engine.onPointerUp(5L)
        assertTrue(listener.shiftLocked)
        assertTrue(listener.modifiers.shift)

        // Tap once more -> unlocks
        engine.onPointerDown(6L, 50f, 50f)
        engine.onPointerUp(6L)
        assertFalse(listener.shiftLocked)
        assertFalse(listener.modifiers.shift)

        // 3. Long press Shift (600 ms) -> locked
        engine.onPointerDown(7L, 50f, 50f)
        scheduler.advanceBy(600L)
        assertTrue(listener.shiftLocked)
        engine.onPointerUp(7L)
        assertTrue(listener.shiftLocked)

        // Clear lock
        engine.onPointerDown(8L, 50f, 50f)
        engine.onPointerUp(8L)
        assertFalse(listener.shiftLocked)

        // 4. Hold Shift with finger 1 while typing 'a' with finger 2 -> active while held, off on release
        engine.onPointerDown(9L, 50f, 50f)
        assertTrue(listener.modifiers.shift)
        engine.onPointerDown(10L, 150f, 50f)
        engine.onPointerUp(10L)
        assertEquals(KeyAction.CommitText("A"), listener.committed.last().first)
        engine.onPointerUp(9L)
        assertFalse(listener.modifiers.shift)
    }

    @Test
    fun `test slider does not clear latched modifiers and ignores new touches while active`() {
        val scheduler = FakeScheduler()
        val listener = RecordingListener()
        val engine = PointerEngine(scheduler, listener) { scheduler.currentTimeMs }
        engine.unitKeyWidthPx = 100f

        val shiftKey = KeyItem(
            center = "⇧",
            specialLabel = "Shift",
            slotActions = mapOf(0 to KeySlotBehavior.Modifier(EngineModifier.SHIFT))
        )
        val spaceKey = KeyItem(
            center = " ",
            slotActions = mapOf(
                0 to KeySlotBehavior.Text(" "),
                5 to KeySlotBehavior.Slider(SliderKind.CURSOR_LEFT),
                6 to KeySlotBehavior.Slider(SliderKind.CURSOR_RIGHT)
            )
        )
        val keyA = KeyItem(center = "a")

        engine.registerKey(RegisteredKey("shift", shiftKey, KeyBounds(0f, 0f, 100f, 100f)))
        engine.registerKey(RegisteredKey("space", spaceKey, KeyBounds(100f, 0f, 500f, 100f), isSpacebar = true))
        engine.registerKey(RegisteredKey("a", keyA, KeyBounds(500f, 0f, 600f, 100f)))

        // Latch Shift
        engine.onPointerDown(1L, 50f, 50f)
        engine.onPointerUp(1L)
        assertTrue(listener.modifiers.shift)

        // Start sliding right on spacebar (swipe_dist=60 + slide_step=30 = 90)
        engine.onPointerDown(2L, 200f, 50f)
        scheduler.advanceBy(25L)
        engine.onPointerMove(2L, 300f, 50f)
        assertEquals(SliderKind.CURSOR_RIGHT, listener.sliderStarted)
        assertTrue(engine.isSliderActive())

        // New touch-downs must be ignored while slider is active
        engine.onPointerDown(3L, 550f, 50f)
        engine.onPointerUp(3L)
        assertTrue(listener.committed.isEmpty())

        // Releasing slider keeps Shift latched
        engine.onPointerUp(2L)
        assertEquals(SliderKind.CURSOR_RIGHT, listener.sliderEnded)
        assertTrue(listener.modifiers.shift)
    }

    @Test
    fun `test top edge y=0 treated as -400 for up swipe`() {
        val scheduler = FakeScheduler()
        val listener = RecordingListener()
        val engine = PointerEngine(scheduler, listener) { scheduler.currentTimeMs }
        engine.unitKeyWidthPx = 100f

        val keyQ = KeyItem(center = "q", north = "1")
        engine.registerKey(RegisteredKey("q", keyQ, KeyBounds(0f, 0f, 100f, 100f)))

        engine.onPointerDown(1L, 50f, 10f, rawWindowY = 10f)
        // Clamped at IME top edge (rawWindowY = 0)
        engine.onPointerMove(1L, 50f, 0f, rawWindowY = 0f)
        engine.onPointerUp(1L)

        assertEquals(KeyAction.CommitText("1"), listener.committed.single().first)
    }

    @Test
    fun `test CursorSliderState accumulator speed smoothing and multipliers`() {
        val slider = CursorSliderState(
            kind = SliderKind.CURSOR_RIGHT,
            swipeScaling = 100f,
            sliderSensitivity = 0.30f,
            initialTimeMs = 0L
        )
        assertEquals(30f, slider.slideStepPx, 0.01f)
        assertEquals(CursorSliderState.INITIAL_SPEED, slider.speed, 0.0001)

        // Move 60px over 20ms -> throttled ready, emits integer steps and keeps remainder
        val steps1 = slider.onMove(dx = 60f, dy = 0f, nowMs = 20L, isCtrlActive = false)
        assertTrue(steps1 >= 1)
        assertTrue(abs(slider.accumulator) < 1.0)
        assertTrue(slider.speed > CursorSliderState.INITIAL_SPEED)

        // Within EVENT_INTERVAL_MS (20ms), emission is throttled (returns 0) and accumulates
        val stepsThrottled = slider.onMove(dx = 30f, dy = 0f, nowMs = 30L, isCtrlActive = false)
        assertEquals(0, stepsThrottled)

        // Ctrl multiplier (0.25x) produces smaller steps than normal
        val normalSlider = CursorSliderState(SliderKind.CURSOR_RIGHT, 100f, 0.30f, 0L)
        val ctrlSlider = CursorSliderState(SliderKind.CURSOR_RIGHT, 100f, 0.30f, 0L)
        val sNormal = normalSlider.onMove(dx = 120f, dy = 0f, nowMs = 20L, isCtrlActive = false)
        val sCtrl = ctrlSlider.onMove(dx = 120f, dy = 0f, nowMs = 20L, isCtrlActive = true)
        assertTrue(sNormal > sCtrl)
    }

    @Test
    fun `test GestureTracker circle anticircle and roundtrip`() {
        // Clockwise circle
        val cw = GestureTracker(startingDirection = 0, circleSensitivity = 2)
        for (dir in listOf(2, 4, 6, 8, 10, 12, 14, 0)) {
            cw.movedToDirection(dir)
        }
        assertEquals(GestureResultType.CIRCLE, cw.resolveOnUp(false))

        // Counter-clockwise anticircle
        val ccw = GestureTracker(startingDirection = 0, circleSensitivity = 2)
        for (dir in listOf(14, 12, 10, 8, 6, 4, 2, 0)) {
            ccw.movedToDirection(dir)
        }
        assertEquals(GestureResultType.ANTICIRCLE, ccw.resolveOnUp(false))

        // Round-trip: out to dir 0 and back to center
        val rt = GestureTracker(startingDirection = 0, circleSensitivity = 2)
        assertEquals(GestureResultType.ROUND_TRIP, rt.resolveOnUp(isInCenterNow = true))
    }

    @Test
    fun `test EditingActionHandler turnIntoKeyEvent and Fn layer`() {
        assertEquals(KeyEvent.KEYCODE_A, EditingActionHandler.turnIntoKeyEvent('a'))
        assertEquals(KeyEvent.KEYCODE_Z, EditingActionHandler.turnIntoKeyEvent('Z'))
        assertEquals(KeyEvent.KEYCODE_0, EditingActionHandler.turnIntoKeyEvent('0'))
        assertEquals(KeyEvent.KEYCODE_9, EditingActionHandler.turnIntoKeyEvent('9'))
        assertEquals(KeyEvent.KEYCODE_COMMA, EditingActionHandler.turnIntoKeyEvent(','))
        assertEquals(KeyEvent.KEYCODE_PERIOD, EditingActionHandler.turnIntoKeyEvent('.'))
        assertEquals(KeyEvent.KEYCODE_SLASH, EditingActionHandler.turnIntoKeyEvent('/'))
        assertEquals(KeyEvent.KEYCODE_BACKSLASH, EditingActionHandler.turnIntoKeyEvent('\\'))
        assertEquals(KeyEvent.KEYCODE_SEMICOLON, EditingActionHandler.turnIntoKeyEvent(';'))
        assertEquals(KeyEvent.KEYCODE_APOSTROPHE, EditingActionHandler.turnIntoKeyEvent('\''))
        assertEquals(KeyEvent.KEYCODE_LEFT_BRACKET, EditingActionHandler.turnIntoKeyEvent('['))
        assertEquals(KeyEvent.KEYCODE_RIGHT_BRACKET, EditingActionHandler.turnIntoKeyEvent(']'))
        assertEquals(KeyEvent.KEYCODE_MINUS, EditingActionHandler.turnIntoKeyEvent('-'))
        assertEquals(KeyEvent.KEYCODE_EQUALS, EditingActionHandler.turnIntoKeyEvent('='))
        assertEquals(KeyEvent.KEYCODE_GRAVE, EditingActionHandler.turnIntoKeyEvent('`'))

        // Fn layer mappings
        assertEquals(FnMappedAction.KeyCode(KeyEvent.KEYCODE_MOVE_HOME), EditingActionHandler.applyFnToKeyCode(KeyEvent.KEYCODE_DPAD_LEFT))
        assertEquals(FnMappedAction.KeyCode(KeyEvent.KEYCODE_MOVE_END), EditingActionHandler.applyFnToKeyCode(KeyEvent.KEYCODE_DPAD_RIGHT))
        assertEquals(FnMappedAction.KeyCode(KeyEvent.KEYCODE_PAGE_UP), EditingActionHandler.applyFnToKeyCode(KeyEvent.KEYCODE_DPAD_UP))
        assertEquals(FnMappedAction.KeyCode(KeyEvent.KEYCODE_PAGE_DOWN), EditingActionHandler.applyFnToKeyCode(KeyEvent.KEYCODE_DPAD_DOWN))
        assertEquals(FnMappedAction.KeyCode(KeyEvent.KEYCODE_INSERT), EditingActionHandler.applyFnToKeyCode(KeyEvent.KEYCODE_ESCAPE))
        assertEquals(FnMappedAction.LiteralText("\t"), EditingActionHandler.applyFnToKeyCode(KeyEvent.KEYCODE_TAB))
        assertEquals(FnMappedAction.LiteralText("\u00A0"), EditingActionHandler.applyFnToKeyCode(KeyEvent.KEYCODE_SPACE))

        assertEquals(FnMappedAction.KeyCode(KeyEvent.KEYCODE_F1), EditingActionHandler.applyFnToChar('1'))
        assertEquals(FnMappedAction.KeyCode(KeyEvent.KEYCODE_F10), EditingActionHandler.applyFnToChar('0'))
        assertEquals(FnMappedAction.KeyCode(KeyEvent.KEYCODE_F11), EditingActionHandler.applyFnToChar('-'))
        assertEquals(FnMappedAction.KeyCode(KeyEvent.KEYCODE_F12), EditingActionHandler.applyFnToChar('='))

        // Duplicate letter -> F-key entries removed from FN_MAP
        assertFalse(FN_MAP.containsKey("q"))
        assertFalse(FN_MAP.containsKey("w"))
        assertFalse(FN_MAP.containsKey("x"))
    }

    @Test
    fun `test TypedWordMirror password guard and CustomSymbolsManager normalization`() {
        val mirror = TypedWordMirror()
        mirror.reset(isPassword = true, initialTextBeforeCursor = "secret", selStart = 6, selEnd = 6)
        mirror.onCommitText("123")
        assertEquals("", mirror.textBeforeCursor())

        mirror.reset(isPassword = false, initialTextBeforeCursor = "", selStart = 0, selEnd = 0)
        mirror.onCommitText(";date ")
        assertEquals(";date ", mirror.textBeforeCursor())
        assertTrue(TypedWordMirror.isMacroTriggerChar(" "))
        assertFalse(TypedWordMirror.isMacroTriggerChar("a"))

        // U+2060 word joiner stripped
        assertEquals("(•‿•)", CustomSymbolsManager.normalizeSymbol("(\u2060•\u2060‿\u2060•\u2060)"))
        assertTrue(CustomSymbolsManager.DEFAULT_CUSTOM_SYMBOLS.none { it.contains("\u2060") })
    }

    @Test
    fun `test key repeat on center hold and after swipe on customAction key`() {
        val scheduler = FakeScheduler()
        val listener = RecordingListener()
        val engine = PointerEngine(scheduler, listener) { scheduler.currentTimeMs }
        engine.unitKeyWidthPx = 100f
        engine.keyRepeatEnabled = true

        val keyQ = KeyItem(
            center = "q",
            topLeft = "1",
            topRight = "~",
            bottomLeft = "Esc",
            customAction = { dir, mod ->
                when (dir) {
                    SwipeDirection.BOTTOM_LEFT -> KeyAction.SendHardwareKey(KeyEvent.KEYCODE_ESCAPE)
                    SwipeDirection.TOP_LEFT -> KeyAction.CommitText("1")
                    SwipeDirection.TOP_RIGHT -> KeyAction.CommitText("~")
                    else -> KeyAction.CommitText(if (mod.isShifted || mod.isCapsLock) "Q" else "q")
                }
            }
        )
        engine.registerKey(RegisteredKey("q", keyQ, KeyBounds(0f, 0f, 100f, 100f)))

        // 1. Center hold repeats 'q' after 600ms and every 65ms; UP does not double-commit
        engine.onPointerDown(1L, 50f, 50f)
        scheduler.advanceBy(600L + 65L * 2)
        engine.onPointerUp(1L)
        assertEquals(3, listener.committed.size)
        assertTrue(listener.committed.all { it.first == KeyAction.CommitText("q") })

        // 2. Swipe up-left to '1' and hold repeats '1'
        listener.committed.clear()
        engine.onPointerDown(2L, 50f, 50f)
        engine.onPointerMove(2L, -30f, -30f) // |dx|+|dy|=160 >= 60, NW sector 14 -> slot 1 ('1')
        scheduler.advanceBy(600L + 65L * 3)
        engine.onPointerUp(2L)
        assertEquals(4, listener.committed.size)
        assertTrue(listener.committed.all { it.first == KeyAction.CommitText("1") })

        // 3. Swipe down-left to 'Esc' and hold does NOT repeat Esc; commits once on UP
        listener.committed.clear()
        engine.onPointerDown(3L, 50f, 50f)
        engine.onPointerMove(3L, -30f, 130f) // SW sector 10 -> slot 3 ('Esc')
        scheduler.advanceBy(800L)
        assertTrue(listener.committed.isEmpty())
        engine.onPointerUp(3L)
        assertEquals(1, listener.committed.size)
        assertEquals(KeyAction.SendHardwareKey(KeyEvent.KEYCODE_ESCAPE), listener.committed[0].first)
    }
}
