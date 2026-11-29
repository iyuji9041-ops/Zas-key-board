package com.example

import android.os.Handler
import android.os.Looper
import android.os.Message
import android.view.KeyEvent
import androidx.compose.ui.layout.LayoutCoordinates
import kotlin.math.abs
import kotlin.math.atan2

/**
 * Unified multi-touch gesture, modifier-latch/lock/hold, and long-press/repeat engine
 * reimplemented from Unexpected Keyboard's Pointers.java (GPL-3.0).
 *
 * One engine instance manages all simultaneous pointers across the entire keyboard.
 */
enum class EngineModifier {
    SHIFT,
    CTRL,
    ALT,
    META,
    FN
}

/**
 * Optional slot-level behavior attached to KeyItem slots (0=center, 1..8=nw,ne,sw,se,w,e,n,s).
 */
sealed interface KeySlotBehavior {
    data class Modifier(
        val modifier: EngineModifier,
        val lockDirectly: Boolean = false,
        val cantLock: Boolean = false
    ) : KeySlotBehavior

    data class Slider(val kind: SliderKind) : KeySlotBehavior

    data class Action(
        val action: KeyAction,
        val repeatable: Boolean = false,
        val isSpecial: Boolean = false
    ) : KeySlotBehavior

    data class Text(
        val text: String,
        val repeatable: Boolean = false
    ) : KeySlotBehavior
}

data class KeyBounds(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top

    fun contains(x: Float, y: Float): Boolean =
        x >= left && x <= right && y >= top && y <= bottom
}

data class RegisteredKey(
    val id: String,
    val keyItem: KeyItem,
    val bounds: KeyBounds,
    val isSpacebar: Boolean = false,
    val layoutCoordinates: LayoutCoordinates? = null
)

interface PointerScheduler {
    fun schedule(what: Int, delayMs: Long, task: () -> Unit)
    fun cancel(what: Int)
    fun cancelAll()
}

class AndroidPointerScheduler : PointerScheduler {
    private val handler: Handler by lazy { Handler(Looper.getMainLooper()) }

    override fun schedule(what: Int, delayMs: Long, task: () -> Unit) {
        handler.removeMessages(what)
        val msg = Message.obtain(handler, task).apply { this.what = what }
        handler.sendMessageDelayed(msg, delayMs)
    }

    override fun cancel(what: Int) {
        handler.removeMessages(what)
    }

    override fun cancelAll() {
        handler.removeCallbacksAndMessages(null)
    }
}

interface PointerEngineListener {
    fun onModifiersChanged(modifiers: ActiveModifierFlags, shiftLocked: Boolean)
    fun onKeyVisualChanged(highlightedKeyId: String?, activeSlot: Int?, pressedKeyIds: Set<String>)
    fun onHapticFeedback()
    fun onCommitAction(action: KeyAction, modifiers: ActiveModifierFlags, isLongPressRepeat: Boolean = false)
    fun onSliderStart(kind: SliderKind)
    fun onSliderStep(kind: SliderKind, steps: Int, modifiers: ActiveModifierFlags)
    fun onSliderEnd(kind: SliderKind)
}

class PointerEngine(
    private val scheduler: PointerScheduler = AndroidPointerScheduler(),
    private val listener: PointerEngineListener,
    private val timeProvider: () -> Long = { System.currentTimeMillis() }
) {
    private data class ModifierEntry(
        var flags: Int = 0,
        var lastTapMs: Long = 0L,
        var activePointerId: Long? = null
    )

    private data class PointerState(
        val pointerId: Long,
        val key: RegisteredKey,
        val downX: Float,
        val downY: Float,
        var lastX: Float,
        var lastY: Float,
        val downTimeMs: Long,
        var lastMoveTimeMs: Long,
        val timeoutWhat: Int,
        var currentSlot: Int = 0,
        var currentSector: Int = -1,
        var hasLeftCenter: Boolean = false,
        var gestureTracker: GestureTracker? = null,
        var sliderState: CursorSliderState? = null,
        var pendingModifier: EngineModifier? = null,
        var pendingModifierFlags: Int = 0,
        var repeatCount: Int = 0,
        var hasRepeated: Boolean = false,
        var longPressAltTriggered: Boolean = false,
        val otherNonModDownAtStart: Boolean = false,
        var consumedLatchedMods: Boolean = false
    )

    private val registeredKeys = LinkedHashMap<String, RegisteredKey>()
    private val activePointers = LinkedHashMap<Long, PointerState>()
    private val modifierEntries = EnumMapCompat.create()
    private var nextTimeoutWhat = 1000

    var unitKeyWidthPx: Float = 108f
    var swipeDistRatio: Float = DEFAULT_SWIPE_DIST_RATIO
    var sliderSensitivity: Float = CursorSliderState.DEFAULT_SLIDER_SENSITIVITY
    var keyRepeatEnabled: Boolean = true
    var circleGesturesEnabled: Boolean = true
    var circleSensitivity: Int = GestureTracker.DEFAULT_CIRCLE_SENSITIVITY
    var hostCoordinates: LayoutCoordinates? = null

    private var activeSliderPointerId: Long? = null

    val swipeDistPx: Float
        get() = (swipeDistRatio * unitKeyWidthPx).coerceAtLeast(12f)

    fun refreshRegisteredBounds() {
        val host = hostCoordinates ?: return
        if (!host.isAttached) return
        for ((id, entry) in registeredKeys) {
            val coords = entry.layoutCoordinates ?: continue
            if (!coords.isAttached) continue
            val rect = host.localBoundingBoxOf(coords, clipBounds = false)
            registeredKeys[id] = entry.copy(
                bounds = KeyBounds(rect.left, rect.top, rect.right, rect.bottom)
            )
        }
    }

    fun registerKey(key: RegisteredKey) {
        val host = hostCoordinates
        val coords = key.layoutCoordinates
        val resolved = if (host != null && host.isAttached && coords != null && coords.isAttached) {
            val rect = host.localBoundingBoxOf(coords, clipBounds = false)
            key.copy(bounds = KeyBounds(rect.left, rect.top, rect.right, rect.bottom))
        } else {
            key
        }
        registeredKeys[key.id] = resolved
    }

    fun unregisterKey(id: String) {
        registeredKeys.remove(id)
    }

    fun updateKeyItem(id: String, keyItem: KeyItem) {
        val existing = registeredKeys[id] ?: return
        if (existing.keyItem != keyItem) {
            registeredKeys[id] = existing.copy(keyItem = keyItem)
        }
    }

    fun clearKeys() {
        registeredKeys.clear()
    }

    fun isSliderActive(): Boolean = activeSliderPointerId != null

    /**
     * Used by auto-capitalisation to latch or lock Shift without a physical finger.
     */
    fun setFakePointerState(modifier: EngineModifier, latched: Boolean, locked: Boolean) {
        val entry = modifierEntries.getValue(modifier)
        // Do not override a physically held modifier
        if (entry.activePointerId != null) return
        var newFlags = 0
        if (latched || locked) newFlags = newFlags or FLAG_P_FAKE or FLAG_P_LATCHABLE
        if (latched) newFlags = newFlags or FLAG_P_LATCHED
        if (locked) newFlags = newFlags or FLAG_P_LOCKED
        entry.flags = newFlags
        notifyModifiersChanged()
    }

    fun clearAllModifiers() {
        for (mod in EngineModifier.entries) {
            val entry = modifierEntries.getValue(mod)
            entry.flags = 0
            entry.activePointerId = null
        }
        notifyModifiersChanged()
    }

    /**
     * Returns currently effective modifiers.
     * When [isOtherPointerDown] is true, latched-only modifiers belong to the earlier pointer
     * and are excluded unless physically held or locked.
     */
    fun getModifiers(isOtherPointerDown: Boolean = false): ActiveModifierFlags {
        fun isActive(mod: EngineModifier): Boolean {
            val e = modifierEntries.getValue(mod)
            if (e.activePointerId != null) return true
            if ((e.flags and FLAG_P_LOCKED) != 0) return true
            if (!isOtherPointerDown && (e.flags and FLAG_P_LATCHED) != 0) return true
            return false
        }
        return ActiveModifierFlags(
            shift = isActive(EngineModifier.SHIFT),
            ctrl = isActive(EngineModifier.CTRL),
            alt = isActive(EngineModifier.ALT),
            meta = isActive(EngineModifier.META),
            fn = isActive(EngineModifier.FN)
        )
    }

    fun isShiftLocked(): Boolean =
        (modifierEntries.getValue(EngineModifier.SHIFT).flags and FLAG_P_LOCKED) != 0

    fun isModifierLatchedOrLocked(mod: EngineModifier): Boolean {
        val f = modifierEntries.getValue(mod).flags
        return (f and (FLAG_P_LATCHED or FLAG_P_LOCKED)) != 0 || modifierEntries.getValue(mod).activePointerId != null
    }

    fun onPointerDown(pointerId: Long, x: Float, y: Float, rawWindowY: Float = y) {
        // Ignore new touch-downs while a slider is active
        if (activeSliderPointerId != null) return

        if (registeredKeys.values.any { it.bounds.width <= 0f && it.layoutCoordinates != null }) {
            refreshRegisteredBounds()
        }
        val key = findKeyAt(x, y) ?: return
        val now = timeProvider()
        val otherNonModDown = activePointers.values.any { it.pendingModifier == null }

        // If another modifier finger is currently held down, clear its latchability so it stays hold-only
        for (other in activePointers.values) {
            if (other.pendingModifier != null) {
                other.pendingModifierFlags = other.pendingModifierFlags and FLAG_P_LATCHABLE.inv()
            }
        }

        val timeoutWhat = nextTimeoutWhat++
        val ptr = PointerState(
            pointerId = pointerId,
            key = key,
            downX = x,
            downY = y,
            lastX = x,
            lastY = y,
            downTimeMs = now,
            lastMoveTimeMs = now,
            timeoutWhat = timeoutWhat,
            currentSlot = 0,
            otherNonModDownAtStart = otherNonModDown
        )
        activePointers[pointerId] = ptr

        listener.onHapticFeedback()

        // Evaluate slot 0 (center) on DOWN: modifiers act immediately on DOWN
        val centerBehavior = resolveSlotBehavior(key, 0)
        if (centerBehavior is KeySlotBehavior.Modifier) {
            activateModifierOnDown(ptr, centerBehavior, now)
        } else if (centerBehavior is KeySlotBehavior.Slider) {
            // Sliders start after movement threshold
        }

        scheduleLongPress(ptr)
        notifyVisuals()
    }

    fun onPointerMove(pointerId: Long, x: Float, y: Float, rawWindowY: Float = y) {
        val ptr = activePointers[pointerId] ?: return
        val now = timeProvider()
        val effectiveY = if (rawWindowY <= 0.5f) -400f else y
        val dx = x - ptr.downX
        val dy = effectiveY - ptr.downY
        val stepDx = x - ptr.lastX
        val stepDy = effectiveY - ptr.lastY
        ptr.lastX = x
        ptr.lastY = effectiveY
        ptr.lastMoveTimeMs = now

        // If already sliding, feed CursorSliderState directly
        val activeSlider = ptr.sliderState
        if (activeSlider != null) {
            val steps = activeSlider.onMove(
                dx = stepDx,
                dy = stepDy,
                nowMs = now,
                isCtrlActive = getModifiers(false).ctrl
            )
            if (steps != 0) {
                listener.onHapticFeedback()
                listener.onSliderStep(activeSlider.kind, steps, getModifiers(false))
            }
            return
        }

        val distManhattan = abs(dx) + abs(dy)
        val threshold = swipeDistPx

        if (distManhattan < threshold) {
            if (ptr.hasLeftCenter) {
                ptr.gestureTracker?.returnedToCenter()
            }
            if (ptr.currentSlot != 0) {
                transitionSlot(ptr, newSlot = 0, newSector = -1, now = now)
            }
            return
        }

        ptr.hasLeftCenter = true
        val sector = computeSector16(dx, dy)
        val resolved = getNearestSlotAtDirection(ptr.key, sector)
        val newSlot = resolved.slot

        if (ptr.gestureTracker == null && circleGesturesEnabled) {
            ptr.gestureTracker = GestureTracker(sector, circleSensitivity)
        } else if (sector != ptr.currentSector) {
            ptr.gestureTracker?.movedToDirection(sector)
        }

        // Check if resolved slot is a slider and movement exceeds swipe_dist_px + slide_step_px
        val behavior = resolveSlotBehavior(ptr.key, newSlot)
        if (behavior is KeySlotBehavior.Slider) {
            val slideStepPx = sliderSensitivity * unitKeyWidthPx
            if (distManhattan >= threshold + slideStepPx) {
                startSlider(ptr, behavior.kind, newSlot, now)
                return
            }
        }

        if (newSlot != ptr.currentSlot || sector != ptr.currentSector) {
            transitionSlot(ptr, newSlot = newSlot, newSector = sector, now = now)
        }
    }

    fun onPointerUp(pointerId: Long) {
        val ptr = activePointers.remove(pointerId) ?: return
        scheduler.cancel(ptr.timeoutWhat)

        val activeSlider = ptr.sliderState
        if (activeSlider != null) {
            activeSliderPointerId = null
            listener.onSliderEnd(activeSlider.kind)
            notifyVisuals()
            return
        }

        // Handle modifier release
        val pendingMod = ptr.pendingModifier
        if (pendingMod != null) {
            releaseModifierOnUp(ptr, pendingMod)
            notifyVisuals()
            return
        }

        // If a repeating key already emitted repeats, don't emit an extra char on UP
        if (ptr.hasRepeated) {
            clearLatchedModifiers()
            notifyVisuals()
            return
        }

        // Resolve gesture (circle / anticircle / round-trip) if applicable
        val distManhattan = abs(ptr.lastX - ptr.downX) + abs(ptr.lastY - ptr.downY)
        val isInCenterNow = distManhattan < swipeDistPx
        val gestureResult = if (circleGesturesEnabled) {
            ptr.gestureTracker?.resolveOnUp(isInCenterNow) ?: GestureResultType.NONE
        } else {
            GestureResultType.NONE
        }

        val mods = getModifiers(isOtherPointerDown = ptr.otherNonModDownAtStart)
        val commitSlot = when (gestureResult) {
            GestureResultType.CIRCLE,
            GestureResultType.ANTICIRCLE,
            GestureResultType.ROUND_TRIP -> {
                val startDir = ptr.gestureTracker?.startingDirection ?: ptr.currentSector
                if (startDir >= 0) getNearestSlotAtDirection(ptr.key, startDir).slot else ptr.currentSlot
            }
            GestureResultType.NONE -> ptr.currentSlot
        }

        val effectiveMods = when (gestureResult) {
            GestureResultType.CIRCLE -> mods.copy(shift = true)
            GestureResultType.ANTICIRCLE -> mods.copy(fn = true)
            GestureResultType.ROUND_TRIP -> mods.copy(shift = !mods.shift)
            GestureResultType.NONE -> mods
        }

        val action = resolveKeyAction(
            keyItem = ptr.key.keyItem,
            slot = commitSlot,
            modifiers = effectiveMods,
            gestureResult = gestureResult
        )
        if (action != null) {
            listener.onCommitAction(action, effectiveMods, isLongPressRepeat = false)
            // Non-modifier keys clear latched modifiers only if this pointer owned them (not a rollover second finger); sliders do not
            if (!ptr.otherNonModDownAtStart && action !is KeyAction.MoveCursor) {
                clearLatchedModifiers()
            }
        }

        notifyVisuals()
    }

    fun onPointerCancel(pointerId: Long) {
        val ptr = activePointers.remove(pointerId) ?: return
        scheduler.cancel(ptr.timeoutWhat)
        val activeSlider = ptr.sliderState
        if (activeSlider != null) {
            activeSliderPointerId = null
            listener.onSliderEnd(activeSlider.kind)
        }
        val pendingMod = ptr.pendingModifier
        if (pendingMod != null) {
            val entry = modifierEntries.getValue(pendingMod)
            if (entry.activePointerId == pointerId) {
                entry.activePointerId = null
                entry.flags = entry.flags and FLAG_P_LOCKED
                notifyModifiersChanged()
            }
        }
        notifyVisuals()
    }

    fun cancelAll() {
        scheduler.cancelAll()
        activePointers.clear()
        activeSliderPointerId = null
        for (mod in EngineModifier.entries) {
            val entry = modifierEntries.getValue(mod)
            entry.activePointerId = null
        }
        notifyVisuals()
    }

    private fun transitionSlot(ptr: PointerState, newSlot: Int, newSector: Int, now: Long) {
        val prevSlot = ptr.currentSlot
        if (newSlot != prevSlot) {
            scheduler.cancel(ptr.timeoutWhat)

            // If leaving a modifier slot, release its temporary hold
            val prevMod = ptr.pendingModifier
            if (prevMod != null) {
                val entry = modifierEntries.getValue(prevMod)
                if (entry.activePointerId == ptr.pointerId) {
                    entry.activePointerId = null
                }
                ptr.pendingModifier = null
                ptr.pendingModifierFlags = 0
                notifyModifiersChanged()
            }

            ptr.currentSlot = newSlot
            ptr.currentSector = newSector
            listener.onHapticFeedback()

            val newBehavior = resolveSlotBehavior(ptr.key, newSlot)
            if (newBehavior is KeySlotBehavior.Modifier) {
                activateModifierOnDown(ptr, newBehavior, now)
            }
            scheduleLongPress(ptr)
            notifyVisuals()
        } else {
            ptr.currentSector = newSector
        }
    }

    private fun startSlider(ptr: PointerState, kind: SliderKind, slot: Int, now: Long) {
        scheduler.cancel(ptr.timeoutWhat)
        ptr.currentSlot = slot
        ptr.sliderState = CursorSliderState(
            kind = kind,
            swipeScaling = unitKeyWidthPx,
            sliderSensitivity = sliderSensitivity,
            initialTimeMs = now
        )
        activeSliderPointerId = ptr.pointerId
        listener.onHapticFeedback()
        listener.onSliderStart(kind)
        notifyVisuals()
    }

    private fun activateModifierOnDown(
        ptr: PointerState,
        behavior: KeySlotBehavior.Modifier,
        now: Long
    ) {
        val mod = behavior.modifier
        val entry = modifierEntries.getValue(mod)
        ptr.pendingModifier = mod

        if (behavior.lockDirectly) {
            // Direct CapsLock slot: toggle lock
            val wasLocked = (entry.flags and FLAG_P_LOCKED) != 0
            entry.flags = if (wasLocked) 0 else FLAG_P_LOCKED
            ptr.pendingModifierFlags = entry.flags
            entry.activePointerId = null
            ptr.pendingModifier = null
            notifyModifiersChanged()
            return
        }

        val wasLocked = (entry.flags and FLAG_P_LOCKED) != 0
        val wasLatched = (entry.flags and FLAG_P_LATCHED) != 0
        val isFake = (entry.flags and FLAG_P_FAKE) != 0
        val isDoubleTap = !isFake && wasLatched && (now - entry.lastTapMs) <= DOUBLE_TAP_LOCK_MS

        var pFlags = FLAG_P_LATCHABLE
        if (behavior.cantLock) pFlags = pFlags or FLAG_P_CANT_LOCK

        when {
            wasLocked -> {
                pFlags = pFlags or FLAG_P_CLEAR_LATCHED
                entry.flags = 0
            }
            isDoubleTap && !behavior.cantLock -> {
                pFlags = pFlags or FLAG_P_DOUBLE_TAP_LOCK or FLAG_P_LOCKED
                entry.flags = FLAG_P_LOCKED
            }
            wasLatched -> {
                // Tapping a latched modifier clears it on release unless held for another key or long-pressed
                pFlags = pFlags or FLAG_P_CLEAR_LATCHED
                entry.flags = 0
            }
            else -> {
                entry.flags = FLAG_P_LATCHABLE
            }
        }
        entry.lastTapMs = now
        entry.activePointerId = ptr.pointerId
        ptr.pendingModifierFlags = pFlags
        notifyModifiersChanged()
    }

    private fun releaseModifierOnUp(ptr: PointerState, mod: EngineModifier) {
        val entry = modifierEntries.getValue(mod)
        if (entry.activePointerId == ptr.pointerId) {
            entry.activePointerId = null
        }
        val pFlags = ptr.pendingModifierFlags
        when {
            (pFlags and FLAG_P_LOCKED) != 0 -> {
                entry.flags = FLAG_P_LOCKED
            }
            (pFlags and FLAG_P_CLEAR_LATCHED) != 0 -> {
                entry.flags = 0
            }
            (pFlags and FLAG_P_LATCHABLE) != 0 -> {
                entry.flags = FLAG_P_LATCHABLE or FLAG_P_LATCHED
            }
            else -> {
                entry.flags = 0
            }
        }
        notifyModifiersChanged()
    }

    private fun clearLatchedModifiers() {
        var changed = false
        for (mod in EngineModifier.entries) {
            val entry = modifierEntries.getValue(mod)
            if ((entry.flags and FLAG_P_LATCHED) != 0 && (entry.flags and FLAG_P_LOCKED) == 0) {
                entry.flags = 0
                changed = true
            }
        }
        // Also clear latchable bit on any held modifier that was used with another key
        for (other in activePointers.values) {
            if (other.pendingModifier != null) {
                other.pendingModifierFlags = other.pendingModifierFlags and FLAG_P_LATCHABLE.inv()
            }
        }
        if (changed) notifyModifiersChanged()
    }

    private fun scheduleLongPress(ptr: PointerState) {
        if (ptr.sliderState != null) return
        val behavior = resolveSlotBehavior(ptr.key, ptr.currentSlot) ?: return

        val canLockModifier = behavior is KeySlotBehavior.Modifier && !behavior.cantLock && !behavior.lockDirectly
        val hasLongPressAlt = ptr.currentSlot == 0 && ptr.key.keyItem.longPressText != null
        val isRepeatable = when (behavior) {
            is KeySlotBehavior.Action -> behavior.repeatable
            is KeySlotBehavior.Text -> keyRepeatEnabled || behavior.repeatable
            is KeySlotBehavior.Modifier, is KeySlotBehavior.Slider -> false
        }

        if (!canLockModifier && !hasLongPressAlt && !isRepeatable) return

        scheduler.schedule(ptr.timeoutWhat, LONG_PRESS_TIMEOUT_MS) {
            onLongPressTimeout(ptr.pointerId)
        }
    }

    private fun onLongPressTimeout(pointerId: Long) {
        val ptr = activePointers[pointerId] ?: return
        if (ptr.sliderState != null) return

        val mod = ptr.pendingModifier
        if (mod != null) {
            if ((ptr.pendingModifierFlags and FLAG_P_CANT_LOCK) == 0) {
                ptr.pendingModifierFlags = (ptr.pendingModifierFlags or FLAG_P_LOCKED) and FLAG_P_CLEAR_LATCHED.inv()
                val entry = modifierEntries.getValue(mod)
                entry.flags = FLAG_P_LOCKED
                listener.onHapticFeedback()
                notifyModifiersChanged()
            }
            return
        }

        // Long-press alternate hook (modifyLongPress)
        val lpAlt = if (ptr.currentSlot == 0) ptr.key.keyItem.longPressText else null
        if (lpAlt != null && !ptr.longPressAltTriggered) {
            ptr.longPressAltTriggered = true
            ptr.hasRepeated = true
            listener.onHapticFeedback()
            listener.onCommitAction(KeyAction.CommitText(lpAlt), getModifiers(ptr.otherNonModDownAtStart), isLongPressRepeat = true)
            clearLatchedModifiers()
            return
        }

        // Key repeat loop
        val behavior = resolveSlotBehavior(ptr.key, ptr.currentSlot) ?: return
        val isRepeatable = when (behavior) {
            is KeySlotBehavior.Action -> behavior.repeatable
            is KeySlotBehavior.Text -> keyRepeatEnabled || behavior.repeatable
            else -> false
        }
        if (!isRepeatable) return

        emitRepeatTick(ptr)
        scheduleNextRepeat(ptr)
    }

    private fun scheduleNextRepeat(ptr: PointerState) {
        scheduler.schedule(ptr.timeoutWhat, LONG_PRESS_INTERVAL_MS) {
            val active = activePointers[ptr.pointerId] ?: return@schedule
            if (active.sliderState != null) return@schedule
            emitRepeatTick(active)
            scheduleNextRepeat(active)
        }
    }

    private fun emitRepeatTick(ptr: PointerState) {
        ptr.hasRepeated = true
        ptr.repeatCount++
        val mods = getModifiers(ptr.otherNonModDownAtStart)
        val rawAction = resolveKeyAction(ptr.key.keyItem, ptr.currentSlot, mods, GestureResultType.NONE) ?: return
        val action = if (rawAction is KeyAction.Backspace && ptr.repeatCount >= BACKSPACE_WORD_DELETE_REPEAT_THRESHOLD) {
            KeyAction.Backspace(deleteWord = true)
        } else {
            rawAction
        }
        listener.onHapticFeedback()
        listener.onCommitAction(action, mods, isLongPressRepeat = true)
        if (ptr.repeatCount == 1 && !ptr.otherNonModDownAtStart && action !is KeyAction.MoveCursor) {
            clearLatchedModifiers()
        }
    }

    private fun findKeyAt(x: Float, y: Float): RegisteredKey? {
        for (key in registeredKeys.values) {
            if (key.bounds.contains(x, y)) return key
        }
        // Nearest key fallback if touch landed on 1.5dp padding gap between keys
        var best: RegisteredKey? = null
        var bestDist = Float.MAX_VALUE
        for (key in registeredKeys.values) {
            val cx = x.coerceIn(key.bounds.left, key.bounds.right)
            val cy = y.coerceIn(key.bounds.top, key.bounds.bottom)
            val d = abs(x - cx) + abs(y - cy)
            if (d < bestDist) {
                bestDist = d
                best = key
            }
        }
        return if (bestDist <= 24f) best else null
    }

    private fun notifyModifiersChanged() {
        listener.onModifiersChanged(getModifiers(false), isShiftLocked())
    }

    private fun notifyVisuals() {
        val lastNonSlider = activePointers.values.lastOrNull()
        val pressedIds = activePointers.values.map { it.key.id }.toSet()
        listener.onKeyVisualChanged(
            highlightedKeyId = lastNonSlider?.key?.id,
            activeSlot = lastNonSlider?.currentSlot,
            pressedKeyIds = pressedIds
        )
    }

    data class NearestSlotResult(
        val slot: Int,
        val sectorOffset: Int
    )

    private fun resolveSlotBehavior(key: RegisteredKey, slot: Int): KeySlotBehavior? {
        if (key.isSpacebar) {
            return when (slot) {
                0 -> KeySlotBehavior.Text(" ", repeatable = true)
                5 -> KeySlotBehavior.Slider(SliderKind.CURSOR_LEFT)
                6 -> KeySlotBehavior.Slider(SliderKind.CURSOR_RIGHT)
                else -> null
            }
        }
        key.keyItem.slotActions?.get(slot)?.let { return it }

        val label = slotLabel(key.keyItem, slot) ?: return null
        if (slot == 0) {
            when (key.keyItem.specialLabel ?: key.keyItem.center) {
                "Shift", "⇧", "⇪" -> return KeySlotBehavior.Modifier(EngineModifier.SHIFT)
                "Ctrl", "CTRL" -> return KeySlotBehavior.Modifier(EngineModifier.CTRL)
                "Alt", "ALT" -> return KeySlotBehavior.Modifier(EngineModifier.ALT)
                "Meta", "META" -> return KeySlotBehavior.Modifier(EngineModifier.META)
                "Fn", "FN" -> return KeySlotBehavior.Modifier(EngineModifier.FN)
                "⌫" -> return KeySlotBehavior.Action(KeyAction.Backspace(false), repeatable = true, isSpecial = true)
            }
        }
        if (key.keyItem.specialLabel == "Shift" && slot == 2) {
            return KeySlotBehavior.Modifier(EngineModifier.SHIFT, lockDirectly = true)
        }
        if (key.keyItem.specialLabel == "Ctrl" && slot == 2) {
            return KeySlotBehavior.Modifier(EngineModifier.META)
        }
        if (key.keyItem.specialLabel == "Fn" && slot == 1) {
            return KeySlotBehavior.Modifier(EngineModifier.ALT)
        }
        if (key.keyItem.center == "⌫" && slot == 0) {
            return KeySlotBehavior.Action(KeyAction.Backspace(false), repeatable = true, isSpecial = true)
        }
        if (key.keyItem.customAction != null) {
            val previewAction = key.keyItem.customAction.invoke(
                slotToSwipeDirection(slot),
                KeyboardModifierState()
            )
            return when (previewAction) {
                is KeyAction.CommitText, is KeyAction.InsertText ->
                    KeySlotBehavior.Text(label, repeatable = false)
                is KeyAction.Backspace, is KeyAction.ForwardDelete, is KeyAction.MoveCursor ->
                    KeySlotBehavior.Action(previewAction, repeatable = true, isSpecial = true)
                is KeyAction.SendHardwareKey -> {
                    val canRepeat = previewAction.keyCode == KeyEvent.KEYCODE_ENTER ||
                        previewAction.keyCode == KeyEvent.KEYCODE_TAB ||
                        previewAction.keyCode == KeyEvent.KEYCODE_SPACE
                    KeySlotBehavior.Action(previewAction, repeatable = canRepeat, isSpecial = true)
                }
                else ->
                    KeySlotBehavior.Action(previewAction, repeatable = false, isSpecial = true)
            }
        }
        return KeySlotBehavior.Text(label, repeatable = false)
    }

    private fun getNearestSlotAtDirection(key: RegisteredKey, direction: Int): NearestSlotResult {
        for (off in SEARCH_OFFSETS) {
            val sector = (direction + off + 16) % 16
            val slot = DIRECTION_TO_INDEX[sector]
            val behavior = resolveSlotBehavior(key, slot)
            if (behavior != null) {
                // Slider is only accepted within +/- 1 sector
                if (behavior is KeySlotBehavior.Slider && abs(off) > 1) {
                    continue
                }
                return NearestSlotResult(slot, off)
            }
        }
        return NearestSlotResult(0, 0)
    }

    private fun resolveKeyAction(
        keyItem: KeyItem,
        slot: Int,
        modifiers: ActiveModifierFlags,
        gestureResult: GestureResultType
    ): KeyAction? {
        keyItem.slotActions?.get(slot)?.let { behavior ->
            when (behavior) {
                is KeySlotBehavior.Action -> return behavior.action
                is KeySlotBehavior.Text -> {
                    val ch = applyCase(behavior.text, modifiers.shift)
                    return KeyAction.CommitText(ch)
                }
                is KeySlotBehavior.Modifier, is KeySlotBehavior.Slider -> return null
            }
        }

        val dir = slotToSwipeDirection(slot)
        if (keyItem.customAction != null) {
            val modState = KeyboardModifierState(
                isShifted = modifiers.shift,
                isCapsLock = isShiftLocked(),
                isCtrlActive = modifiers.ctrl,
                isAltActive = modifiers.alt,
                isMetaActive = modifiers.meta,
                isFnActive = modifiers.fn
            )
            return keyItem.customAction.invoke(dir, modState)
        }

        val raw = slotLabel(keyItem, slot) ?: return null
        val resolved = when (gestureResult) {
            GestureResultType.CIRCLE -> applyCase(raw, true)
            GestureResultType.ROUND_TRIP -> applyCase(raw, modifiers.shift)
            else -> applyCase(raw, modifiers.shift)
        }
        return KeyAction.CommitText(resolved)
    }

    companion object {
        const val FLAG_P_LATCHABLE = 1
        const val FLAG_P_LATCHED = 2
        const val FLAG_P_LOCKED = 4
        const val FLAG_P_DOUBLE_TAP_LOCK = 8
        const val FLAG_P_CANT_LOCK = 16
        const val FLAG_P_CLEAR_LATCHED = 32
        const val FLAG_P_FAKE = 64

        const val LONG_PRESS_TIMEOUT_MS = 600L
        const val LONG_PRESS_INTERVAL_MS = 65L
        const val DOUBLE_TAP_LOCK_MS = 400L
        const val DEFAULT_SWIPE_DIST_RATIO = 15f / 25f
        const val BACKSPACE_WORD_DELETE_REPEAT_THRESHOLD = 10

        val DIRECTION_TO_INDEX = intArrayOf(
            7, 2, 2, 6, 6, 4, 4, 8, 8, 3, 3, 5, 5, 1, 1, 7
        )
        private val SEARCH_OFFSETS = intArrayOf(0, -1, 1, -2, 2, -3, 3)

        fun computeSector16(dx: Float, dy: Float): Int {
            val a = atan2(dy.toDouble(), dx.toDouble()) + Math.PI
            return ((a * 8.0 / Math.PI).toInt() + 12) % 16
        }

        fun slotToSwipeDirection(slot: Int): SwipeDirection = when (slot) {
            0 -> SwipeDirection.CENTER
            1 -> SwipeDirection.TOP_LEFT
            2 -> SwipeDirection.TOP_RIGHT
            3 -> SwipeDirection.BOTTOM_LEFT
            4 -> SwipeDirection.BOTTOM_RIGHT
            5 -> SwipeDirection.LEFT
            6 -> SwipeDirection.RIGHT
            7 -> SwipeDirection.UP
            8 -> SwipeDirection.DOWN
            else -> SwipeDirection.CENTER
        }

        fun slotLabel(keyItem: KeyItem, slot: Int): String? = when (slot) {
            0 -> keyItem.center
            1 -> keyItem.topLeft
            2 -> keyItem.topRight
            3 -> keyItem.bottomLeft
            4 -> keyItem.bottomRight
            5 -> keyItem.west
            6 -> keyItem.east
            7 -> keyItem.north
            8 -> keyItem.south
            else -> null
        }

        fun nearestSlotForDirection(keyItem: KeyItem, direction16: Int): Int {
            for (off in SEARCH_OFFSETS) {
                val sector = (direction16 + off + 16) % 16
                val slot = DIRECTION_TO_INDEX[sector]
                val hasSlot = keyItem.slotActions?.containsKey(slot) == true || slotLabel(keyItem, slot) != null
                if (hasSlot) {
                    val isSlider = keyItem.slotActions?.get(slot) is KeySlotBehavior.Slider
                    if (isSlider && abs(off) > 1) continue
                    return slot
                }
            }
            return 0
        }

        private fun applyCase(text: String, shifted: Boolean): String {
            return if (shifted && text.length == 1 && text[0].isLetter()) {
                text.uppercase()
            } else {
                text
            }
        }
    }

    private object EnumMapCompat {
        fun create(): MutableMap<EngineModifier, ModifierEntry> {
            val map = java.util.EnumMap<EngineModifier, ModifierEntry>(EngineModifier::class.java)
            for (m in EngineModifier.entries) {
                map[m] = ModifierEntry()
            }
            return map
        }
    }
}
