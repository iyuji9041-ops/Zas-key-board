package com.example

import kotlin.math.abs

/**
 * Rotational & round-trip gesture tracker reimplemented from Unexpected Keyboard's
 * Gesture.java (GPL-3.0).
 *
 * Tracks 16-sector direction changes for a single pointer after it leaves the center
 * swipe threshold:
 * - CIRCLE (clockwise full/near-full rotation) -> Shift variant
 * - ANTICIRCLE (counter-clockwise rotation) -> Secondary variant
 * - ROUND_TRIP (swipe out and return to center) -> Gesture modifier on nearest key
 */
enum class GestureResultType {
    NONE,
    CIRCLE,
    ANTICIRCLE,
    ROUND_TRIP
}

class GestureTracker(
    val startingDirection: Int,
    private val circleSensitivity: Int = DEFAULT_CIRCLE_SENSITIVITY
) {
    private enum class State {
        STARTED,
        ROTATING_CW,
        ROTATING_CCW,
        ENDED_CIRCLE,
        ENDED_ANTICIRCLE,
        ENDED_ROUND_TRIP
    }

    private var state: State = State.STARTED
    private var currentDirection: Int = startingDirection
    private var totalRotation: Int = 0
    private var cwSteps: Int = 0
    private var ccwSteps: Int = 0
    private var maxAbsRotation: Int = 0

    /**
     * Feed a new 16-sector direction (0..15, 0 = up, clockwise).
     * Returns true if the gesture state transitioned.
     */
    fun movedToDirection(newDirection: Int): Boolean {
        if (newDirection == currentDirection) return false
        var d = newDirection - currentDirection
        if (d > 8) d -= 16
        if (d < -8) d += 16
        currentDirection = newDirection

        // Reversing sharply (~180 deg across center) without rotating indicates a round-trip
        if (state == State.STARTED && abs(d) >= 7) {
            state = State.ENDED_ROUND_TRIP
            return true
        }

        totalRotation += d
        maxAbsRotation = maxOf(maxAbsRotation, abs(totalRotation))

        when (state) {
            State.STARTED -> {
                if (d > 0) {
                    cwSteps++
                    ccwSteps = 0
                } else if (d < 0) {
                    ccwSteps++
                    cwSteps = 0
                }
                if (totalRotation >= ROTATION_THRESHOLD || cwSteps >= ROTATION_THRESHOLD) {
                    state = State.ROTATING_CW
                    return true
                }
                if (totalRotation <= -ROTATION_THRESHOLD || ccwSteps >= ROTATION_THRESHOLD) {
                    state = State.ROTATING_CCW
                    return true
                }
            }
            State.ROTATING_CW -> {
                val threshold = (16 - circleSensitivity).coerceAtLeast(10)
                if (totalRotation >= threshold) {
                    state = State.ENDED_CIRCLE
                    return true
                }
                if (totalRotation <= -ROTATION_THRESHOLD) {
                    state = State.ROTATING_CCW
                    return true
                }
            }
            State.ROTATING_CCW -> {
                val threshold = (16 - circleSensitivity).coerceAtLeast(10)
                if (totalRotation <= -threshold) {
                    state = State.ENDED_ANTICIRCLE
                    return true
                }
                if (totalRotation >= ROTATION_THRESHOLD) {
                    state = State.ROTATING_CW
                    return true
                }
            }
            State.ENDED_CIRCLE,
            State.ENDED_ANTICIRCLE,
            State.ENDED_ROUND_TRIP -> Unit
        }
        return false
    }

    /**
     * Called when the pointer returns inside the center swipe threshold.
     */
    fun returnedToCenter() {
        when (state) {
            State.STARTED -> state = State.ENDED_ROUND_TRIP
            State.ROTATING_CW -> {
                if (totalRotation >= (12 - circleSensitivity).coerceAtLeast(8)) {
                    state = State.ENDED_CIRCLE
                } else {
                    state = State.ENDED_ROUND_TRIP
                }
            }
            State.ROTATING_CCW -> {
                if (totalRotation <= -(12 - circleSensitivity).coerceAtLeast(8)) {
                    state = State.ENDED_ANTICIRCLE
                } else {
                    state = State.ENDED_ROUND_TRIP
                }
            }
            State.ENDED_CIRCLE,
            State.ENDED_ANTICIRCLE,
            State.ENDED_ROUND_TRIP -> Unit
        }
    }

    fun resolveOnUp(isInCenterNow: Boolean): GestureResultType {
        if (isInCenterNow) {
            returnedToCenter()
        }
        val minCircle = (12 - circleSensitivity).coerceAtLeast(8)
        return when (state) {
            State.ENDED_CIRCLE -> GestureResultType.CIRCLE
            State.ENDED_ANTICIRCLE -> GestureResultType.ANTICIRCLE
            State.ENDED_ROUND_TRIP -> GestureResultType.ROUND_TRIP
            State.ROTATING_CW -> if (totalRotation >= minCircle) GestureResultType.CIRCLE else GestureResultType.NONE
            State.ROTATING_CCW -> if (totalRotation <= -minCircle) GestureResultType.ANTICIRCLE else GestureResultType.NONE
            State.STARTED -> GestureResultType.NONE
        }
    }

    companion object {
        const val DEFAULT_CIRCLE_SENSITIVITY = 2
        const val ROTATION_THRESHOLD = 2
    }
}
