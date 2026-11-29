package com.example

import android.view.KeyEvent
import android.view.inputmethod.ExtractedTextRequest
import android.view.inputmethod.InputConnection
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sign

/**
 * Smooth velocity-smoothed cursor & selection slider engine reimplemented from
 * Unexpected Keyboard's Pointers.Sliding and KeyEventHandler cursor movement (GPL-3.0).
 */
enum class SliderKind {
    CURSOR_LEFT,
    CURSOR_RIGHT,
    CURSOR_UP,
    CURSOR_DOWN,
    SELECTION_CURSOR_LEFT,
    SELECTION_CURSOR_RIGHT
}

class CursorSliderState(
    val kind: SliderKind,
    swipeScaling: Float,
    sliderSensitivity: Float = DEFAULT_SLIDER_SENSITIVITY,
    initialTimeMs: Long = 0L
) {
    val slideStepPx: Float = (sliderSensitivity * swipeScaling).coerceAtLeast(4f)
    val isVertical: Boolean = kind == SliderKind.CURSOR_UP || kind == SliderKind.CURSOR_DOWN
    val isSelectionSlider: Boolean =
        kind == SliderKind.SELECTION_CURSOR_LEFT || kind == SliderKind.SELECTION_CURSOR_RIGHT

    var speed: Double = INITIAL_SPEED
        private set

    var accumulator: Double = 0.0
        private set

    private var lastMoveTimeMs: Long = initialTimeMs
    private var lastEmitTimeMs: Long = initialTimeMs - EVENT_INTERVAL_MS

    /**
     * Feeds pointer displacement (dx, dy) since previous move and returns integer steps
     * to emit (negative = left/up, positive = right/down), keeping fractional remainder
     * and throttling emissions to EVENT_INTERVAL_MS (20ms).
     */
    fun onMove(
        dx: Float,
        dy: Float,
        nowMs: Long,
        isCtrlActive: Boolean = false
    ): Int {
        val dtMs = (nowMs - lastMoveTimeMs).coerceAtLeast(1L)
        lastMoveTimeMs = nowMs

        val travelled = hypot(dx.toDouble(), dy.toDouble())
        val instant = minOf(SPEED_MAX, travelled / dtMs.toDouble() + 1.0)
        val alpha = 1.0 - SPEED_SMOOTHING.pow(dtMs.toDouble())
        speed += (instant - speed) * alpha

        val axisDelta = if (isVertical) dy.toDouble() else dx.toDouble()
        var effectiveSpeed = speed
        if (isVertical) effectiveSpeed *= SPEED_VERTICAL_MULT
        if (isCtrlActive) effectiveSpeed *= SPEED_WORD_MULT

        // direction is +1 for axis-aligned movement (+dx right, +dy down)
        accumulator += axisDelta * (effectiveSpeed / slideStepPx.toDouble())

        if (nowMs - lastEmitTimeMs < EVENT_INTERVAL_MS) {
            return 0
        }
        val steps = accumulator.toInt()
        if (steps == 0) {
            return 0
        }
        accumulator -= steps.toDouble()
        lastEmitTimeMs = nowMs
        return steps
    }

    companion object {
        const val EVENT_INTERVAL_MS = 20L
        const val SPEED_SMOOTHING = 0.95
        const val SPEED_MAX = 4.0
        const val INITIAL_SPEED = 0.5
        const val SPEED_VERTICAL_MULT = 0.5
        const val SPEED_WORD_MULT = 0.25
        const val DEFAULT_SLIDER_SENSITIVITY = 0.30f
    }
}

object CursorNavigator {
    private var selAnchorStart: Int = -1
    private var selAnchorEnd: Int = -1
    private var selActiveIsLeft: Boolean = false

    fun shouldMoveCursorForceFallback(
        packageName: String?,
        isCtrlActive: Boolean,
        isAltActive: Boolean,
        isMetaActive: Boolean
    ): Boolean {
        if (isCtrlActive || isAltActive || isMetaActive) return true
        if (packageName != null && packageName.contains("termux", ignoreCase = true)) return true
        return false
    }

    /**
     * Reorders selection start/end on selection-slider down (move_cursor_sel semantics).
     */
    fun onSelectionSliderDown(ic: InputConnection?, kind: SliderKind) {
        val et = ic?.getExtractedText(ExtractedTextRequest().apply { hintMaxChars = 0 }, 0) ?: return
        val a = et.selectionStart
        val b = et.selectionEnd
        if (a < 0 || b < 0) {
            selAnchorStart = -1
            selAnchorEnd = -1
            return
        }
        val left = minOf(a, b)
        val right = maxOf(a, b)
        selAnchorStart = left
        selAnchorEnd = right
        selActiveIsLeft = (kind == SliderKind.SELECTION_CURSOR_LEFT)
        // Reorder selection so active cursor end matches slider side
        if (a != left || b != right) {
            ic.setSelection(left, right)
        }
    }

    fun moveCursor(
        ic: InputConnection?,
        kind: SliderKind,
        steps: Int,
        isShiftActive: Boolean,
        isCtrlActive: Boolean,
        isAltActive: Boolean,
        isMetaActive: Boolean,
        packageName: String?,
        mirror: TypedWordMirror,
        sendDpadFallback: (keyCode: Int, count: Int) -> Unit
    ) {
        if (steps == 0) return

        if (kind == SliderKind.CURSOR_UP || kind == SliderKind.CURSOR_DOWN) {
            val code = if (steps < 0) KeyEvent.KEYCODE_DPAD_UP else KeyEvent.KEYCODE_DPAD_DOWN
            sendDpadFallback(code, abs(steps))
            return
        }

        if (kind == SliderKind.SELECTION_CURSOR_LEFT || kind == SliderKind.SELECTION_CURSOR_RIGHT) {
            moveSelectionCursor(
                ic = ic,
                kind = kind,
                steps = steps,
                packageName = packageName,
                isCtrlActive = isCtrlActive,
                isAltActive = isAltActive,
                isMetaActive = isMetaActive,
                mirror = mirror,
                sendDpadFallback = sendDpadFallback
            )
            return
        }

        if (!shouldMoveCursorForceFallback(packageName, isCtrlActive, isAltActive, isMetaActive)) {
            val et = ic?.getExtractedText(ExtractedTextRequest().apply { hintMaxChars = 0 }, 0)
            if (et != null && et.selectionStart >= 0 && et.selectionEnd >= 0) {
                val selStart = et.selectionStart
                val selEnd = et.selectionEnd
                if (selStart != selEnd || isShiftActive) {
                    var newEnd = (selEnd + steps).coerceAtLeast(0)
                    // Never collapse an existing selection: step twice if it would become empty
                    if (selStart != selEnd && newEnd == selStart) {
                        newEnd = (newEnd + steps.sign).coerceAtLeast(0)
                        if (newEnd == selStart) {
                            newEnd = selStart + 1
                        }
                    }
                    if (ic.setSelection(selStart, newEnd)) {
                        mirror.recordSelfCursorChange(selStart, newEnd)
                        return
                    }
                } else {
                    val newPos = (selEnd + steps).coerceAtLeast(0)
                    if (ic.setSelection(newPos, newPos)) {
                        mirror.recordSelfCursorChange(newPos, newPos)
                        return
                    }
                }
            }
        }

        val dpad = if (steps < 0) KeyEvent.KEYCODE_DPAD_LEFT else KeyEvent.KEYCODE_DPAD_RIGHT
        sendDpadFallback(dpad, abs(steps))
    }

    private fun moveSelectionCursor(
        ic: InputConnection?,
        kind: SliderKind,
        steps: Int,
        packageName: String?,
        isCtrlActive: Boolean,
        isAltActive: Boolean,
        isMetaActive: Boolean,
        mirror: TypedWordMirror,
        sendDpadFallback: (keyCode: Int, count: Int) -> Unit
    ) {
        if (!shouldMoveCursorForceFallback(packageName, isCtrlActive, isAltActive, isMetaActive)) {
            val et = ic?.getExtractedText(ExtractedTextRequest().apply { hintMaxChars = 0 }, 0)
            if (et != null && et.selectionStart >= 0 && et.selectionEnd >= 0) {
                var start = if (selAnchorStart >= 0) selAnchorStart else minOf(et.selectionStart, et.selectionEnd)
                var end = if (selAnchorEnd >= 0) selAnchorEnd else maxOf(et.selectionStart, et.selectionEnd)
                if (kind == SliderKind.SELECTION_CURSOR_LEFT || selActiveIsLeft) {
                    start = (start + steps).coerceAtLeast(0)
                    if (start > end) {
                        val tmp = start
                        start = end
                        end = tmp
                        selActiveIsLeft = false
                    }
                } else {
                    end = (end + steps).coerceAtLeast(0)
                    if (end < start) {
                        val tmp = start
                        start = end
                        end = tmp
                        selActiveIsLeft = true
                    }
                }
                selAnchorStart = start
                selAnchorEnd = end
                if (ic.setSelection(start, end)) {
                    mirror.recordSelfCursorChange(start, end)
                    return
                }
            }
        }
        val dpad = if (steps < 0) KeyEvent.KEYCODE_DPAD_LEFT else KeyEvent.KEYCODE_DPAD_RIGHT
        sendDpadFallback(dpad, abs(steps))
    }
}
