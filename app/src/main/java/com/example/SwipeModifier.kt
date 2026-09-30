package com.example

import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.atan2
import kotlin.math.hypot

/**
 * Represents the gesture states for an Unexpected Keyboard inspired key:
 * - CENTER: Tap (finger down and up within the distance threshold).
 * - 4 Corner Directions: TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT.
 *
 * Cardinal directions (UP, DOWN, LEFT, RIGHT) are preserved for custom compatibility.
 */
enum class SwipeDirection {
    CENTER,
    TOP_LEFT,
    TOP_RIGHT,
    BOTTOM_LEFT,
    BOTTOM_RIGHT,
    UP,
    DOWN,
    LEFT,
    RIGHT
}

/**
 * Mathematical helper to resolve an (x, y) displacement vector into one of the 4 corner states or CENTER tap.
 * Inspired by Unexpected Keyboard's 4-corner quadrant system:
 *
 * Screen Coordinate System:
 * - X-axis: increases to the RIGHT (+dx is RIGHT, -dx is LEFT)
 * - Y-axis: increases DOWNWARDS (+dy is DOWN, -dy is UP)
 *
 * Algorithm:
 * 1. Calculate Euclidean distance: r = sqrt(dx^2 + dy^2).
 *    If r < thresholdPx, the displacement is beneath threshold -> CENTER (Tap).
 * 2. If r >= thresholdPx, resolve quadrant into 4 corners:
 *    - TOP_LEFT:     dx < 0  and dy < 0  (Quadrant II)
 *    - TOP_RIGHT:    dx >= 0 and dy < 0  (Quadrant I)
 *    - BOTTOM_LEFT:  dx < 0  and dy >= 0 (Quadrant III)
 *    - BOTTOM_RIGHT: dx >= 0 and dy >= 0 (Quadrant IV)
 */
fun resolveSwipeDirection(dx: Float, dy: Float, thresholdPx: Float = 36f): SwipeDirection {
    val distance = hypot(dx, dy)
    if (distance < thresholdPx) {
        return SwipeDirection.CENTER
    }

    return if (dy < 0f) {
        if (dx < 0f) SwipeDirection.TOP_LEFT else SwipeDirection.TOP_RIGHT
    } else {
        if (dx < 0f) SwipeDirection.BOTTOM_LEFT else SwipeDirection.BOTTOM_RIGHT
    }
}

/**
 * Custom Compose Modifier using pointerInput and detectDragGestures.
 *
 * Measures X and Y drag vectors to determine the 9 states:
 * CENTER (Tap/Below threshold), UP, DOWN, LEFT, RIGHT, TOP_LEFT, TOP_RIGHT,
 * BOTTOM_LEFT, and BOTTOM_RIGHT.
 *
 * @param thresholdPx Configurable drag threshold (e.g., 40px) to differentiate a tap from a swipe.
 * @param onDirectionChange Real-time callback when direction state transitions.
 * @param onTrigger Invoked on drag completion with the final resolved [SwipeDirection].
 */
fun Modifier.swipeableKeyWithDragGestures(
    thresholdPx: Float = 40f,
    onDirectionChange: (SwipeDirection?) -> Unit = {},
    onTrigger: (SwipeDirection) -> Unit
): Modifier = this.pointerInput(thresholdPx) {
    var accumulatedDx = 0f
    var accumulatedDy = 0f
    var currentDirection = SwipeDirection.CENTER

    detectDragGestures(
        onDragStart = {
            accumulatedDx = 0f
            accumulatedDy = 0f
            currentDirection = SwipeDirection.CENTER
            onDirectionChange(SwipeDirection.CENTER)
        },
        onDragEnd = {
            onTrigger(currentDirection)
            onDirectionChange(null)
        },
        onDragCancel = {
            onDirectionChange(null)
        },
        onDrag = { change: PointerInputChange, dragAmount: Offset ->
            change.consume()
            accumulatedDx += dragAmount.x
            accumulatedDy += dragAmount.y

            val newDirection = resolveSwipeDirection(accumulatedDx, accumulatedDy, thresholdPx)
            if (newDirection != currentDirection) {
                currentDirection = newDirection
                onDirectionChange(newDirection)
            }
        }
    )
}

/**
 * Production-optimized Key Gesture Modifier with Auto-Repeat and Multi-Touch isolation.
 *
 * Capabilities:
 * - Immediate pointer-down registration for ultra-responsive typing with zero touch lag.
 * - Auto-Repeat: Emits once, waits [initialDelayMs] (400ms), and continuously emits every [repeatIntervalMs] (50ms).
 * - Multi-Touch: Tracks [down.id] strictly, ignoring secondary touches on the same key while allowing
 *   other fingers to type on different keys concurrently.
 *
 * @param thresholdPx Minimum drag vector magnitude in pixels before transitioning from CENTER to a swipe.
 * @param enabled Whether gesture detection is active.
 * @param initialDelayMs Time in milliseconds before continuous auto-repeat begins (default: 400ms).
 * @param repeatIntervalMs Cadence in milliseconds for auto-repeat emissions (default: 50ms).
 * @param onPreviewChange Invoked with the active [SwipeDirection] or null when idle.
 * @param onTrigger Invoked with the resolved [SwipeDirection] to commit the input.
 */
fun Modifier.swipeableKeyGesture(
    thresholdPx: Float = 40f,
    enabled: Boolean = true,
    autoRepeat: Boolean = false,
    initialDelayMs: Long = 400L,
    repeatIntervalMs: Long = 50L,
    onPreviewChange: (SwipeDirection?) -> Unit = {},
    onTrigger: (SwipeDirection) -> Unit
): Modifier {
    if (!enabled) return this

    return this.pointerInput(Unit) {
        coroutineScope {
            while (isActive) {
                awaitPointerEventScope {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val trackedPointerId = down.id
                    var currentDirection = SwipeDirection.CENTER
                    var totalDx: Float
                    var totalDy: Float
                    var hasEmitted = false

                    onPreviewChange(SwipeDirection.CENTER)

                    // Auto-Repeat Coroutine: only for keys that explicitly enable it (e.g. Backspace)
                    val repeatJob = if (autoRepeat) {
                        this@coroutineScope.launch {
                            delay(initialDelayMs)
                            while (isActive) {
                                hasEmitted = true
                                onTrigger(currentDirection)
                                delay(repeatIntervalMs)
                            }
                        }
                    } else null

                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            // Strictly track the first finger that touched this specific key
                            val trackedChange = event.changes.firstOrNull { it.id == trackedPointerId }

                            if (trackedChange == null || !trackedChange.pressed) {
                                // Finger lifted or cancelled
                                repeatJob?.cancel()
                                if (!hasEmitted) {
                                    // Single tap or single swipe input
                                    onTrigger(currentDirection)
                                }
                                onPreviewChange(null)
                                break
                            }

                            val positionChange = trackedChange.position - down.position
                            totalDx = positionChange.x
                            totalDy = positionChange.y

                            val newDirection = resolveSwipeDirection(totalDx, totalDy, thresholdPx)
                            if (newDirection != currentDirection) {
                                currentDirection = newDirection
                                onPreviewChange(newDirection)
                            }

                            // Consume only this key's tracked pointer so other keys can receive concurrent touches
                            trackedChange.consume()
                        }
                    } finally {
                        repeatJob?.cancel()
                        onPreviewChange(null)
                    }
                }
            }
        }
    }
}
