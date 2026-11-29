package com.example

import android.graphics.Paint
import android.graphics.Typeface
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.unit.IntOffset
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Modes of the keyboard interface:
 * - QWERTY: Full Unexpected Keyboard layout with 4-corner diagonal gestures
 * - NUMERIC_SYMBOLS: Dedicated Full Calculator/Numpad layout (matches Unexpected Keyboard)
 * - CLIPBOARD: History viewer showing all copied text clips from SQLite Room-pattern DB
 * - EMOJI: Instant offline high-performance emoji picker
 */
enum class KeyboardViewMode {
    QWERTY,
    NUMERIC_SYMBOLS,
    CLIPBOARD,
    EMOJI,
    SYMBOLS
}

/**
 * State of active modifiers (Shift, CapsLock, Ctrl, Alt, Fn, Sym Layer).
 */
@Immutable
data class KeyboardModifierState(
    val isShifted: Boolean = false,
    val isCapsLock: Boolean = false,
    val isCtrlActive: Boolean = false,
    val isAltActive: Boolean = false,
    val isMetaActive: Boolean = false,
    val isFnActive: Boolean = false,
    val isSymLayer: Boolean = false
)

/**
 * Sealed interface describing functional actions triggered by keyboard interactions.
 */
sealed interface KeyAction {
    data class CommitText(val text: String) : KeyAction
    data class InsertText(val text: String) : KeyAction
    data class SendHardwareKey(val keyCode: Int, val metaState: Int = 0) : KeyAction
    data class EditingShortcut(val shortcut: ContextMenuShortcut) : KeyAction
    data object ToggleShift : KeyAction
    data object ToggleCapsLock : KeyAction
    data object ToggleCtrl : KeyAction
    data object ToggleAlt : KeyAction
    data object ToggleMeta : KeyAction
    data object ToggleFn : KeyAction
    data object ToggleSym : KeyAction
    data class Backspace(val deleteWord: Boolean = false) : KeyAction
    data object ForwardDelete : KeyAction
    data class MoveCursor(val direction: Int) : KeyAction // -1 for Left, 1 for Right, -2 for Up, 2 for Down
    data class SetTheme(val mode: KeyboardThemeMode) : KeyAction
    data object CycleTheme : KeyAction
    data class SwitchMode(val mode: KeyboardViewMode) : KeyAction
    data class PasteClip(val text: String) : KeyAction
    data object ToggleNumberRow : KeyAction
    data object Undo : KeyAction
    data object Redo : KeyAction
    data object OpenSettings : KeyAction
    data object OpenInputMethodPicker : KeyAction
    data class ReplaceMathResult(val result: String, val charsToDelete: Int) : KeyAction
    data object CycleCase : KeyAction
    data object CycleFontMode : KeyAction
    data class SetFontMode(val mode: UnicodeFontConverter.UnicodeFontMode) : KeyAction
    data object ToggleOneHanded : KeyAction
    data object ToggleVoiceInput : KeyAction
    data object ToggleTranslate : KeyAction
    data class PerformTranslation(val text: String, val targetLang: String) : KeyAction
    data object ToggleFloatingMode : KeyAction
    data object ClearTranslatorText : KeyAction
    data class SetTranslatorTargetLang(val targetLang: String) : KeyAction
}

/**
 * Universal Unexpected Keyboard Fn-Layer Mappings (GPL-3.0).
 * Duplicate letter -> F-key entries removed; digits 1-0 -> F1-F10, -/= -> F11/F12.
 */
val FN_MAP: Map<String, String> = mapOf(
    "1" to "F1", "2" to "F2", "3" to "F3", "4" to "F4", "5" to "F5",
    "6" to "F6", "7" to "F7", "8" to "F8", "9" to "F9", "0" to "F10",
    "-" to "F11", "=" to "F12",
    "e" to "€", "r" to "₹",
    "y" to "¥", "u" to "µ", "o" to "œ", "p" to "₽",
    "a" to "æ", "s" to "§",
    "h" to "₴", "l" to "£",
    "z" to "₿", "c" to "¢", "v" to "√", "b" to "₱",
    "n" to "ñ",
    "<" to "«", ">" to "»", "{" to "‹", "}" to "›",
    "[" to "‘", "]" to "’", "(" to "“", ")" to "”",
    "'" to "‚", "\"" to "„", "_" to "—",
    "^" to "¬", "%" to "‰", "*" to "°",
    "." to "…", "," to "·", "!" to "¡", "?" to "¿",
    "|" to "¦", "§" to "¶", "†" to "‡"
)

val F_KEY_CODES: Map<String, Int> = mapOf(
    "F1" to KeyEvent.KEYCODE_F1, "F2" to KeyEvent.KEYCODE_F2, "F3" to KeyEvent.KEYCODE_F3,
    "F4" to KeyEvent.KEYCODE_F4, "F5" to KeyEvent.KEYCODE_F5, "F6" to KeyEvent.KEYCODE_F6,
    "F7" to KeyEvent.KEYCODE_F7, "F8" to KeyEvent.KEYCODE_F8, "F9" to KeyEvent.KEYCODE_F9,
    "F10" to KeyEvent.KEYCODE_F10, "F11" to KeyEvent.KEYCODE_F11, "F12" to KeyEvent.KEYCODE_F12
)

@Stable
class EngineVisualState {
    var highlightedKeyId by mutableStateOf<String?>(null)
    var activeSlot by mutableStateOf<Int?>(null)
    var pressedKeyIds by mutableStateOf<Set<String>>(emptySet())
}

val LocalPointerEngine = staticCompositionLocalOf<PointerEngine?> { null }
val LocalEngineVisualState = staticCompositionLocalOf<EngineVisualState?> { null }
private var keyInstanceCounter = 0L

private fun Modifier.pointerEngineHost(pointerEngine: PointerEngine?): Modifier {
    if (pointerEngine == null) return this
    return this
        .onGloballyPositioned { coords ->
            pointerEngine.hostCoordinates = coords
            if (coords.size.width > 0) {
                pointerEngine.unitKeyWidthPx = coords.size.width / 10f
            }
            pointerEngine.refreshRegisteredBounds()
        }
        .pointerInput(pointerEngine) {
            awaitPointerEventScope {
                val trackedPointers = HashSet<Long>()
                while (true) {
                    val event = awaitPointerEvent()
                    val host = pointerEngine.hostCoordinates
                    val seenThisFrame = HashSet<Long>()
                    for (change in event.changes) {
                        val id = change.id.value
                        val pos = change.position
                        val windowY = if (host != null && host.isAttached) {
                            host.localToWindow(pos).y
                        } else {
                            pos.y
                        }
                        when {
                            change.pressed && !change.previousPressed -> {
                                trackedPointers.add(id)
                                seenThisFrame.add(id)
                                pointerEngine.onPointerDown(id, pos.x, pos.y, windowY)
                                change.consume()
                            }
                            change.pressed && change.previousPressed -> {
                                seenThisFrame.add(id)
                                if (change.position != change.previousPosition) {
                                    pointerEngine.onPointerMove(id, pos.x, pos.y, windowY)
                                }
                                change.consume()
                            }
                            !change.pressed && change.previousPressed -> {
                                trackedPointers.remove(id)
                                pointerEngine.onPointerUp(id)
                                change.consume()
                            }
                        }
                    }
                    if (event.type == PointerEventType.Exit || trackedPointers.isNotEmpty()) {
                        val iter = trackedPointers.iterator()
                        while (iter.hasNext()) {
                            val activeId = iter.next()
                            if (activeId !in seenThisFrame) {
                                iter.remove()
                                pointerEngine.onPointerCancel(activeId)
                            }
                        }
                    }
                }
            }
        }
}

/**
 * Immutable key definition model.
 * Holds center character, 4 corner secondary glyphs, and optional cardinal/slider/action slots.
 */
@Immutable
data class KeyItem(
    val center: String,
    val topLeft: String? = null,
    val topRight: String? = null,
    val bottomLeft: String? = null,
    val bottomRight: String? = null,
    val specialLabel: String? = null,
    val icon: ImageVector? = null,
    val weight: Float = 1f,
    val isModifierKey: Boolean = false,
    val customAction: ((SwipeDirection, KeyboardModifierState) -> KeyAction)? = null,
    val north: String? = null,
    val south: String? = null,
    val west: String? = null,
    val east: String? = null,
    val longPressText: String? = null,
    val slotActions: Map<Int, KeySlotBehavior>? = null
) {
    fun resolveCharacter(direction: SwipeDirection, isShifted: Boolean): String? {
        val base = when (direction) {
            SwipeDirection.CENTER -> center
            SwipeDirection.TOP_LEFT -> topLeft
            SwipeDirection.TOP_RIGHT -> topRight
            SwipeDirection.BOTTOM_LEFT -> bottomLeft
            SwipeDirection.BOTTOM_RIGHT -> bottomRight
            else -> center
        } ?: return null

        return if (isShifted && base.length == 1 && base[0].isLetter()) {
            base.uppercase()
        } else {
            base
        }
    }
}

/**
 * Ultra-fast Canvas Key Composable.
 * Renders center character and 4 corners via Compose Canvas nativeCanvas.drawText.
 * NO auto-repeat on letter keys (long-press will not type multiple times).
 * Real-time corner highlight on diagonal drag with tactile haptic tick.
 */
@Composable
fun RowScope.CanvasKey(
    keyItem: KeyItem,
    modifierState: KeyboardModifierState,
    keyHeight: Dp = 70.dp,
    thresholdPx: Float = 34f,
    hapticFeedbackEnabled: Boolean = true,
    onAction: (KeyAction) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalKeyboardColors.current
    val view = LocalView.current
    val density = LocalDensity.current
    val pointerEngine = LocalPointerEngine.current
    val engineVisualState = LocalEngineVisualState.current
    val keyId = remember { "ck_${++keyInstanceCounter}" }
    var localActiveDirection by remember { mutableStateOf<SwipeDirection?>(null) }

    val activeDirection: SwipeDirection? = if (pointerEngine != null && engineVisualState != null) {
        when {
            engineVisualState.highlightedKeyId == keyId ->
                engineVisualState.activeSlot?.let { PointerEngine.slotToSwipeDirection(it) } ?: SwipeDirection.CENTER
            keyId in engineVisualState.pressedKeyIds -> SwipeDirection.CENTER
            else -> null
        }
    } else {
        localActiveDirection
    }

    if (pointerEngine != null) {
        SideEffect {
            pointerEngine.updateKeyItem(keyId, keyItem)
        }
        DisposableEffect(keyId, pointerEngine) {
            onDispose {
                pointerEngine.unregisterKey(keyId)
            }
        }
    }

    val currentModifierState by rememberUpdatedState(modifierState)
    val currentKeyItem by rememberUpdatedState(keyItem)
    val currentOnAction by rememberUpdatedState(onAction)

    val isShiftedOrCaps = modifierState.isShifted || modifierState.isCapsLock
    val isThisModifierActive = when {
        keyItem.specialLabel == "Ctrl" || keyItem.specialLabel == "CTRL" ->
            modifierState.isCtrlActive || modifierState.isMetaActive
        keyItem.specialLabel == "Alt" || keyItem.specialLabel == "ALT" -> modifierState.isAltActive
        keyItem.specialLabel == "Fn" || keyItem.specialLabel == "FN" -> modifierState.isFnActive
        keyItem.specialLabel == "Shift" || keyItem.specialLabel == "SHIFT" || keyItem.center == "⇧" || keyItem.center == "⇪" ->
            modifierState.isShifted || modifierState.isCapsLock
        else -> false
    }

    val isActionOrModifier = keyItem.specialLabel != null ||
            keyItem.center in listOf("Enter", "Ctrl", "Alt", "Fn", "Shift", "Space", "⌫", "⏎", "⇧", "⇪", "ABC", "Esc", "Tab", "↕")

    val backgroundColor = when {
        isThisModifierActive -> colors.keyBackgroundModifierActive
        activeDirection != null -> colors.keyBackgroundPressed
        else -> colors.keyBackgroundNormal
    }
    val borderColor = if (isThisModifierActive) colors.keyBorderActiveColor else colors.keyBorderColor

    val centerPaint = remember {
        Paint().apply {
            isAntiAlias = true
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
    }

    val cornerPaint = remember {
        Paint().apply {
            isAntiAlias = true
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
        }
    }

    // Proportional text sizing: Large, bold center characters (26sp) like Unexpected Keyboard
    val centerTextSizePx = with(density) {
        if (isActionOrModifier) {
            if (keyItem.center.length > 3) 13.sp.toPx() else 16.sp.toPx()
        } else {
            26.sp.toPx()
        }
    }
    val cornerTextSizePx = with(density) { 12.5.sp.toPx() }
    val cornerActiveTextSizePx = with(density) { 15.sp.toPx() }
    val cornerRadiusPx = with(density) { colors.keyCornerRadius.toPx() }
    val borderWidthPx = with(density) { colors.keyBorderWidth.toPx() }
    val paddingPx = with(density) { 6.dp.toPx() }

    val gestureModifier = if (pointerEngine != null) {
        Modifier.onGloballyPositioned { coords ->
            pointerEngine.registerKey(
                RegisteredKey(
                    id = keyId,
                    keyItem = currentKeyItem,
                    bounds = KeyBounds(0f, 0f, 0f, 0f),
                    isSpacebar = false,
                    layoutCoordinates = coords
                )
            )
        }
    } else {
        Modifier.pointerInput(thresholdPx, hapticFeedbackEnabled) {
            coroutineScope {
                while (isActive) {
                    awaitPointerEventScope {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val pointerId = down.id
                        var currentDir = SwipeDirection.CENTER
                        localActiveDirection = SwipeDirection.CENTER
                        var hasEmitted = false

                        if (hapticFeedbackEnabled) {
                            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                        }

                        val repeatJob = if (currentKeyItem.center == "⌫") {
                            launch {
                                delay(400L)
                                var repeatCount = 0
                                while (isActive) {
                                    hasEmitted = true
                                    repeatCount++
                                    currentOnAction(KeyAction.Backspace(deleteWord = repeatCount >= 10))
                                    if (hapticFeedbackEnabled) {
                                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                    }
                                    delay(50L)
                                }
                            }
                        } else null

                        try {
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == pointerId }
                                if (change == null || !change.pressed) {
                                    repeatJob?.cancel()
                                    if (!hasEmitted) {
                                        val dirToCommit = currentDir
                                        val liveMod = currentModifierState
                                        val liveShifted = liveMod.isShifted || liveMod.isCapsLock
                                        val item = currentKeyItem
                                        if (item.customAction != null) {
                                            currentOnAction(item.customAction.invoke(dirToCommit, liveMod))
                                        } else {
                                            val char = item.resolveCharacter(dirToCommit, liveShifted)
                                            if (char != null) {
                                                currentOnAction(KeyAction.CommitText(char))
                                            }
                                        }
                                    }
                                    localActiveDirection = null
                                    break
                                }

                                val offset = change.position - down.position
                                val newDir = resolveSwipeDirection(offset.x, offset.y, thresholdPx)
                                if (newDir != currentDir) {
                                    currentDir = newDir
                                    localActiveDirection = newDir
                                    if (hapticFeedbackEnabled) {
                                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                    }
                                    if (newDir != SwipeDirection.CENTER) {
                                        repeatJob?.cancel()
                                    }
                                }
                                change.consume()
                            }
                        } finally {
                            repeatJob?.cancel()
                            localActiveDirection = null
                        }
                    }
                }
            }
        }
    }

    Box(
        modifier = modifier
            .weight(keyItem.weight)
            .height(keyHeight)
            .padding(horizontal = 1.5.dp, vertical = 2.dp)
            .then(gestureModifier)
            .testTag("key_${keyItem.specialLabel ?: keyItem.center}")
    ) {
        androidx.compose.foundation.Canvas(modifier = Modifier.matchParentSize()) {
            val canvasWidth = size.width
            val canvasHeight = size.height

            // 1. Draw Key Background
            drawRoundRect(
                color = backgroundColor,
                size = size,
                cornerRadius = CornerRadius(cornerRadiusPx, cornerRadiusPx)
            )

            // 2. Draw Key Border
            drawRoundRect(
                color = borderColor,
                size = size,
                cornerRadius = CornerRadius(cornerRadiusPx, cornerRadiusPx),
                style = Stroke(width = borderWidthPx)
            )

            val native = drawContext.canvas.nativeCanvas

            // 3. Draw Center Label / Character
            val centerText = keyItem.specialLabel ?: run {
                if (modifierState.isFnActive && keyItem.center.length == 1) {
                    FN_MAP[keyItem.center.lowercase()] ?: keyItem.center
                } else if (isShiftedOrCaps && keyItem.center.length == 1 && keyItem.center[0].isLetter()) {
                    keyItem.center.uppercase()
                } else {
                    keyItem.center
                }
            }

            centerPaint.textSize = centerTextSizePx
            centerPaint.color = when {
                isThisModifierActive -> colors.textCenterActive.toArgb()
                activeDirection == SwipeDirection.CENTER -> colors.textCenterActive.toArgb()
                else -> colors.textCenterNormal.toArgb()
            }
            centerPaint.typeface = when {
                keyItem.center.length == 1 && keyItem.center[0].isLetter() ->
                    Typeface.create(Typeface.SERIF, Typeface.BOLD_ITALIC)
                activeDirection == SwipeDirection.CENTER || isThisModifierActive ->
                    Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
                else ->
                    Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
            }

            val centerFontMetrics = centerPaint.fontMetrics
            val centerBaseline = (canvasHeight / 2f) - (centerFontMetrics.ascent + centerFontMetrics.descent) / 2f
            native.drawText(centerText, canvasWidth / 2f, centerBaseline, centerPaint)

            // 4. Draw 4 Corner Symbols via Crisp Vector Renderer (Zero colored emojis!)
            // Top-Left Corner
            keyItem.topLeft?.let { sym ->
                val isCornerActive = activeDirection == SwipeDirection.TOP_LEFT
                val activeSize = if (isCornerActive) cornerActiveTextSizePx else cornerTextSizePx
                cornerPaint.textSize = activeSize
                cornerPaint.color = if (isCornerActive) colors.textCornerHighlight.toArgb() else colors.textCornerNormal.toArgb()
                cornerPaint.typeface = if (isCornerActive) Typeface.create(Typeface.MONOSPACE, Typeface.BOLD) else Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
                cornerPaint.textAlign = Paint.Align.LEFT
                val fm = cornerPaint.fontMetrics
                val baseline = paddingPx - fm.ascent
                val cX = paddingPx + activeSize * 0.45f
                val cY = paddingPx + activeSize * 0.45f
                drawKeyCornerVector(native, sym, paddingPx, baseline, cX, cY, cornerPaint, activeSize)
            }

            // Top-Right Corner
            keyItem.topRight?.let { sym ->
                val isCornerActive = activeDirection == SwipeDirection.TOP_RIGHT
                val activeSize = if (isCornerActive) cornerActiveTextSizePx else cornerTextSizePx
                cornerPaint.textSize = activeSize
                cornerPaint.color = if (isCornerActive) colors.textCornerHighlight.toArgb() else colors.textCornerNormal.toArgb()
                cornerPaint.typeface = if (isCornerActive) Typeface.create(Typeface.MONOSPACE, Typeface.BOLD) else Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
                cornerPaint.textAlign = Paint.Align.RIGHT
                val fm = cornerPaint.fontMetrics
                val baseline = paddingPx - fm.ascent
                val cX = canvasWidth - paddingPx - activeSize * 0.45f
                val cY = paddingPx + activeSize * 0.45f
                drawKeyCornerVector(native, sym, canvasWidth - paddingPx, baseline, cX, cY, cornerPaint, activeSize)
            }

            // Bottom-Left Corner
            keyItem.bottomLeft?.let { sym ->
                val isCornerActive = activeDirection == SwipeDirection.BOTTOM_LEFT
                val activeSize = if (isCornerActive) cornerActiveTextSizePx else cornerTextSizePx
                cornerPaint.textSize = activeSize
                cornerPaint.color = if (isCornerActive) colors.textCornerHighlight.toArgb() else colors.textCornerNormal.toArgb()
                cornerPaint.typeface = if (isCornerActive) Typeface.create(Typeface.MONOSPACE, Typeface.BOLD) else Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
                cornerPaint.textAlign = Paint.Align.LEFT
                val fm = cornerPaint.fontMetrics
                val baseline = canvasHeight - paddingPx - fm.descent
                val cX = paddingPx + activeSize * 0.45f
                val cY = canvasHeight - paddingPx - activeSize * 0.45f
                drawKeyCornerVector(native, sym, paddingPx, baseline, cX, cY, cornerPaint, activeSize)
            }

            // Bottom-Right Corner
            keyItem.bottomRight?.let { sym ->
                val isCornerActive = activeDirection == SwipeDirection.BOTTOM_RIGHT
                val activeSize = if (isCornerActive) cornerActiveTextSizePx else cornerTextSizePx
                cornerPaint.textSize = activeSize
                cornerPaint.color = if (isCornerActive) colors.textCornerHighlight.toArgb() else colors.textCornerNormal.toArgb()
                cornerPaint.typeface = if (isCornerActive) Typeface.create(Typeface.MONOSPACE, Typeface.BOLD) else Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
                cornerPaint.textAlign = Paint.Align.RIGHT
                val fm = cornerPaint.fontMetrics
                val baseline = canvasHeight - paddingPx - fm.descent
                val cX = canvasWidth - paddingPx - activeSize * 0.45f
                val cY = canvasHeight - paddingPx - activeSize * 0.45f
                drawKeyCornerVector(native, sym, canvasWidth - paddingPx, baseline, cX, cY, cornerPaint, activeSize)
            }
        }
    }
}

/**
 * Renders key corner symbols as crisp monochrome vector graphics matching the theme color.
 * Eliminates platform-substituted colored emojis on key surfaces.
 */
private fun drawKeyCornerVector(
    native: android.graphics.Canvas,
    sym: String,
    x: Float,
    baseline: Float,
    centerX: Float,
    centerY: Float,
    paint: Paint,
    sizePx: Float
) {
    when (sym) {
        "⚙" -> {
            val rOuter = sizePx * 0.45f
            val rInner = sizePx * 0.22f
            val strokePaint = Paint(paint).apply {
                style = Paint.Style.STROKE
                strokeWidth = sizePx * 0.15f
            }
            native.drawCircle(centerX, centerY, rInner, strokePaint)
            for (i in 0 until 6) {
                val angle = (i * Math.PI / 3.0).toFloat()
                val x1 = centerX + rInner * kotlin.math.cos(angle)
                val y1 = centerY + rInner * kotlin.math.sin(angle)
                val x2 = centerX + rOuter * kotlin.math.cos(angle)
                val y2 = centerY + rOuter * kotlin.math.sin(angle)
                native.drawLine(x1, y1, x2, y2, strokePaint)
            }
        }
        "☺" -> {
            val r = sizePx * 0.44f
            val strokePaint = Paint(paint).apply {
                style = Paint.Style.STROKE
                strokeWidth = sizePx * 0.13f
            }
            val fillPaint = Paint(paint).apply {
                style = Paint.Style.FILL
            }
            native.drawCircle(centerX, centerY, r, strokePaint)
            val eyeOffX = r * 0.38f
            val eyeOffY = r * 0.25f
            val eyeR = r * 0.16f
            native.drawCircle(centerX - eyeOffX, centerY - eyeOffY, eyeR, fillPaint)
            native.drawCircle(centerX + eyeOffX, centerY - eyeOffY, eyeR, fillPaint)
            val smileRect = android.graphics.RectF(
                centerX - r * 0.55f,
                centerY - r * 0.2f,
                centerX + r * 0.55f,
                centerY + r * 0.55f
            )
            native.drawArc(smileRect, 20f, 140f, false, strokePaint)
        }
        "⎘" -> {
            val w = sizePx * 0.65f
            val h = sizePx * 0.85f
            val left = centerX - w / 2f
            val top = centerY - h / 2f
            val strokePaint = Paint(paint).apply {
                style = Paint.Style.STROKE
                strokeWidth = sizePx * 0.13f
            }
            val fillPaint = Paint(paint).apply {
                style = Paint.Style.FILL
            }
            val rect = android.graphics.RectF(left, top + sizePx * 0.15f, left + w, top + h)
            native.drawRoundRect(rect, sizePx * 0.1f, sizePx * 0.1f, strokePaint)
            val clipW = w * 0.55f
            val clipH = sizePx * 0.18f
            val clipRect = android.graphics.RectF(centerX - clipW / 2f, top, centerX + clipW / 2f, top + clipH)
            native.drawRoundRect(clipRect, sizePx * 0.08f, sizePx * 0.08f, fillPaint)
        }
        "❐" -> {
            val s = sizePx * 0.55f
            val strokePaint = Paint(paint).apply {
                style = Paint.Style.STROKE
                strokeWidth = sizePx * 0.13f
            }
            native.drawRoundRect(
                android.graphics.RectF(centerX - s * 0.2f, centerY - s * 0.7f, centerX + s * 0.7f, centerY + s * 0.2f),
                sizePx * 0.08f, sizePx * 0.08f, strokePaint
            )
            native.drawRoundRect(
                android.graphics.RectF(centerX - s * 0.7f, centerY - s * 0.2f, centerX + s * 0.2f, centerY + s * 0.7f),
                sizePx * 0.08f, sizePx * 0.08f, strokePaint
            )
        }
        "⌨" -> {
            val w = sizePx * 0.85f
            val h = sizePx * 0.55f
            val left = centerX - w / 2f
            val top = centerY - h / 2f
            val strokePaint = Paint(paint).apply {
                style = Paint.Style.STROKE
                strokeWidth = sizePx * 0.12f
            }
            native.drawRoundRect(android.graphics.RectF(left, top, left + w, top + h), sizePx * 0.08f, sizePx * 0.08f, strokePaint)
            val spacePaint = Paint(paint).apply {
                style = Paint.Style.STROKE
                strokeWidth = sizePx * 0.14f
            }
            native.drawLine(centerX - w * 0.25f, top + h * 0.72f, centerX + w * 0.25f, top + h * 0.72f, spacePaint)
        }
        else -> {
            native.drawText(sym, x, baseline, paint)
        }
    }
}

/**
 * Production Spacebar Trackpad Key:
 * - Tap: commits space (" ")
 * - Left/Right swipe: scrubs cursor smoothly with tactile haptic ticks
 * - Long-press: continuous auto-repeat space
 */
@Composable
fun RowScope.SpacebarTrackpadKey(
    keyHeight: Dp,
    hapticFeedbackEnabled: Boolean = true,
    onAction: (KeyAction) -> Unit,
    modifier: Modifier = Modifier,
    weight: Float = 4.4f
) {
    val colors = LocalKeyboardColors.current
    val view = LocalView.current
    val density = LocalDensity.current
    val pointerEngine = LocalPointerEngine.current
    val engineVisualState = LocalEngineVisualState.current
    val keyId = remember { "space_${++keyInstanceCounter}" }
    var localIsPressed by remember { mutableStateOf(false) }
    val isPressed = if (pointerEngine != null && engineVisualState != null) {
        keyId in engineVisualState.pressedKeyIds
    } else {
        localIsPressed
    }
    val spaceKeyItem = remember {
        KeyItem(
            center = " ",
            west = "◄",
            east = "►",
            specialLabel = "Space",
            slotActions = mapOf(
                0 to KeySlotBehavior.Text(" ", repeatable = true),
                5 to KeySlotBehavior.Slider(SliderKind.CURSOR_LEFT),
                6 to KeySlotBehavior.Slider(SliderKind.CURSOR_RIGHT)
            )
        )
    }
    if (pointerEngine != null) {
        DisposableEffect(keyId, pointerEngine) {
            onDispose {
                pointerEngine.unregisterKey(keyId)
            }
        }
    }

    val cornerRadiusPx = with(density) { colors.keyCornerRadius.toPx() }
    val borderWidthPx = with(density) { colors.keyBorderWidth.toPx() }
    val spaceTextSizePx = with(density) { 15.sp.toPx() }
    val arrowTextSizePx = with(density) { 13.sp.toPx() }
    val paddingPx = with(density) { 10.dp.toPx() }

    val paint = remember {
        Paint().apply {
            isAntiAlias = true
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
    }

    val spaceGestureModifier = if (pointerEngine != null) {
        Modifier.onGloballyPositioned { coords ->
            pointerEngine.registerKey(
                RegisteredKey(
                    id = keyId,
                    keyItem = spaceKeyItem,
                    bounds = KeyBounds(0f, 0f, 0f, 0f),
                    isSpacebar = true,
                    layoutCoordinates = coords
                )
            )
        }
    } else {
        Modifier.pointerInput(hapticFeedbackEnabled) {
            coroutineScope {
                while (isActive) {
                    awaitPointerEventScope {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val pointerId = down.id
                        val startX = down.position.x
                        var lastDispatchedX = startX
                        var isScrubbing = false
                        var hasEmittedRepeat = false
                        localIsPressed = true
                        if (hapticFeedbackEnabled) {
                            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                        }

                        val repeatJob = launch {
                            delay(450L)
                            while (isActive && !isScrubbing) {
                                hasEmittedRepeat = true
                                onAction(KeyAction.CommitText(" "))
                                if (hapticFeedbackEnabled) {
                                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                }
                                delay(60L)
                            }
                        }

                        try {
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == pointerId }
                                if (change == null || !change.pressed) {
                                    repeatJob.cancel()
                                    if (!isScrubbing && !hasEmittedRepeat) {
                                        onAction(KeyAction.CommitText(" "))
                                    }
                                    localIsPressed = false
                                    break
                                }

                                val currentX = change.position.x
                                val totalDistance = abs(currentX - startX)
                                val stepThreshold = 22f

                                if (totalDistance > stepThreshold) {
                                    isScrubbing = true
                                    repeatJob.cancel()

                                    val deltaX = currentX - lastDispatchedX
                                    if (deltaX <= -stepThreshold) {
                                        val steps = (-deltaX / stepThreshold).toInt()
                                        repeat(steps) { onAction(KeyAction.MoveCursor(-1)) }
                                        lastDispatchedX += steps * -stepThreshold
                                        if (hapticFeedbackEnabled) {
                                            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                        }
                                    } else if (deltaX >= stepThreshold) {
                                        val steps = (deltaX / stepThreshold).toInt()
                                        repeat(steps) { onAction(KeyAction.MoveCursor(1)) }
                                        lastDispatchedX += steps * stepThreshold
                                        if (hapticFeedbackEnabled) {
                                            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                        }
                                    }
                                }
                                change.consume()
                            }
                        } finally {
                            repeatJob.cancel()
                            localIsPressed = false
                        }
                    }
                }
            }
        }
    }

    Box(
        modifier = modifier
            .weight(weight)
            .height(keyHeight)
            .padding(horizontal = 1.5.dp, vertical = 2.dp)
            .then(spaceGestureModifier)
            .testTag("key_SPACE")
    ) {
        androidx.compose.foundation.Canvas(modifier = Modifier.matchParentSize()) {
            val canvasWidth = size.width
            val canvasHeight = size.height

            drawRoundRect(
                color = if (isPressed) colors.keyBackgroundPressed else colors.keyBackgroundNormal,
                size = size,
                cornerRadius = CornerRadius(cornerRadiusPx, cornerRadiusPx)
            )

            drawRoundRect(
                color = colors.keyBorderColor,
                size = size,
                cornerRadius = CornerRadius(cornerRadiusPx, cornerRadiusPx),
                style = Stroke(width = borderWidthPx)
            )

            // Draw dynamic country language label (e.g. "English (IN)", "English (US)")
            val countryCode = java.util.Locale.getDefault().country.uppercase()
            val countryLabel = when (countryCode) {
                "IN" -> "English (IN)"
                "US" -> "English (US)"
                "GB" -> "English (UK)"
                "CA" -> "English (CA)"
                "AU" -> "English (AU)"
                else -> if (countryCode.isNotBlank()) "English ($countryCode)" else "English"
            }

            paint.textSize = with(density) { 12.sp.toPx() }
            paint.color = colors.textCenterNormal.toArgb()
            val fm = paint.fontMetrics
            val baseline = (canvasHeight / 2f) - (fm.ascent + fm.descent) / 2f
            drawContext.canvas.nativeCanvas.drawText(countryLabel, canvasWidth / 2f, baseline, paint)

            // Draw left arrow "◄" and right arrow "►" indicators for trackpad
            paint.textSize = arrowTextSizePx
            paint.color = colors.textCornerNormal.toArgb()
            val fmArrow = paint.fontMetrics
            val baselineArrow = (canvasHeight / 2f) - (fmArrow.ascent + fmArrow.descent) / 2f
            drawContext.canvas.nativeCanvas.drawText("◄", paddingPx, baselineArrow, paint)
            drawContext.canvas.nativeCanvas.drawText("►", canvasWidth - paddingPx, baselineArrow, paint)
        }
    }
}

/**
 * Master responsive Keyboard Composable supporting:
 * - Dynamic key height adjustment (slider controlled, default 70dp)
 * - 4-state corner swipes on Compose Canvas (zero lag)
 * - Unexpected Keyboard layout: Row 2 centered, Row 3 has Shift & Backspace on opposite ends
 * - Bottom Row with swipe gestures on Ctrl & Fn
 * - Spacebar Trackpad cursor scrubbing
 * - Full Dedicated Number Pad (matches Unexpected Keyboard)
 * - Clean Top Bar without confusing duplicate icons
 */
@Composable
fun KeyboardLayout(
    modifierState: KeyboardModifierState,
    themeMode: KeyboardThemeMode = KeyboardThemeMode.AMOLED_BLACK,
    viewMode: KeyboardViewMode = KeyboardViewMode.QWERTY,
    showNumberRow: Boolean = false,
    keyHeightDp: Int = 70,
    swipeSensitivityPx: Float = 34f,
    hapticEnabled: Boolean = true,
    activeMathResult: MathCalculatorEngine.MathDetectionResult? = null,
    fontMode: UnicodeFontConverter.UnicodeFontMode = UnicodeFontConverter.UnicodeFontMode.NORMAL,
    oneHandedMode: OneHandedMode = OneHandedMode.FULL_WIDTH,
    isVoiceListening: Boolean = false,
    voiceTranscription: String = "",
    isTranslatorOpen: Boolean = false,
    translatorText: String = "",
    translatorTargetLang: String = "en",
    isFloatingMode: Boolean = false,
    onAction: (KeyAction) -> Unit,
    modifier: Modifier = Modifier,
    pointerEngine: PointerEngine? = null,
    engineVisualState: EngineVisualState? = null
) {
    val colors = remember(themeMode) { KeyboardColorScheme.fromMode(themeMode) }
    var currentMode by remember(viewMode) { mutableStateOf(viewMode) }
    var floatingOffset by remember { mutableStateOf(IntOffset(0, 0)) }

    CompositionLocalProvider(
        LocalKeyboardColors provides colors,
        LocalPointerEngine provides pointerEngine,
        LocalEngineVisualState provides engineVisualState
    ) {
        BoxWithConstraints(
            modifier = modifier
                .fillMaxWidth()
                .background(colors.surfaceBackground)
        ) {
            val totalWidth = maxWidth
            val numRows = if (showNumberRow) 5 else 4
            val calculatedKeyHeight = when {
                totalWidth > 600.dp -> if (showNumberRow) (keyHeightDp * 0.95f).dp else (keyHeightDp * 1.05f).dp
                totalWidth < 360.dp -> if (showNumberRow) (keyHeightDp * 0.90f).dp else (keyHeightDp * 0.98f).dp
                else -> if (showNumberRow) (keyHeightDp * 0.92f).dp else keyHeightDp.dp
            }
            val totalContentHeight = calculatedKeyHeight * numRows + 10.dp

            val keyboardContent: @Composable () -> Unit = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 720.dp)
                        .padding(horizontal = 2.dp, vertical = 2.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    // --- TOP QUICK ACTION TOOLBAR (Clean, unambiguous tools) ---
                    KeyboardTopToolbar(
                        activeMode = currentMode,
                        currentThemeMode = themeMode,
                        colors = colors,
                        showNumberRow = showNumberRow,
                        activeMathResult = activeMathResult,
                        fontMode = fontMode,
                        oneHandedMode = oneHandedMode,
                        isVoiceListening = isVoiceListening,
                        isTranslatorOpen = isTranslatorOpen,
                        isFloatingMode = isFloatingMode,
                        onModeChange = { newMode ->
                            currentMode = newMode
                            onAction(KeyAction.SwitchMode(newMode))
                        },
                        onAction = onAction
                    )

                    // Voice Listening Banner
                    if (isVoiceListening) {
                        VoiceListeningBanner(
                            colors = colors,
                            transcription = voiceTranscription,
                            onStop = { onAction(KeyAction.ToggleVoiceInput) }
                        )
                    }

                    // Live In-Keyboard Translation Bar
                    if (isTranslatorOpen) {
                        TranslationBar(
                            text = translatorText,
                            colors = colors,
                            selectedTargetLang = translatorTargetLang,
                            onAction = onAction,
                            onClose = { onAction(KeyAction.ToggleTranslate) }
                        )
                    }

                    // --- MAIN CONTENT BASED ON ACTIVE VIEW MODE ---
                    when (currentMode) {
                        KeyboardViewMode.QWERTY -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .pointerEngineHost(pointerEngine),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                QwertyKeyboardContent(
                                    modifierState = modifierState,
                                    keyHeight = calculatedKeyHeight,
                                    showNumberRow = showNumberRow,
                                    thresholdPx = swipeSensitivityPx,
                                    hapticEnabled = hapticEnabled,
                                    onAction = onAction,
                                    onSwitchMode = { newMode ->
                                        currentMode = newMode
                                        onAction(KeyAction.SwitchMode(newMode))
                                    }
                                )
                            }
                        }
                        KeyboardViewMode.NUMERIC_SYMBOLS -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .pointerEngineHost(pointerEngine),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                NumericSymbolsKeyboardContent(
                                    modifierState = modifierState,
                                    keyHeight = calculatedKeyHeight,
                                    thresholdPx = swipeSensitivityPx,
                                    hapticEnabled = hapticEnabled,
                                    onAction = onAction,
                                    onSwitchMode = { newMode ->
                                        currentMode = newMode
                                        onAction(KeyAction.SwitchMode(newMode))
                                    }
                                )
                            }
                        }
                        KeyboardViewMode.CLIPBOARD -> {
                            ClipboardHistoryContent(
                                colors = colors,
                                panelHeight = totalContentHeight,
                                onAction = onAction,
                                onClose = {
                                    currentMode = KeyboardViewMode.QWERTY
                                    onAction(KeyAction.SwitchMode(KeyboardViewMode.QWERTY))
                                }
                            )
                        }
                        KeyboardViewMode.EMOJI -> {
                            SystemEmojiPicker(
                                colors = colors,
                                panelHeight = totalContentHeight,
                                onAction = onAction
                            )
                        }
                        KeyboardViewMode.SYMBOLS -> {
                            CustomSymbolsPicker(
                                colors = colors,
                                panelHeight = totalContentHeight,
                                onAction = onAction
                            )
                        }
                    }

                    // Bottom margin for navigation bar and gesture bar clearance
                    Spacer(modifier = Modifier.height(10.dp))
                }
            }

            if (isFloatingMode) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    contentAlignment = Alignment.BottomCenter
                ) {
                    Column(
                        modifier = Modifier
                            .offset { floatingOffset }
                            .widthIn(max = 360.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(colors.surfaceBackground)
                            .border(1.5.dp, colors.keyBorderActiveColor, RoundedCornerShape(14.dp))
                            .padding(bottom = 2.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        // Top Movable Drag Strip
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(28.dp)
                                .clip(RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp))
                                .background(colors.keyBackgroundModifierActive.copy(alpha = 0.85f))
                                .pointerInput(Unit) {
                                    detectDragGestures { change, dragAmount ->
                                        change.consume()
                                        floatingOffset = IntOffset(
                                            x = (floatingOffset.x + dragAmount.x.toInt()).coerceIn(-180, 180),
                                            y = (floatingOffset.y + dragAmount.y.toInt()).coerceIn(-280, 40)
                                        )
                                    }
                                }
                                .padding(horizontal = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text("⠿", fontSize = 13.sp, color = Color.White)
                                Text("Floating Keyboard", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White)
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    "Reset",
                                    fontSize = 10.sp,
                                    color = Color.LightGray,
                                    modifier = Modifier.clickable { floatingOffset = IntOffset.Zero }
                                )
                                Text(
                                    "Dock ✕",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    modifier = Modifier.clickable { onAction(KeyAction.ToggleFloatingMode) }
                                )
                            }
                        }

                        keyboardContent()
                    }
                }
            } else {
                when (oneHandedMode) {
                    OneHandedMode.FULL_WIDTH -> {
                        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            keyboardContent()
                        }
                    }
                    OneHandedMode.LEFT_HANDED -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Bottom
                        ) {
                            Box(modifier = Modifier.weight(0.86f)) {
                                keyboardContent()
                            }
                            Box(modifier = Modifier.weight(0.14f)) {
                                OneHandedSideBar(
                                    colors = colors,
                                    height = totalContentHeight,
                                    onAction = onAction,
                                    onExpand = { onAction(KeyAction.ToggleOneHanded) },
                                    onSwitchSide = { onAction(KeyAction.ToggleOneHanded) }
                                )
                            }
                        }
                    }
                    OneHandedMode.RIGHT_HANDED -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Bottom
                        ) {
                            Box(modifier = Modifier.weight(0.14f)) {
                                OneHandedSideBar(
                                    colors = colors,
                                    height = totalContentHeight,
                                    onAction = onAction,
                                    onExpand = { onAction(KeyAction.ToggleOneHanded) },
                                    onSwitchSide = { onAction(KeyAction.ToggleOneHanded) }
                                )
                            }
                            Box(modifier = Modifier.weight(0.86f)) {
                                keyboardContent()
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Side action bar for Left/Right one-handed ergonomic thumb typing.
 */
@Composable
private fun OneHandedSideBar(
    colors: KeyboardColorScheme,
    height: Dp,
    onAction: (KeyAction) -> Unit,
    onExpand: () -> Unit,
    onSwitchSide: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(height)
            .padding(vertical = 4.dp, horizontal = 2.dp),
        verticalArrangement = Arrangement.SpaceEvenly,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Expand to full width
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(colors.keyBackgroundNormal)
                .border(1.dp, colors.keyBorderColor, RoundedCornerShape(6.dp))
                .clickable(onClick = onExpand),
            contentAlignment = Alignment.Center
        ) {
            Text("⤢", color = colors.textCenterNormal, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }

        // Switch side
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(colors.keyBackgroundNormal)
                .border(1.dp, colors.keyBorderColor, RoundedCornerShape(6.dp))
                .clickable(onClick = onSwitchSide),
            contentAlignment = Alignment.Center
        ) {
            Text("⇄", color = colors.textCenterNormal, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }

        // Cursor Left
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(colors.keyBackgroundNormal)
                .border(1.dp, colors.keyBorderColor, RoundedCornerShape(6.dp))
                .clickable { onAction(KeyAction.MoveCursor(-1)) },
            contentAlignment = Alignment.Center
        ) {
            Text("◄", color = colors.textCenterNormal, fontSize = 14.sp)
        }

        // Cursor Right
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(colors.keyBackgroundNormal)
                .border(1.dp, colors.keyBorderColor, RoundedCornerShape(6.dp))
                .clickable { onAction(KeyAction.MoveCursor(1)) },
            contentAlignment = Alignment.Center
        ) {
            Text("►", color = colors.textCenterNormal, fontSize = 14.sp)
        }

        // Backspace
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(colors.keyBackgroundNormal)
                .border(1.dp, colors.keyBorderColor, RoundedCornerShape(6.dp))
                .clickable { onAction(KeyAction.Backspace(deleteWord = false)) },
            contentAlignment = Alignment.Center
        ) {
            Text("⌫", color = colors.textCenterNormal, fontSize = 14.sp)
        }
    }
}

/**
 * Voice-to-Text Listening Banner:
 * Displays active microphone status, live speech transcription text, and stop button.
 */
@Composable
fun VoiceListeningBanner(
    colors: KeyboardColorScheme,
    transcription: String,
    onStop: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(Color(0xFFE53935).copy(alpha = 0.2f))
            .border(1.dp, Color(0xFFE53935), RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.weight(1f)
        ) {
            Text("🎙️", fontSize = 14.sp)
            Text(
                text = if (transcription.isNotEmpty()) transcription else "Listening... speak now",
                color = colors.textCenterNormal,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(4.dp))
                .background(Color(0xFFE53935))
                .clickable(onClick = onStop)
                .padding(horizontal = 8.dp, vertical = 4.dp),
            contentAlignment = Alignment.Center
        ) {
            Text("Stop", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
    }
}

/**
 * Live In-Keyboard Translation Bar:
 * - Translates input text into selected target language and inserts it at cursor.
 * - Allows typing directly with the keyboard into the translator text buffer.
 */
@Composable
fun TranslationBar(
    text: String,
    colors: KeyboardColorScheme,
    selectedTargetLang: String = "en",
    onAction: (KeyAction) -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(colors.keyBackgroundNormal.copy(alpha = 0.95f))
            .border(1.dp, colors.keyBorderActiveColor, RoundedCornerShape(6.dp))
            .padding(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.weight(1f, fill = false)
            ) {
                Icon(
                    imageVector = Icons.Filled.Globe,
                    contentDescription = "Translate",
                    tint = colors.textCornerHighlight,
                    modifier = Modifier.size(16.dp)
                )
                Text("Translate:", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = colors.textCenterNormal)
                Text("Auto ➔", fontSize = 11.sp, color = colors.textCornerNormal)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    TranslatorHelper.SUPPORTED_TARGETS.take(8).forEach { lang ->
                        val isSel = selectedTargetLang == lang.code
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(if (isSel) colors.keyBackgroundModifierActive else colors.keyBackgroundNormal)
                                .clickable { onAction(KeyAction.SetTranslatorTargetLang(lang.code)) }
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = lang.displayName.take(7),
                                fontSize = 10.sp,
                                color = if (isSel) Color.White else colors.textCenterNormal
                            )
                        }
                    }
                }
            }

            Text("✕", fontSize = 13.sp, color = colors.textCornerNormal, modifier = Modifier.clickable(onClick = onClose).padding(2.dp))
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Live Keyboard Input Text display box
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(32.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(colors.surfaceBackground)
                    .border(1.dp, colors.keyBorderColor, RoundedCornerShape(4.dp))
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (text.isEmpty()) {
                    Text("Type on keyboard to translate...", fontSize = 11.sp, color = Color.Gray, modifier = Modifier.weight(1f))
                } else {
                    Text(
                        text = text,
                        fontSize = 12.sp,
                        color = Color.White,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Icon(
                        imageVector = Icons.Default.Clear,
                        contentDescription = "Clear",
                        tint = Color.Gray,
                        modifier = Modifier
                            .size(16.dp)
                            .clickable { onAction(KeyAction.ClearTranslatorText) }
                    )
                }
            }

            // Paste Clip button
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(colors.keyBackgroundNormal)
                    .border(1.dp, colors.keyBorderColor, RoundedCornerShape(4.dp))
                    .clickable {
                        val clip = ClipboardHistoryHelper.getRecentClips(context).firstOrNull()
                        if (!clip.isNullOrEmpty()) {
                            onAction(KeyAction.InsertText(clip))
                        }
                    }
                    .padding(horizontal = 8.dp, vertical = 7.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.ClipboardDoc,
                    contentDescription = "Paste",
                    tint = colors.textCenterNormal,
                    modifier = Modifier.size(15.dp)
                )
            }

            // Translate & Insert button
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(4.dp))
                    .background(if (text.isNotBlank()) colors.keyBackgroundModifierActive else colors.keyBackgroundNormal)
                    .clickable {
                        if (text.isNotBlank()) {
                            onAction(KeyAction.PerformTranslation(text, selectedTargetLang))
                        }
                    }
                    .padding(horizontal = 10.dp, vertical = 7.dp)
            ) {
                Text(
                    text = "Insert ➔",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (text.isNotBlank()) Color.White else Color.Gray
                )
            }
        }
    }
}

/**
 * Clean Top Quick Action Toolbar:
 * - NO duplicate icons, NO confusing heads, NO calendars!
 * - Text Tab for "123" / "ABC" mode toggle
 * - Dedicated Document icon for Clipboard
 * - Smiling face emoji for Emoji Picker
 * - Live Math calculation chip (e.g. 🟰 22500)
 * - Aa 1-tap case cycle
 * - Zero-size Unicode font mode toggle
 * - One-handed mode toggle
 * - Palette for Themes (4 themes)
 * - Instant Undo & Redo
 * - D-Pad cursor navigation
 */
@Composable
private fun KeyboardTopToolbar(
    activeMode: KeyboardViewMode,
    currentThemeMode: KeyboardThemeMode,
    colors: KeyboardColorScheme,
    showNumberRow: Boolean,
    activeMathResult: MathCalculatorEngine.MathDetectionResult? = null,
    fontMode: UnicodeFontConverter.UnicodeFontMode = UnicodeFontConverter.UnicodeFontMode.NORMAL,
    oneHandedMode: OneHandedMode = OneHandedMode.FULL_WIDTH,
    isVoiceListening: Boolean = false,
    isTranslatorOpen: Boolean = false,
    isFloatingMode: Boolean = false,
    onModeChange: (KeyboardViewMode) -> Unit,
    onAction: (KeyAction) -> Unit
) {
    var isThemeSelectorOpen by remember { mutableStateOf(false) }
    var isFontSelectorOpen by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(36.dp)
            .padding(horizontal = 4.dp, vertical = 2.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(colors.keyBackgroundNormal.copy(alpha = 0.5f)),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // Horizontally scrollable tools section
        Row(
            modifier = Modifier
                .weight(1f)
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // ?123 / ABC text button
            ToolbarTextTab(
                text = if (activeMode == KeyboardViewMode.NUMERIC_SYMBOLS) "ABC" else "123",
                isSelected = activeMode == KeyboardViewMode.NUMERIC_SYMBOLS,
                colors = colors,
                onClick = {
                    val target = if (activeMode == KeyboardViewMode.NUMERIC_SYMBOLS) KeyboardViewMode.QWERTY else KeyboardViewMode.NUMERIC_SYMBOLS
                    onModeChange(target)
                }
            )

            // Number Row Toggle (shows "0-9")
            ToolbarTextTab(
                text = "0-9",
                isSelected = showNumberRow,
                colors = colors,
                onClick = { onAction(KeyAction.ToggleNumberRow) }
            )

            // Clipboard Icon
            ToolbarIconButton(
                icon = {
                    Icon(
                        Icons.Filled.ClipboardDoc,
                        contentDescription = "Clipboard",
                        tint = if (activeMode == KeyboardViewMode.CLIPBOARD) colors.textCornerHighlight else colors.textCenterNormal,
                        modifier = Modifier.size(16.dp)
                    )
                },
                onClick = {
                    val target = if (activeMode == KeyboardViewMode.CLIPBOARD) KeyboardViewMode.QWERTY else KeyboardViewMode.CLIPBOARD
                    onModeChange(target)
                }
            )

            // Emoji Face Icon (Vector Smile)
            ToolbarIconButton(
                icon = {
                    Icon(
                        Icons.Filled.Smile,
                        contentDescription = "Emoji Picker",
                        tint = if (activeMode == KeyboardViewMode.EMOJI) colors.textCornerHighlight else colors.textCenterNormal,
                        modifier = Modifier.size(16.dp)
                    )
                },
                onClick = {
                    val target = if (activeMode == KeyboardViewMode.EMOJI) KeyboardViewMode.QWERTY else KeyboardViewMode.EMOJI
                    onModeChange(target)
                }
            )

            // Custom & Categorized Symbols Picker (Vector Star / Symbols)
            ToolbarIconButton(
                icon = {
                    Icon(
                        Icons.Filled.Symbols,
                        contentDescription = "Symbols",
                        tint = if (activeMode == KeyboardViewMode.SYMBOLS) colors.textCornerHighlight else colors.textCenterNormal,
                        modifier = Modifier.size(16.dp)
                    )
                },
                onClick = {
                    val target = if (activeMode == KeyboardViewMode.SYMBOLS) KeyboardViewMode.QWERTY else KeyboardViewMode.SYMBOLS
                    onModeChange(target)
                }
            )

            // Built-in Voice-to-Text (Vector Mic)
            ToolbarIconButton(
                icon = {
                    Icon(
                        Icons.Filled.Mic,
                        contentDescription = "Voice Input",
                        tint = if (isVoiceListening) Color(0xFFFF1744) else colors.textCenterNormal,
                        modifier = Modifier.size(16.dp)
                    )
                },
                onClick = { onAction(KeyAction.ToggleVoiceInput) }
            )

            // Live In-Keyboard Translator (Vector Globe)
            ToolbarIconButton(
                icon = {
                    Icon(
                        Icons.Filled.Globe,
                        contentDescription = "Translate",
                        tint = if (isTranslatorOpen) colors.textCornerHighlight else colors.textCenterNormal,
                        modifier = Modifier.size(16.dp)
                    )
                },
                onClick = { onAction(KeyAction.ToggleTranslate) }
            )

            // Live In-Bar Math Result Chip
            if (activeMathResult != null) {
                Box(
                    modifier = Modifier
                        .height(28.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(colors.keyBackgroundModifierActive)
                        .clickable {
                            onAction(KeyAction.ReplaceMathResult(activeMathResult.resultString, activeMathResult.charsToDelete))
                        }
                        .padding(horizontal = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "🟰 ${activeMathResult.resultString}",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp
                    )
                }
            }

            // Clearly labeled Font Style engine
            ToolbarTextTab(
                text = if (fontMode == UnicodeFontConverter.UnicodeFontMode.NORMAL) "Font Style ▾" else "Font: ${fontMode.previewSample} ▾",
                isSelected = isFontSelectorOpen || fontMode != UnicodeFontConverter.UnicodeFontMode.NORMAL,
                colors = colors,
                onClick = { isFontSelectorOpen = !isFontSelectorOpen }
            )

            // Expandable font selector strip (includes Default font)
            if (isFontSelectorOpen) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.surfaceBackground.copy(alpha = 0.95f))
                        .padding(horizontal = 4.dp, vertical = 2.dp)
                ) {
                    UnicodeFontConverter.UnicodeFontMode.values().forEach { mode ->
                        val isSel = fontMode == mode
                        val label = if (mode == UnicodeFontConverter.UnicodeFontMode.NORMAL) "Default" else mode.previewSample
                        Box(
                            modifier = Modifier
                                .height(26.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(if (isSel) colors.keyBackgroundModifierActive else colors.keyBackgroundNormal)
                                .clickable {
                                    onAction(KeyAction.SetFontMode(mode))
                                    isFontSelectorOpen = false
                                }
                                .padding(horizontal = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = label,
                                fontSize = 11.sp,
                                fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal,
                                color = if (isSel) Color.White else colors.textCenterNormal
                            )
                        }
                    }
                }
            }

            // 1-Tap Case Converter (a↔A)
            ToolbarTextTab(
                text = "a↔A",
                isSelected = false,
                colors = colors,
                onClick = { onAction(KeyAction.CycleCase) }
            )

            // Floating Keyboard Window Toggle
            ToolbarIconButton(
                icon = {
                    Icon(
                        Icons.Filled.FloatingWindow,
                        contentDescription = "Floating Keyboard",
                        tint = if (isFloatingMode) colors.textCornerHighlight else colors.textCenterNormal,
                        modifier = Modifier.size(16.dp)
                    )
                },
                onClick = { onAction(KeyAction.ToggleFloatingMode) }
            )

            // One-Handed Mode Toggle
            ToolbarTextTab(
                text = when (oneHandedMode) {
                    OneHandedMode.FULL_WIDTH -> "⤢"
                    OneHandedMode.LEFT_HANDED -> "◀|"
                    OneHandedMode.RIGHT_HANDED -> "|▶"
                },
                isSelected = oneHandedMode != OneHandedMode.FULL_WIDTH,
                colors = colors,
                onClick = { onAction(KeyAction.ToggleOneHanded) }
            )

            // Theme Palette Icon
            ToolbarIconButton(
                icon = {
                    Icon(
                        Icons.Filled.ThemePalette,
                        contentDescription = "Theme",
                        tint = if (isThemeSelectorOpen) colors.textCornerHighlight else colors.textCenterNormal,
                        modifier = Modifier.size(16.dp)
                    )
                },
                onClick = { isThemeSelectorOpen = !isThemeSelectorOpen }
            )

            // Inline circular color swatches when Theme Selector is open (4 themes)
            if (isThemeSelectorOpen) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(colors.surfaceBackground.copy(alpha = 0.85f))
                        .padding(horizontal = 6.dp, vertical = 3.dp)
                ) {
                    ThemeSwatchDot(
                        color = Color(0xFF000000),
                        isSelected = currentThemeMode == KeyboardThemeMode.AMOLED_BLACK,
                        onClick = { onAction(KeyAction.SetTheme(KeyboardThemeMode.AMOLED_BLACK)) }
                    )
                    ThemeSwatchDot(
                        color = Color(0xFF090A10),
                        isSelected = currentThemeMode == KeyboardThemeMode.CYBER_NEON || currentThemeMode == KeyboardThemeMode.CYBER_DARK,
                        onClick = { onAction(KeyAction.SetTheme(KeyboardThemeMode.CYBER_NEON)) }
                    )
                    ThemeSwatchDot(
                        color = Color(0xFF181B22),
                        isSelected = currentThemeMode == KeyboardThemeMode.SLATE_DARK || currentThemeMode == KeyboardThemeMode.SLATE,
                        onClick = { onAction(KeyAction.SetTheme(KeyboardThemeMode.SLATE_DARK)) }
                    )
                    ThemeSwatchDot(
                        color = Color(0xFFE2E8F0),
                        isSelected = currentThemeMode == KeyboardThemeMode.FROST_LIGHT || currentThemeMode == KeyboardThemeMode.LIGHT,
                        onClick = { onAction(KeyAction.SetTheme(KeyboardThemeMode.FROST_LIGHT)) }
                    )
                }
            }
        }

        // Fixed Right side: Undo, Redo, Cursor navigation
        Row(
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ToolbarIconButton(
                icon = {
                    Icon(
                        Icons.Filled.Undo,
                        contentDescription = "Undo",
                        tint = colors.textCenterNormal,
                        modifier = Modifier.size(16.dp)
                    )
                },
                onClick = { onAction(KeyAction.Undo) }
            )

            ToolbarIconButton(
                icon = {
                    Icon(
                        Icons.Filled.Redo,
                        contentDescription = "Redo",
                        tint = colors.textCenterNormal,
                        modifier = Modifier.size(16.dp)
                    )
                },
                onClick = { onAction(KeyAction.Redo) }
            )

            ToolbarIconButton(
                icon = {
                    Icon(
                        Icons.Default.ArrowBack,
                        contentDescription = "Cursor Left",
                        tint = colors.textCenterNormal,
                        modifier = Modifier.size(15.dp)
                    )
                },
                onClick = { onAction(KeyAction.MoveCursor(-1)) }
            )
            ToolbarIconButton(
                icon = {
                    Icon(
                        Icons.Default.ArrowForward,
                        contentDescription = "Cursor Right",
                        tint = colors.textCenterNormal,
                        modifier = Modifier.size(15.dp)
                    )
                },
                onClick = { onAction(KeyAction.MoveCursor(1)) }
            )
        }
    }
}

@Composable
private fun ThemeSwatchDot(
    color: Color,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(if (isSelected) 18.dp else 14.dp)
            .clip(CircleShape)
            .background(color)
            .border(
                width = if (isSelected) 2.dp else 1.dp,
                color = if (isSelected) Color(0xFF00E5FF) else Color.Gray.copy(alpha = 0.5f),
                shape = CircleShape
            )
            .clickable(onClick = onClick)
    )
}

@Composable
private fun ToolbarTextTab(
    text: String,
    isSelected: Boolean,
    colors: KeyboardColorScheme,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .height(28.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(if (isSelected) colors.keyBackgroundModifierActive else colors.keyBackgroundNormal)
            .border(1.dp, if (isSelected) colors.keyBorderActiveColor else colors.keyBorderColor, RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = if (isSelected) Color.White else colors.textCenterNormal
        )
    }
}

@Composable
private fun ToolbarIconButton(
    icon: @Composable () -> Unit,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(28.dp)
            .clip(RoundedCornerShape(4.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        icon()
    }
}

/**
 * Standard Unexpected Keyboard Layout:
 * - Row 1: QWERTYUIOP (Numbers 1-0 on top-left, Esc on Q)
 * - Row 2: ASDFGHJKL (centered with half-key spacer, NO backspace)
 * - Row 3: Shift, ZXCVBNM, Backspace on far right!
 * - Row 4: Ctrl (with corners), Fn (with corners), Spacebar (trackpad), Arrow Key, Enter
 */
@Composable
private fun QwertyKeyboardContent(
    modifierState: KeyboardModifierState,
    keyHeight: Dp,
    showNumberRow: Boolean,
    thresholdPx: Float,
    hapticEnabled: Boolean,
    onAction: (KeyAction) -> Unit,
    onSwitchMode: (KeyboardViewMode) -> Unit
) {
    val country = java.util.Locale.getDefault().country.uppercase()
    val localCurrency = when (country) {
        "IN" -> "₹"
        "GB" -> "£"
        "DE", "FR", "ES", "IT", "NL", "IE", "PT", "GR", "AT", "BE", "FI" -> "€"
        "JP" -> "¥"
        "RU" -> "₽"
        else -> "$"
    }
    val secondaryCurrency = if (localCurrency == "$") "€" else "$"

    // --- ROW 0: Dedicated Numbers Row (Disabled by default, enabled via toggle) ---
    if (showNumberRow) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            CanvasKey(KeyItem(center = "1", topLeft = "`", topRight = "~", weight = 1f), modifierState, keyHeight, thresholdPx, hapticEnabled, onAction)
            CanvasKey(KeyItem(center = "2", topLeft = "@", weight = 1f), modifierState, keyHeight, thresholdPx, hapticEnabled, onAction)
            CanvasKey(KeyItem(center = "3", topLeft = "#", weight = 1f), modifierState, keyHeight, thresholdPx, hapticEnabled, onAction)
            CanvasKey(KeyItem(center = "4", topLeft = localCurrency, weight = 1f), modifierState, keyHeight, thresholdPx, hapticEnabled, onAction)
            CanvasKey(KeyItem(center = "5", topLeft = "%", weight = 1f), modifierState, keyHeight, thresholdPx, hapticEnabled, onAction)
            CanvasKey(KeyItem(center = "6", topLeft = "^", weight = 1f), modifierState, keyHeight, thresholdPx, hapticEnabled, onAction)
            CanvasKey(KeyItem(center = "7", topLeft = "&", weight = 1f), modifierState, keyHeight, thresholdPx, hapticEnabled, onAction)
            CanvasKey(KeyItem(center = "8", topLeft = "*", weight = 1f), modifierState, keyHeight, thresholdPx, hapticEnabled, onAction)
            CanvasKey(KeyItem(center = "9", topLeft = "(", topRight = ")", weight = 1f), modifierState, keyHeight, thresholdPx, hapticEnabled, onAction)
            CanvasKey(KeyItem(center = "0", topLeft = "-", topRight = "=", weight = 1f), modifierState, keyHeight, thresholdPx, hapticEnabled, onAction)
        }
    }

    // --- ROW 1: QWERTYUIOP (10 keys) ---
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        CanvasKey(KeyItem(center = "q", topLeft = "1", topRight = "~", bottomLeft = "Esc", weight = 1f, customAction = { dir, modState ->
            if (dir == SwipeDirection.BOTTOM_LEFT) KeyAction.SendHardwareKey(KeyEvent.KEYCODE_ESCAPE)
            else if (dir == SwipeDirection.TOP_LEFT) KeyAction.CommitText("1")
            else if (dir == SwipeDirection.TOP_RIGHT) KeyAction.CommitText("~")
            else KeyAction.CommitText(if (modState.isShifted || modState.isCapsLock) "Q" else "q")
        }), modifierState, keyHeight, thresholdPx, hapticEnabled, onAction)

        CanvasKey(KeyItem(center = "w", topLeft = "2", topRight = "!", bottomLeft = "@", weight = 1f), modifierState, keyHeight, thresholdPx, hapticEnabled, onAction)
        CanvasKey(KeyItem(center = "e", topLeft = "3", topRight = "#", bottomLeft = "€", weight = 1f), modifierState, keyHeight, thresholdPx, hapticEnabled, onAction)
        CanvasKey(KeyItem(center = "r", topLeft = "4", topRight = localCurrency, bottomLeft = secondaryCurrency, weight = 1f), modifierState, keyHeight, thresholdPx, hapticEnabled, onAction)
        CanvasKey(KeyItem(center = "t", topLeft = "5", topRight = "%", bottomLeft = "%", weight = 1f), modifierState, keyHeight, thresholdPx, hapticEnabled, onAction)
        CanvasKey(KeyItem(center = "y", topLeft = "6", topRight = "^", bottomLeft = "↩", weight = 1f), modifierState, keyHeight, thresholdPx, hapticEnabled, onAction)
        CanvasKey(KeyItem(center = "u", topLeft = "7", topRight = "&", weight = 1f), modifierState, keyHeight, thresholdPx, hapticEnabled, onAction)
        CanvasKey(KeyItem(center = "i", topLeft = "8", topRight = "*", weight = 1f), modifierState, keyHeight, thresholdPx, hapticEnabled, onAction)
        CanvasKey(KeyItem(center = "o", topLeft = "9", topRight = "(", bottomRight = ")", weight = 1f), modifierState, keyHeight, thresholdPx, hapticEnabled, onAction)
        CanvasKey(KeyItem(center = "p", topLeft = "0", weight = 1f), modifierState, keyHeight, thresholdPx, hapticEnabled, onAction)
    }

    // --- ROW 2: ASDFGHJKL (9 keys, centered with 0.4f spacers) ---
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Spacer(modifier = Modifier.weight(0.4f))
        CanvasKey(KeyItem(center = "a", topLeft = "⇥", topRight = "`", bottomLeft = "\\", bottomRight = "|", weight = 1f, customAction = { dir, modState ->
            if (dir == SwipeDirection.TOP_LEFT) KeyAction.SendHardwareKey(KeyEvent.KEYCODE_TAB)
            else if (dir == SwipeDirection.TOP_RIGHT) KeyAction.CommitText("`")
            else if (dir == SwipeDirection.BOTTOM_LEFT) KeyAction.CommitText("\\")
            else if (dir == SwipeDirection.BOTTOM_RIGHT) KeyAction.CommitText("|")
            else KeyAction.CommitText(if (modState.isShifted || modState.isCapsLock) "A" else "a")
        }), modifierState, keyHeight, thresholdPx, hapticEnabled, onAction)

        CanvasKey(KeyItem(center = "s", topLeft = "§", bottomLeft = "↪", bottomRight = "a", weight = 1f), modifierState, keyHeight, thresholdPx, hapticEnabled, onAction)
        CanvasKey(KeyItem(center = "d", topLeft = "{", topRight = "}", bottomRight = "°", weight = 1f), modifierState, keyHeight, thresholdPx, hapticEnabled, onAction)
        CanvasKey(KeyItem(center = "f", topLeft = "<", topRight = ">", bottomRight = "⇥", weight = 1f), modifierState, keyHeight, thresholdPx, hapticEnabled, onAction)
        CanvasKey(KeyItem(center = "g", topRight = "-", bottomLeft = "_", bottomRight = "=", weight = 1f), modifierState, keyHeight, thresholdPx, hapticEnabled, onAction)
        CanvasKey(KeyItem(center = "h", topRight = "=", bottomLeft = "+", bottomRight = "_", weight = 1f), modifierState, keyHeight, thresholdPx, hapticEnabled, onAction)
        CanvasKey(KeyItem(center = "j", bottomLeft = "{", bottomRight = "}", weight = 1f), modifierState, keyHeight, thresholdPx, hapticEnabled, onAction)
        CanvasKey(KeyItem(center = "k", bottomLeft = "[", bottomRight = "]", weight = 1f), modifierState, keyHeight, thresholdPx, hapticEnabled, onAction)
        CanvasKey(KeyItem(center = "l", topRight = "|", bottomLeft = "\\", bottomRight = "⎘", weight = 1f, customAction = { dir, modState ->
            if (dir == SwipeDirection.BOTTOM_RIGHT) KeyAction.SwitchMode(KeyboardViewMode.CLIPBOARD)
            else if (dir == SwipeDirection.TOP_RIGHT) KeyAction.CommitText("|")
            else if (dir == SwipeDirection.BOTTOM_LEFT) KeyAction.CommitText("\\")
            else KeyAction.CommitText(if (modState.isShifted || modState.isCapsLock) "L" else "l")
        }), modifierState, keyHeight, thresholdPx, hapticEnabled, onAction)
        Spacer(modifier = Modifier.weight(0.4f))
    }

    // --- ROW 3: Shift, ZXCVBNM, Backspace (Shift on far left, Backspace on far right!) ---
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        // Shift Key (1.4f weight)
        CanvasKey(
            KeyItem(
                center = if (modifierState.isCapsLock) "⇪" else "⇧",
                topRight = "⇪",
                specialLabel = "Shift",
                weight = 1.4f,
                isModifierKey = true,
                slotActions = mapOf(
                    0 to KeySlotBehavior.Modifier(EngineModifier.SHIFT),
                    2 to KeySlotBehavior.Modifier(EngineModifier.SHIFT, lockDirectly = true)
                ),
                customAction = { dir, _ ->
                    if (dir == SwipeDirection.TOP_RIGHT || dir == SwipeDirection.TOP_LEFT || dir == SwipeDirection.UP) {
                        KeyAction.ToggleCapsLock
                    } else {
                        KeyAction.ToggleShift
                    }
                }
            ),
            modifierState, keyHeight, thresholdPx, hapticEnabled, onAction
        )

        // z (with Undo ↶ on bottom right)
        CanvasKey(KeyItem(center = "z", bottomRight = "↶", weight = 1f, customAction = { dir, modState ->
            if (dir == SwipeDirection.BOTTOM_RIGHT || dir == SwipeDirection.BOTTOM_LEFT) KeyAction.Undo
            else KeyAction.CommitText(if (modState.isShifted || modState.isCapsLock) "Z" else "z")
        }), modifierState, keyHeight, thresholdPx, hapticEnabled, onAction)

        // x (with Cut ✂ on bottom right)
        CanvasKey(KeyItem(center = "x", topRight = "†", bottomRight = "✂", weight = 1f, customAction = { dir, modState ->
            if (dir == SwipeDirection.BOTTOM_RIGHT) KeyAction.EditingShortcut(ContextMenuShortcut.CUT)
            else if (dir == SwipeDirection.TOP_RIGHT) KeyAction.CommitText("†")
            else KeyAction.CommitText(if (modState.isShifted || modState.isCapsLock) "X" else "x")
        }), modifierState, keyHeight, thresholdPx, hapticEnabled, onAction)

        // c (with Copy ❐ on bottom right)
        CanvasKey(KeyItem(center = "c", topRight = "<", bottomLeft = ".", bottomRight = "❐", weight = 1f, customAction = { dir, modState ->
            if (dir == SwipeDirection.BOTTOM_RIGHT) KeyAction.EditingShortcut(ContextMenuShortcut.COPY)
            else if (dir == SwipeDirection.TOP_RIGHT) KeyAction.CommitText("<")
            else if (dir == SwipeDirection.BOTTOM_LEFT) KeyAction.CommitText(".")
            else KeyAction.CommitText(if (modState.isShifted || modState.isCapsLock) "C" else "c")
        }), modifierState, keyHeight, thresholdPx, hapticEnabled, onAction)

        // v (with Paste ⎘ on bottom right)
        CanvasKey(KeyItem(center = "v", topRight = ">", bottomLeft = ",", bottomRight = "⎘", weight = 1f, customAction = { dir, modState ->
            if (dir == SwipeDirection.BOTTOM_RIGHT) KeyAction.EditingShortcut(ContextMenuShortcut.PASTE)
            else if (dir == SwipeDirection.TOP_RIGHT) KeyAction.CommitText(">")
            else if (dir == SwipeDirection.BOTTOM_LEFT) KeyAction.CommitText(",")
            else KeyAction.CommitText(if (modState.isShifted || modState.isCapsLock) "V" else "v")
        }), modifierState, keyHeight, thresholdPx, hapticEnabled, onAction)

        CanvasKey(KeyItem(center = "b", topRight = "?", bottomLeft = "/", weight = 1f), modifierState, keyHeight, thresholdPx, hapticEnabled, onAction)
        CanvasKey(KeyItem(center = "n", topRight = ":", bottomLeft = ";", weight = 1f), modifierState, keyHeight, thresholdPx, hapticEnabled, onAction)
        CanvasKey(KeyItem(center = "m", topRight = "\"", bottomLeft = "'", weight = 1f), modifierState, keyHeight, thresholdPx, hapticEnabled, onAction)

        // Backspace Key (1.4f weight) - On Row 3 right side with Word-Delete Ⓦ corners!
        CanvasKey(
            KeyItem(
                center = "⌫",
                topRight = "⌦",
                bottomLeft = "Ⓦ",
                bottomRight = "Ⓦ",
                specialLabel = "⌫",
                weight = 1.4f,
                customAction = { direction, _ ->
                    if (direction == SwipeDirection.TOP_RIGHT) {
                        KeyAction.ForwardDelete
                    } else if (direction == SwipeDirection.TOP_LEFT || direction == SwipeDirection.BOTTOM_LEFT || direction == SwipeDirection.BOTTOM_RIGHT || direction == SwipeDirection.LEFT) {
                        KeyAction.Backspace(deleteWord = true)
                    } else {
                        KeyAction.Backspace(deleteWord = false)
                    }
                }
            ),
            modifierState, keyHeight, thresholdPx, hapticEnabled, onAction
        )
    }

    // --- ROW 4: Bottom Row (Ctrl, Fn, Spacebar Trackpad, Arrow Trackpad, Enter) ---
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        // Ctrl Key (1.45f weight) with corner swipes: π, Meta, ⎘ Clipboard, 123+ Numpad
        CanvasKey(
            KeyItem(
                center = "Ctrl",
                topLeft = "π",
                topRight = "Meta",
                bottomLeft = "⎘",
                bottomRight = "123+",
                specialLabel = "Ctrl",
                weight = 1.45f,
                isModifierKey = true,
                slotActions = mapOf(
                    0 to KeySlotBehavior.Modifier(EngineModifier.CTRL),
                    1 to KeySlotBehavior.Text("π"),
                    2 to KeySlotBehavior.Modifier(EngineModifier.META),
                    3 to KeySlotBehavior.Action(KeyAction.SwitchMode(KeyboardViewMode.CLIPBOARD), isSpecial = true),
                    4 to KeySlotBehavior.Action(KeyAction.SwitchMode(KeyboardViewMode.NUMERIC_SYMBOLS), isSpecial = true)
                ),
                customAction = { dir, _ ->
                    when (dir) {
                        SwipeDirection.BOTTOM_LEFT -> KeyAction.SwitchMode(KeyboardViewMode.CLIPBOARD)
                        SwipeDirection.BOTTOM_RIGHT -> {
                            onSwitchMode(KeyboardViewMode.NUMERIC_SYMBOLS)
                            KeyAction.SwitchMode(KeyboardViewMode.NUMERIC_SYMBOLS)
                        }
                        SwipeDirection.TOP_LEFT -> KeyAction.CommitText("π")
                        SwipeDirection.TOP_RIGHT -> KeyAction.ToggleMeta
                        else -> KeyAction.ToggleCtrl
                    }
                }
            ),
            modifierState, keyHeight, thresholdPx, hapticEnabled, onAction
        )

        // Fn Key (1.15f weight) with corner swipes: Alt, ⌨ IME Switcher, ☺ Emoji, ⚙ Settings
        CanvasKey(
            KeyItem(
                center = "Fn",
                topLeft = "Alt",
                topRight = "⌨",
                bottomLeft = "☺",
                bottomRight = "⚙",
                specialLabel = "Fn",
                weight = 1.15f,
                isModifierKey = true,
                slotActions = mapOf(
                    0 to KeySlotBehavior.Modifier(EngineModifier.FN),
                    1 to KeySlotBehavior.Modifier(EngineModifier.ALT),
                    2 to KeySlotBehavior.Action(KeyAction.OpenInputMethodPicker, isSpecial = true),
                    3 to KeySlotBehavior.Action(KeyAction.SwitchMode(KeyboardViewMode.EMOJI), isSpecial = true),
                    4 to KeySlotBehavior.Action(KeyAction.OpenSettings, isSpecial = true)
                ),
                customAction = { dir, _ ->
                    when (dir) {
                        SwipeDirection.TOP_LEFT -> KeyAction.ToggleAlt
                        SwipeDirection.TOP_RIGHT -> KeyAction.OpenInputMethodPicker
                        SwipeDirection.BOTTOM_LEFT -> KeyAction.SwitchMode(KeyboardViewMode.EMOJI)
                        SwipeDirection.BOTTOM_RIGHT -> KeyAction.OpenSettings
                        else -> KeyAction.ToggleFn
                    }
                }
            ),
            modifierState, keyHeight, thresholdPx, hapticEnabled, onAction
        )

        // Spacebar Trackpad (4.4f weight) - swipe left/right scrubs cursor smoothly
        SpacebarTrackpadKey(
            keyHeight = keyHeight,
            hapticFeedbackEnabled = hapticEnabled,
            onAction = onAction,
            weight = 4.4f
        )

        // Arrow Navigation Trackpad Key (1.15f weight)
        CanvasKey(
            KeyItem(
                center = "↕",
                topLeft = "▲",
                topRight = "►",
                bottomLeft = "◄",
                bottomRight = "▼",
                specialLabel = "↕",
                weight = 1.15f,
                slotActions = mapOf(
                    1 to KeySlotBehavior.Slider(SliderKind.CURSOR_UP),
                    2 to KeySlotBehavior.Slider(SliderKind.CURSOR_RIGHT),
                    3 to KeySlotBehavior.Slider(SliderKind.CURSOR_LEFT),
                    4 to KeySlotBehavior.Slider(SliderKind.CURSOR_DOWN),
                    5 to KeySlotBehavior.Slider(SliderKind.CURSOR_LEFT),
                    6 to KeySlotBehavior.Slider(SliderKind.CURSOR_RIGHT),
                    7 to KeySlotBehavior.Slider(SliderKind.CURSOR_UP),
                    8 to KeySlotBehavior.Slider(SliderKind.CURSOR_DOWN)
                ),
                customAction = { dir, _ ->
                    when (dir) {
                        SwipeDirection.TOP_LEFT, SwipeDirection.UP -> KeyAction.MoveCursor(-2)
                        SwipeDirection.BOTTOM_RIGHT, SwipeDirection.DOWN -> KeyAction.MoveCursor(2)
                        SwipeDirection.BOTTOM_LEFT, SwipeDirection.LEFT -> KeyAction.MoveCursor(-1)
                        SwipeDirection.TOP_RIGHT, SwipeDirection.RIGHT -> KeyAction.MoveCursor(1)
                        else -> KeyAction.MoveCursor(-1)
                    }
                }
            ),
            modifierState, keyHeight, thresholdPx, hapticEnabled, onAction
        )

        // Enter Key (1.6f weight)
        CanvasKey(
            KeyItem(
                center = "⏎",
                topLeft = "Tab",
                topRight = "Esc",
                specialLabel = "Enter",
                weight = 1.6f,
                customAction = { dir, _ ->
                    when (dir) {
                        SwipeDirection.TOP_LEFT -> KeyAction.SendHardwareKey(KeyEvent.KEYCODE_TAB)
                        SwipeDirection.TOP_RIGHT -> KeyAction.SendHardwareKey(KeyEvent.KEYCODE_ESCAPE)
                        else -> KeyAction.SendHardwareKey(KeyEvent.KEYCODE_ENTER)
                    }
                }
            ),
            modifierState, keyHeight, thresholdPx, hapticEnabled, onAction
        )
    }
}

/**
 * Dedicated Unexpected Keyboard Number Pad (1:1 with Screenshot 3):
 * - Row 1: Esc, (, 7, 8, 9, *, /
 * - Row 2: Tab, ), 4, 5, 6, +, -
 * - Row 3: π, Shift, 1, 2, 3, ⌫ (double width)
 * - Row 4: ABC, 0 (double width), ., ␣ Space, ⏎ Enter (double width)
 */
@Composable
private fun NumericSymbolsKeyboardContent(
    modifierState: KeyboardModifierState,
    keyHeight: Dp,
    thresholdPx: Float,
    hapticEnabled: Boolean,
    onAction: (KeyAction) -> Unit,
    onSwitchMode: (KeyboardViewMode) -> Unit
) {
    val numpadHeight = keyHeight * 1.05f
    val country = java.util.Locale.getDefault().country.uppercase()
    val localCurrency = when (country) {
        "IN" -> "₹"
        "GB" -> "£"
        "DE", "FR", "ES", "IT", "NL", "IE", "PT", "GR", "AT", "BE", "FI" -> "€"
        "JP" -> "¥"
        "RU" -> "₽"
        else -> "$"
    }

    // Row 1: Esc, (, 7, 8, 9, *, /
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        CanvasKey(KeyItem(center = "Esc", topRight = "~", bottomRight = "!", specialLabel = "Esc", weight = 1.15f, customAction = { dir, _ ->
            if (dir == SwipeDirection.TOP_RIGHT) KeyAction.CommitText("~")
            else if (dir == SwipeDirection.BOTTOM_RIGHT) KeyAction.CommitText("!")
            else KeyAction.SendHardwareKey(KeyEvent.KEYCODE_ESCAPE)
        }), modifierState, numpadHeight, thresholdPx, hapticEnabled, onAction)

        CanvasKey(KeyItem(center = "(", topRight = "[", bottomRight = "{", weight = 1.1f), modifierState, numpadHeight, thresholdPx, hapticEnabled, onAction)
        CanvasKey(KeyItem(center = "7", topLeft = "<", topRight = ">", weight = 1.75f), modifierState, numpadHeight, thresholdPx, hapticEnabled, onAction)
        CanvasKey(KeyItem(center = "8", topRight = "∞", weight = 1.75f), modifierState, numpadHeight, thresholdPx, hapticEnabled, onAction)
        CanvasKey(KeyItem(center = "9", topRight = "π", weight = 1.75f), modifierState, numpadHeight, thresholdPx, hapticEnabled, onAction)
        CanvasKey(KeyItem(center = "*", topLeft = "√", topRight = "×", bottomLeft = "#", weight = 1.2f), modifierState, numpadHeight, thresholdPx, hapticEnabled, onAction)
        CanvasKey(KeyItem(center = "/", topRight = "%", bottomRight = "÷", weight = 1.2f), modifierState, numpadHeight, thresholdPx, hapticEnabled, onAction)
    }

    // Row 2: Tab, ), 4, 5, 6, +, -
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        CanvasKey(KeyItem(center = "⇥", topRight = "/", bottomRight = "\\", specialLabel = "⇥", weight = 1.15f, customAction = { dir, _ ->
            if (dir == SwipeDirection.TOP_RIGHT) KeyAction.CommitText("/")
            else if (dir == SwipeDirection.BOTTOM_RIGHT) KeyAction.CommitText("\\")
            else KeyAction.SendHardwareKey(KeyEvent.KEYCODE_TAB)
        }), modifierState, numpadHeight, thresholdPx, hapticEnabled, onAction)

        CanvasKey(KeyItem(center = ")", topRight = "]", bottomRight = "}", weight = 1.1f), modifierState, numpadHeight, thresholdPx, hapticEnabled, onAction)
        CanvasKey(KeyItem(center = "4", topLeft = "Box", bottomLeft = "Arr", weight = 1.75f), modifierState, numpadHeight, thresholdPx, hapticEnabled, onAction)
        CanvasKey(KeyItem(center = "5", topLeft = "▲", topRight = "►", bottomLeft = "◄", bottomRight = "▼", weight = 1.75f,
            slotActions = mapOf(
                0 to KeySlotBehavior.Text("5"),
                1 to KeySlotBehavior.Slider(SliderKind.CURSOR_UP),
                2 to KeySlotBehavior.Slider(SliderKind.CURSOR_RIGHT),
                3 to KeySlotBehavior.Slider(SliderKind.CURSOR_LEFT),
                4 to KeySlotBehavior.Slider(SliderKind.CURSOR_DOWN),
                5 to KeySlotBehavior.Slider(SliderKind.CURSOR_LEFT),
                6 to KeySlotBehavior.Slider(SliderKind.CURSOR_RIGHT),
                7 to KeySlotBehavior.Slider(SliderKind.CURSOR_UP),
                8 to KeySlotBehavior.Slider(SliderKind.CURSOR_DOWN)
            ),
            customAction = { dir, _ ->
            when (dir) {
                SwipeDirection.TOP_LEFT, SwipeDirection.UP -> KeyAction.MoveCursor(-2)
                SwipeDirection.BOTTOM_RIGHT, SwipeDirection.DOWN -> KeyAction.MoveCursor(2)
                SwipeDirection.BOTTOM_LEFT, SwipeDirection.LEFT -> KeyAction.MoveCursor(-1)
                SwipeDirection.TOP_RIGHT, SwipeDirection.RIGHT -> KeyAction.MoveCursor(1)
                else -> KeyAction.CommitText("5")
            }
        }), modifierState, numpadHeight, thresholdPx, hapticEnabled, onAction)
        CanvasKey(KeyItem(center = "6", weight = 1.75f), modifierState, numpadHeight, thresholdPx, hapticEnabled, onAction)
        CanvasKey(KeyItem(center = "+", topLeft = "∑", topRight = localCurrency, weight = 1.2f), modifierState, numpadHeight, thresholdPx, hapticEnabled, onAction)
        CanvasKey(KeyItem(center = "-", topRight = "^", weight = 1.2f), modifierState, numpadHeight, thresholdPx, hapticEnabled, onAction)
    }

    // Row 3: π, Shift, 1, 2, 3, ⌫ (double width)
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        CanvasKey(KeyItem(center = "π", specialLabel = "π", weight = 1.15f, customAction = { _, _ -> KeyAction.CommitText("π") }), modifierState, numpadHeight, thresholdPx, hapticEnabled, onAction)
        CanvasKey(KeyItem(center = "⇧", topRight = "Fn", bottomRight = "Alt", specialLabel = "⇧", weight = 1.1f, isModifierKey = true,
            slotActions = mapOf(
                0 to KeySlotBehavior.Modifier(EngineModifier.SHIFT),
                2 to KeySlotBehavior.Modifier(EngineModifier.FN),
                4 to KeySlotBehavior.Modifier(EngineModifier.ALT)
            ),
            customAction = { dir, _ ->
            if (dir == SwipeDirection.TOP_RIGHT) KeyAction.ToggleFn
            else if (dir == SwipeDirection.BOTTOM_RIGHT) KeyAction.ToggleAlt
            else KeyAction.ToggleShift
        }), modifierState, numpadHeight, thresholdPx, hapticEnabled, onAction)

        CanvasKey(KeyItem(center = "1", topLeft = "Sup", topRight = "Ord", bottomLeft = "Sub", weight = 1.75f), modifierState, numpadHeight, thresholdPx, hapticEnabled, onAction)
        CanvasKey(KeyItem(center = "2", weight = 1.75f), modifierState, numpadHeight, thresholdPx, hapticEnabled, onAction)
        CanvasKey(KeyItem(center = "3", weight = 1.75f), modifierState, numpadHeight, thresholdPx, hapticEnabled, onAction)

        // Double-width Backspace key
        CanvasKey(
            KeyItem(
                center = "⌫",
                topRight = "⌦",
                specialLabel = "⌫",
                weight = 2.4f,
                customAction = { dir, _ ->
                    if (dir == SwipeDirection.TOP_RIGHT) KeyAction.ForwardDelete
                    else if (dir == SwipeDirection.LEFT || dir == SwipeDirection.BOTTOM_LEFT) KeyAction.Backspace(deleteWord = true)
                    else KeyAction.Backspace(deleteWord = false)
                }
            ),
            modifierState, numpadHeight, thresholdPx, hapticEnabled, onAction
        )
    }

    // Row 4: ABC, 0 (double width), ., ␣ Space, ⏎ Enter (double width)
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        // ABC Switch to QWERTY
        CanvasKey(
            KeyItem(
                center = "ABC",
                topRight = "Ctrl",
                specialLabel = "ABC",
                weight = 1.75f,
                slotActions = mapOf(
                    0 to KeySlotBehavior.Action(KeyAction.SwitchMode(KeyboardViewMode.QWERTY), isSpecial = true),
                    2 to KeySlotBehavior.Modifier(EngineModifier.CTRL)
                ),
                customAction = { dir, _ ->
                    if (dir == SwipeDirection.TOP_RIGHT) {
                        KeyAction.ToggleCtrl
                    } else {
                        onSwitchMode(KeyboardViewMode.QWERTY)
                        KeyAction.SwitchMode(KeyboardViewMode.QWERTY)
                    }
                }
            ),
            modifierState, numpadHeight, thresholdPx, hapticEnabled, onAction
        )

        // Double-width 0
        CanvasKey(KeyItem(center = "0", weight = 3.5f), modifierState, numpadHeight, thresholdPx, hapticEnabled, onAction)

        // Decimal point
        CanvasKey(KeyItem(center = ".", topLeft = ":", topRight = ",", bottomLeft = ";", weight = 1.75f), modifierState, numpadHeight, thresholdPx, hapticEnabled, onAction)

        // Space
        CanvasKey(KeyItem(center = "␣", topLeft = "\"", topRight = "'", bottomRight = "=", specialLabel = "␣", weight = 1.75f, customAction = { _, _ ->
            KeyAction.CommitText(" ")
        }), modifierState, numpadHeight, thresholdPx, hapticEnabled, onAction)

        // Double-width Enter
        CanvasKey(
            KeyItem(
                center = "⏎",
                topLeft = "±",
                bottomLeft = "=",
                specialLabel = "⏎",
                weight = 2.4f,
                customAction = { dir, _ ->
                    if (dir == SwipeDirection.TOP_LEFT) KeyAction.CommitText("±")
                    else if (dir == SwipeDirection.BOTTOM_LEFT) KeyAction.CommitText("=")
                    else KeyAction.SendHardwareKey(KeyEvent.KEYCODE_ENTER)
                }
            ),
            modifierState, numpadHeight, thresholdPx, hapticEnabled, onAction
        )
    }
}

/**
 * Dedicated Clipboard History Viewer layout powered by SQLite Room-pattern DB.
 */
@Composable
private fun ClipboardHistoryContent(
    colors: KeyboardColorScheme,
    panelHeight: Dp,
    onAction: (KeyAction) -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    var entities by remember { mutableStateOf(ClipboardHistoryHelper.getRecentEntities(context)) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(panelHeight)
            .padding(horizontal = 4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.ClipboardDoc,
                    contentDescription = null,
                    tint = colors.textCornerHighlight,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "Clipboard History (${entities.size}/${ClipboardHistoryHelper.MAX_HISTORY_ITEMS})",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.textCenterNormal
                )
            }

            if (entities.isNotEmpty()) {
                Button(
                    onClick = {
                        ClipboardHistoryHelper.clearHistory(context)
                        entities = emptyList()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD32F2F)),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("clear_all_clipboard_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = "Clear All",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Clear All",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            }
        }

        if (entities.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(colors.keyBackgroundNormal.copy(alpha = 0.3f))
                    .padding(16.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.ClipboardDoc,
                        contentDescription = null,
                        tint = colors.textCornerNormal.copy(alpha = 0.5f),
                        modifier = Modifier.size(32.dp)
                    )
                    Text(
                        text = "No clips in history yet",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.textCenterNormal
                    )
                    Text(
                        text = "Copy text anywhere on your device to see and paste it here",
                        fontSize = 11.sp,
                        color = colors.textCornerNormal.copy(alpha = 0.8f),
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 150.dp),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(colors.keyBackgroundNormal.copy(alpha = 0.3f))
                    .padding(4.dp),
                contentPadding = PaddingValues(2.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                items(entities) { entity ->
                    val isPinned = entity.isPinned
                    val isOtp = entity.isOtp
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (isPinned) colors.keyBackgroundModifierActive.copy(alpha = 0.15f) else colors.keyBackgroundNormal)
                            .border(
                                width = if (isPinned) 1.5.dp else 1.dp,
                                color = if (isPinned) colors.keyBorderActiveColor else colors.keyBorderColor,
                                shape = RoundedCornerShape(8.dp)
                            )
                            .clickable { onAction(KeyAction.PasteClip(entity.text)) }
                            .padding(8.dp)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (isPinned) {
                                        Text("📌", fontSize = 11.sp)
                                    }
                                    if (isOtp) {
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(Color(0xFFF59E0B))
                                                .padding(horizontal = 4.dp, vertical = 1.dp)
                                        ) {
                                            Text("OTP 60s", fontSize = 9.sp, fontWeight = FontWeight.Bold, color = Color.Black)
                                        }
                                    }
                                }
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    // Pin button
                                    Text(
                                        text = if (isPinned) "📍" else "📌",
                                        fontSize = 12.sp,
                                        modifier = Modifier.clickable {
                                            ClipboardHistoryHelper.togglePin(context, entity.id, !isPinned)
                                            entities = ClipboardHistoryHelper.getRecentEntities(context)
                                        }
                                    )
                                    // Delete button
                                    Icon(
                                        imageVector = Icons.Default.Clear,
                                        contentDescription = "Remove",
                                        tint = colors.textCornerNormal.copy(alpha = 0.6f),
                                        modifier = Modifier
                                            .size(14.dp)
                                            .clickable {
                                                ClipboardHistoryHelper.removeItem(context, entity.id, entity.text)
                                                entities = ClipboardHistoryHelper.getRecentEntities(context)
                                            }
                                    )
                                }
                            }

                            Text(
                                text = entity.text,
                                fontSize = 12.sp,
                                fontFamily = FontFamily.Monospace,
                                color = colors.textCenterNormal,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

