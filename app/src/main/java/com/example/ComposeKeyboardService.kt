package com.example

import android.inputmethodservice.InputMethodService
import android.os.Handler
import android.os.Looper
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.View
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ComposeView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner

/**
 * ComposeKeyboardService: Ultra-fast, lightweight Android Keyboard App (IME)
 * powered exclusively by Jetpack Compose and Compose Canvas.
 *
 * Implements:
 * - 4-corner swipe gesture keys with zero UI lag
 * - Sticky modifier keys (Shift, Ctrl, Alt, Fn) sending hardware key events (Ctrl+A/C/V/Z, Esc, Tab, Arrows)
 * - Spacebar trackpad for smooth cursor scrubbing
 * - Smart Backspace with fast word delete
 * - Top utility bar: Quick switch for Clipboard history (SQLite Room DB), Emoji picker, Number pad, Undo & Redo
 */
class ComposeKeyboardService : InputMethodService(),
    LifecycleOwner,
    ViewModelStoreOwner,
    SavedStateRegistryOwner {

    // --- Lifecycle Bridge Implementations ---
    private val lifecycleRegistry = LifecycleRegistry(this)
    override val lifecycle: Lifecycle
        get() = lifecycleRegistry

    private val localViewModelStore = ViewModelStore()
    override val viewModelStore: ViewModelStore
        get() = localViewModelStore

    private val savedStateRegistryController = SavedStateRegistryController.create(this)
    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateRegistryController.savedStateRegistry

    // Keyboard modifier state (Shift, Caps, Ctrl, Alt, Fn)
    private var modifierState by mutableStateOf(KeyboardModifierState())

    // Double-tap tracker for Shift -> Caps Lock
    private var lastShiftPressTime = 0L

    // Dynamic keyboard theme mode (AMOLED Black, Cyber Dark, Slate)
    private var currentThemeMode by mutableStateOf(KeyboardThemeMode.AMOLED_BLACK)

    // Dynamic keyboard view mode (QWERTY, 123 Numeric/Symbols, Clipboard, Emoji)
    private var currentViewMode by mutableStateOf(KeyboardViewMode.QWERTY)

    // Number Row toggle (Unexpected Keyboard design: disabled by default)
    private var showNumberRow by mutableStateOf(false)

    // Key height in dp (slider customizable, default 70dp)
    private var currentKeyHeight by mutableStateOf(70)

    // Swipe sensitivity threshold in px (slider customizable, default 34px)
    private var currentSensitivity by mutableStateOf(34f)

    // Haptic vibration feedback toggle
    private var isHapticEnabled by mutableStateOf(true)

    // Active Unicode Font Mode (Normal, Monospace, Bold, Italic, Small Caps)
    private var currentFontMode by mutableStateOf(UnicodeFontConverter.UnicodeFontMode.NORMAL)

    // One-handed mode (Full Width, Left Handed, Right Handed)
    private var currentOneHandedMode by mutableStateOf(OneHandedMode.FULL_WIDTH)

    // Built-in Voice-to-Text state
    private var isVoiceListening by mutableStateOf(false)
    private var voiceTranscription by mutableStateOf("")
    private var voiceInputHelper: VoiceInputHelper? = null

    // Live In-Keyboard Translator state
    private var isTranslatorOpen by mutableStateOf(false)
    private var translatorInputText by mutableStateOf("")
    private var translatorTargetLang by mutableStateOf("en")

    // Floating Keyboard Mode state
    private var isFloatingMode by mutableStateOf(false)

    // Service-level coroutine scope for translation and async operations
    private val serviceScope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    // Active EditorInfo for auto-capitalization and field type detection
    private var currentEditorInfo: android.view.inputmethod.EditorInfo? = null

    // In-Bar Live Math Calculation detection
    private var activeMathResult by mutableStateOf<MathCalculatorEngine.MathDetectionResult?>(null)

    // Local mirror of last ~60 chars + selection to avoid per-key InputConnection IPC
    private val typedWordMirror = TypedWordMirror()
    private val mainHandler = Handler(Looper.getMainLooper())
    private var autoCapRunnable: Runnable? = null

    // Unified gesture, modifier, cursor slider, and hardware key editing subsystems
    private val editingActions = EditingActionHandler()
    private val engineVisualState = EngineVisualState()
    private var composeViewRef: View? = null

    private val pointerEngine: PointerEngine by lazy {
        PointerEngine(
            scheduler = AndroidPointerScheduler(mainHandler),
            listener = object : PointerEngineListener {
                override fun onModifiersChanged(modifiers: ActiveModifierFlags, shiftLocked: Boolean) {
                    if (modifiers.ctrl || modifiers.alt || modifiers.meta) {
                        autoCapRunnable?.let { mainHandler.removeCallbacks(it) }
                    }
                    modifierState = modifierState.copy(
                        isShifted = modifiers.shift,
                        isCapsLock = shiftLocked,
                        isCtrlActive = modifiers.ctrl,
                        isAltActive = modifiers.alt,
                        isMetaActive = modifiers.meta,
                        isFnActive = modifiers.fn
                    )
                    editingActions.updateMetaState(currentInputConnection, modifiers)
                }

                override fun onKeyVisualChanged(
                    highlightedKeyId: String?,
                    activeSlot: Int?,
                    pressedKeyIds: Set<String>
                ) {
                    engineVisualState.highlightedKeyId = highlightedKeyId
                    engineVisualState.activeSlot = activeSlot
                    engineVisualState.pressedKeyIds = pressedKeyIds
                }

                override fun onHapticFeedback() {
                    if (isHapticEnabled) {
                        composeViewRef?.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                    }
                }

                override fun onCommitAction(
                    action: KeyAction,
                    modifiers: ActiveModifierFlags,
                    isLongPressRepeat: Boolean
                ) {
                    handleKeyAction(action, modifiers)
                }

                override fun onSliderStart(kind: SliderKind) {
                    if (kind == SliderKind.SELECTION_CURSOR_LEFT || kind == SliderKind.SELECTION_CURSOR_RIGHT) {
                        CursorNavigator.onSelectionSliderStart(currentInputConnection, kind)
                    }
                }

                override fun onSliderStep(kind: SliderKind, steps: Int, modifiers: ActiveModifierFlags) {
                    CursorNavigator.moveCursor(
                        ic = currentInputConnection,
                        kind = kind,
                        steps = steps,
                        isShiftActive = modifiers.shift,
                        isCtrlActive = modifiers.ctrl,
                        isAltActive = modifiers.alt,
                        isMetaActive = modifiers.meta,
                        packageName = currentEditorInfo?.packageName,
                        mirror = typedWordMirror
                    ) { code, count ->
                        repeat(count) {
                            editingActions.sendDownUpKeyEvent(currentInputConnection, code, editingActions.metaState)
                        }
                    }
                }

                override fun onSliderEnd(kind: SliderKind) = Unit
            }
        )
    }

    private fun syncPointerEnginePrefs() {
        pointerEngine.swipeDistRatio =
            (currentSensitivity / KeyboardPreferences.DEFAULT_SWIPE_SENSITIVITY) * PointerEngine.DEFAULT_SWIPE_DIST_RATIO
        pointerEngine.sliderSensitivity = KeyboardPreferences.getSliderSensitivity(this)
        pointerEngine.keyRepeatEnabled = KeyboardPreferences.isKeyRepeatEnabled(this)
        pointerEngine.circleGesturesEnabled = KeyboardPreferences.isCircleGesturesEnabled(this)
    }

    private val prefsListener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        when (key) {
            "keyboard_theme_mode" -> currentThemeMode = KeyboardPreferences.getThemeMode(this)
            "keyboard_show_number_row" -> showNumberRow = KeyboardPreferences.isNumberRowEnabled(this)
            "keyboard_key_height" -> currentKeyHeight = KeyboardPreferences.getKeyHeight(this)
            "keyboard_swipe_sensitivity" -> {
                currentSensitivity = KeyboardPreferences.getSwipeSensitivity(this)
                syncPointerEnginePrefs()
            }
            "keyboard_haptic_enabled" -> isHapticEnabled = KeyboardPreferences.isHapticEnabled(this)
            "keyboard_one_handed_mode" -> currentOneHandedMode = KeyboardPreferences.getOneHandedMode(this)
            "keyboard_unicode_font_mode" -> currentFontMode = KeyboardPreferences.getUnicodeFontMode(this)
            "keyboard_key_repeat_enabled",
            "keyboard_circle_gestures_enabled",
            "keyboard_slider_sensitivity" -> syncPointerEnginePrefs()
        }
    }

    override fun onCreate() {
        super.onCreate()
        savedStateRegistryController.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)

        // Initialize user-configured settings
        currentThemeMode = KeyboardPreferences.getThemeMode(this)
        showNumberRow = KeyboardPreferences.isNumberRowEnabled(this)
        currentKeyHeight = KeyboardPreferences.getKeyHeight(this)
        currentSensitivity = KeyboardPreferences.getSwipeSensitivity(this)
        isHapticEnabled = KeyboardPreferences.isHapticEnabled(this)
        currentFontMode = KeyboardPreferences.getUnicodeFontMode(this)
        currentOneHandedMode = KeyboardPreferences.getOneHandedMode(this)
        syncPointerEnginePrefs()

        KeyboardPreferences.registerListener(this, prefsListener)
    }

    /**
     * Factory for creating the input view.
     * Attaches the ViewTree owners to the ComposeView and initializes Compose hierarchy.
     */
    override fun onCreateInputView(): View {
        val composeView = ComposeView(this).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnLifecycleDestroyed(this@ComposeKeyboardService))
        }
        composeViewRef = composeView

        ensureDecorViewOwners()

        composeView.setViewTreeLifecycleOwner(this)
        composeView.setViewTreeViewModelStoreOwner(this)
        composeView.setViewTreeSavedStateRegistryOwner(this)

        composeView.setContent {
            androidx.compose.material3.MaterialTheme {
                KeyboardLayout(
                    modifierState = modifierState,
                    themeMode = currentThemeMode,
                    viewMode = currentViewMode,
                    showNumberRow = showNumberRow,
                    keyHeightDp = currentKeyHeight,
                    swipeSensitivityPx = currentSensitivity,
                    hapticEnabled = isHapticEnabled,
                    activeMathResult = activeMathResult,
                    fontMode = currentFontMode,
                    oneHandedMode = currentOneHandedMode,
                    isVoiceListening = isVoiceListening,
                    voiceTranscription = voiceTranscription,
                    isTranslatorOpen = isTranslatorOpen,
                    translatorText = translatorInputText,
                    translatorTargetLang = translatorTargetLang,
                    isFloatingMode = isFloatingMode,
                    onAction = { action -> handleKeyAction(action) },
                    pointerEngine = pointerEngine,
                    engineVisualState = engineVisualState
                )
            }
        }

        return composeView
    }

    private fun ensureDecorViewOwners() {
        window?.window?.decorView?.let { decor ->
            decor.setViewTreeLifecycleOwner(this)
            decor.setViewTreeViewModelStoreOwner(this)
            decor.setViewTreeSavedStateRegistryOwner(this)
        }
    }

    override fun onEvaluateInputViewShown(): Boolean {
        super.onEvaluateInputViewShown()
        return true
    }

    override fun onEvaluateFullscreenMode(): Boolean {
        return false
    }

    override fun onStartInputView(info: android.view.inputmethod.EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        currentEditorInfo = info
        ensureDecorViewOwners()
        if (lifecycleRegistry.currentState < Lifecycle.State.RESUMED) {
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
        }

        // Reset to default QWERTY keyboard view mode on reopen (unless field is explicitly numeric/phone)
        val inputType = info?.inputType ?: 0
        val isNumberClass = (inputType and android.text.InputType.TYPE_MASK_CLASS) == android.text.InputType.TYPE_CLASS_NUMBER ||
                            (inputType and android.text.InputType.TYPE_MASK_CLASS) == android.text.InputType.TYPE_CLASS_PHONE
        currentViewMode = if (isNumberClass) KeyboardViewMode.NUMERIC_SYMBOLS else KeyboardViewMode.QWERTY
        pointerEngine.cancelAll()
        pointerEngine.clearAllModifiers()
        editingActions.resetMetaState(currentInputConnection)
        modifierState = KeyboardModifierState()
        isTranslatorOpen = false
        translatorInputText = ""

        // Privacy Guard: Automatically pause clipboard logging and text mirroring in password fields
        val variation = inputType and android.text.InputType.TYPE_MASK_VARIATION
        val isPassword = (inputType and android.text.InputType.TYPE_MASK_CLASS) == android.text.InputType.TYPE_CLASS_TEXT &&
                (variation == android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                 variation == android.text.InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD ||
                 variation == android.text.InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD) ||
                (inputType and android.text.InputType.TYPE_MASK_CLASS) == android.text.InputType.TYPE_CLASS_NUMBER &&
                (variation == android.text.InputType.TYPE_NUMBER_VARIATION_PASSWORD)
        ClipboardHistoryHelper.isPasswordGuardActive = isPassword

        val initialText = if (!isPassword && !restarting) {
            currentInputConnection?.getTextBeforeCursor(60, 0)?.toString() ?: ""
        } else {
            ""
        }
        typedWordMirror.reset(
            isPassword = isPassword,
            initialTextBeforeCursor = initialText,
            selStart = info?.initialSelStart ?: -1,
            selEnd = info?.initialSelEnd ?: -1
        )

        scheduleAutoCapitalization(immediate = true)
        updateMathDetectionFromMirror()
    }

    override fun onUpdateSelection(
        oldSelStart: Int, oldSelEnd: Int,
        newSelStart: Int, newSelEnd: Int,
        candidatesStart: Int, candidatesEnd: Int
    ) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        val isExternal = typedWordMirror.onSelectionUpdated(newSelStart, newSelEnd) {
            currentInputConnection?.getTextBeforeCursor(60, 0)?.toString() ?: ""
        }
        if (isExternal) {
            scheduleAutoCapitalization(immediate = false)
            updateMathDetectionFromMirror()
        }
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        super.onFinishInputView(finishingInput)
        autoCapRunnable?.let { mainHandler.removeCallbacks(it) }
        pointerEngine.cancelAll()
        pointerEngine.clearAllModifiers()
        editingActions.resetMetaState(currentInputConnection)
        // Reset transient state, sticky modifiers, view mode, and voice input
        modifierState = KeyboardModifierState()
        currentViewMode = KeyboardViewMode.QWERTY
        isTranslatorOpen = false
        translatorInputText = ""
        activeMathResult = null
        typedWordMirror.reset(isPassword = true)
        if (isVoiceListening) {
            voiceInputHelper?.stopListening()
            isVoiceListening = false
            voiceTranscription = ""
        }
    }

    override fun onWindowShown() {
        super.onWindowShown()
        ensureDecorViewOwners()
        if (lifecycleRegistry.currentState < Lifecycle.State.RESUMED) {
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
        }
        scheduleAutoCapitalization(immediate = true)
        updateMathDetectionFromMirror()
    }

    override fun onWindowHidden() {
        super.onWindowHidden()
        autoCapRunnable?.let { mainHandler.removeCallbacks(it) }
        pointerEngine.cancelAll()
        pointerEngine.clearAllModifiers()
        editingActions.resetMetaState(currentInputConnection)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        modifierState = KeyboardModifierState()
        currentViewMode = KeyboardViewMode.QWERTY
        isTranslatorOpen = false
        translatorInputText = ""
        if (isVoiceListening) {
            voiceInputHelper?.stopListening()
            isVoiceListening = false
            voiceTranscription = ""
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= TRIM_MEMORY_RUNNING_LOW) {
            typedWordMirror.reset(isPassword = typedWordMirror.isPasswordField)
            translatorInputText = ""
        }
        if (level >= TRIM_MEMORY_COMPLETE) {
            System.gc()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        autoCapRunnable?.let { mainHandler.removeCallbacks(it) }
        pointerEngine.cancelAll()
        composeViewRef = null
        voiceInputHelper?.destroy()
        voiceInputHelper = null
        serviceScope.cancel()
        KeyboardPreferences.unregisterListener(this, prefsListener)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        localViewModelStore.clear()
    }

    /**
     * Debounces auto-capitalization checks via main Handler (30 ms) so hot-path typing stays IPC-light.
     */
    private fun scheduleAutoCapitalization(immediate: Boolean = false) {
        autoCapRunnable?.let { mainHandler.removeCallbacks(it) }
        val runnable = Runnable { updateAutoCapitalization() }
        autoCapRunnable = runnable
        if (immediate) {
            mainHandler.post(runnable)
        } else {
            mainHandler.postDelayed(runnable, 30L)
        }
    }

    /**
     * Determines whether Shift should be activated based on cursor position in sentence/word.
     * Stops automatically when Ctrl, Alt, or Meta modifiers are active.
     */
    private fun updateAutoCapitalization() {
        val mods = pointerEngine.getModifiers(false)
        if (mods.ctrl || mods.alt || mods.meta) {
            pointerEngine.setFakePointerState(EngineModifier.SHIFT, latched = false, locked = false)
            return
        }
        if (pointerEngine.isShiftLocked() || modifierState.isCapsLock) return
        val ic = currentInputConnection ?: return
        val info = currentEditorInfo ?: currentInputEditorInfo ?: return
        val inputType = info.inputType
        if ((inputType and android.text.InputType.TYPE_MASK_CLASS) != android.text.InputType.TYPE_CLASS_TEXT) {
            return
        }
        val capsMode = ic.getCursorCapsMode(inputType)
        val shouldShift = capsMode != 0
        pointerEngine.setFakePointerState(EngineModifier.SHIFT, latched = shouldShift, locked = false)
    }

    private fun isTerminalApp(): Boolean =
        currentEditorInfo?.packageName?.contains("termux", ignoreCase = true) == true

    /**
     * Dispatches user key actions to the active input connection or hardware key subsystem.
     */
    private fun handleKeyAction(
        action: KeyAction,
        activeMods: ActiveModifierFlags = pointerEngine.getModifiers(false)
    ) {
        val ic = currentInputConnection

        // Intercept typing directly into translator if open
        if (isTranslatorOpen) {
            when (action) {
                is KeyAction.CommitText -> {
                    translatorInputText += action.text
                    return
                }
                is KeyAction.InsertText -> {
                    translatorInputText += action.text
                    return
                }
                is KeyAction.Backspace -> {
                    if (action.deleteWord) {
                        translatorInputText = translatorInputText.trimEnd().substringBeforeLast(" ", "")
                    } else if (translatorInputText.isNotEmpty()) {
                        translatorInputText = translatorInputText.dropLast(1)
                    }
                    return
                }
                is KeyAction.SendHardwareKey -> {
                    if (action.keyCode == KeyEvent.KEYCODE_ENTER) {
                        if (translatorInputText.isNotBlank()) {
                            executeTranslation(translatorInputText, translatorTargetLang)
                        }
                        return
                    }
                }
                else -> { /* fall through to toolbar buttons & other actions */ }
            }
        }

        when (action) {
            is KeyAction.InsertText -> {
                // Direct text insertion (Symbols / Emoji panels): bypasses Ctrl/Alt/Fn/Font/Bracket wrapping
                ic?.commitText(action.text, 1)
                typedWordMirror.onCommitText(action.text)
                if (activeMathResult != null) activeMathResult = null
            }

            is KeyAction.CommitText -> {
                if (activeMods.fn && action.text.length == 1) {
                    when (val fnMapped = EditingActionHandler.applyFnToChar(action.text[0])) {
                        is FnMappedAction.KeyCode -> {
                            editingActions.sendDownUpKeyEvent(ic, fnMapped.code, editingActions.metaState)
                            return
                        }
                        is FnMappedAction.LiteralText -> {
                            ic?.commitText(fnMapped.text, 1)
                            typedWordMirror.onCommitText(fnMapped.text)
                            if (fnMapped.text.contains('=')) {
                                updateMathDetectionFromMirror()
                            } else if (activeMathResult != null) {
                                activeMathResult = null
                            }
                            return
                        }
                        FnMappedAction.RedoAction -> {
                            performRedo()
                            return
                        }
                        FnMappedAction.PastePlainTextAction -> {
                            editingActions.performEditingShortcut(ic, ContextMenuShortcut.PASTE_AS_PLAIN_TEXT, typedWordMirror)
                            return
                        }
                        null -> Unit
                    }
                }

                if (activeMods.ctrl || activeMods.alt || activeMods.meta) {
                    val text = action.text
                    if (text.length == 1) {
                        val ch = text[0].lowercaseChar()
                        if (activeMods.ctrl && !activeMods.alt && !activeMods.meta) {
                            when (ch) {
                                'c' -> {
                                    editingActions.performEditingShortcut(ic, ContextMenuShortcut.COPY, typedWordMirror)
                                    return
                                }
                                'x' -> {
                                    editingActions.performEditingShortcut(ic, ContextMenuShortcut.CUT, typedWordMirror)
                                    return
                                }
                                'v' -> {
                                    val shortcut = if (activeMods.shift) {
                                        ContextMenuShortcut.PASTE_AS_PLAIN_TEXT
                                    } else {
                                        ContextMenuShortcut.PASTE
                                    }
                                    editingActions.performEditingShortcut(ic, shortcut, typedWordMirror)
                                    return
                                }
                                'a' -> {
                                    editingActions.performEditingShortcut(ic, ContextMenuShortcut.SELECT_ALL, typedWordMirror)
                                    return
                                }
                                'z' -> {
                                    val shortcut = if (activeMods.shift) {
                                        ContextMenuShortcut.REDO
                                    } else {
                                        ContextMenuShortcut.UNDO
                                    }
                                    editingActions.performEditingShortcut(ic, shortcut, typedWordMirror)
                                    return
                                }
                                'y' -> {
                                    editingActions.performEditingShortcut(ic, ContextMenuShortcut.REDO, typedWordMirror)
                                    return
                                }
                            }
                        }
                        val keyCode = EditingActionHandler.turnIntoKeyEvent(ch)
                        if (keyCode != KeyEvent.KEYCODE_UNKNOWN) {
                            editingActions.sendDownUpKeyEvent(ic, keyCode, editingActions.metaState)
                            return
                        }
                    }
                }

                // 1. Smart Bracket & Quote Auto-Wrapping (only query selection when bracket/quote is typed):
                if (isBracketOrQuote(action.text) && (typedWordMirror.hasSelection() || !typedWordMirror.isSelectionKnown())) {
                    val selectedText = ic?.getSelectedText(0)?.toString()
                    if (!selectedText.isNullOrEmpty()) {
                        val wrapped = wrapTextWithBracket(selectedText, action.text)
                        ic.commitText(wrapped, 1)
                        typedWordMirror.onCommitText(wrapped)
                        activeMathResult = null
                        return
                    }
                }

                // 2. Zero-Size Unicode Font Transformation
                val textToCommit = if (currentFontMode != UnicodeFontConverter.UnicodeFontMode.NORMAL) {
                    UnicodeFontConverter.transform(action.text, currentFontMode)
                } else {
                    action.text
                }

                // Hot path: at most 1 InputConnection call (commitText)
                ic?.commitText(textToCommit, 1)
                typedWordMirror.onCommitText(textToCommit)

                // 3. Macro Expansion: only run when a trigger char (space/enter/punctuation) is typed
                if (!typedWordMirror.isPasswordField && TypedWordMirror.isMacroTriggerChar(textToCommit)) {
                    checkAndExpandMacro()
                }

                // 4. Math Detection: only run when '=' is typed (from local mirror, zero IPC)
                if (!typedWordMirror.isPasswordField && textToCommit.contains('=')) {
                    updateMathDetectionFromMirror()
                } else if (activeMathResult != null) {
                    activeMathResult = null
                }

                // 5. Auto-Capitalization: only after '.', '!', '?', newline, or start-of-input, debounced 30 ms
                if (!typedWordMirror.isPasswordField &&
                    TypedWordMirror.isAutoCapTrigger(textToCommit, typedWordMirror.textBeforeCursor())
                ) {
                    scheduleAutoCapitalization(immediate = false)
                }
            }

            is KeyAction.EditingShortcut -> {
                editingActions.performEditingShortcut(ic, action.shortcut, typedWordMirror)
                activeMathResult = null
            }

            is KeyAction.ReplaceMathResult -> {
                ic?.deleteSurroundingText(action.charsToDelete, 0)
                ic?.commitText(action.result, 1)
                typedWordMirror.onDeleteBeforeCursor(action.charsToDelete)
                typedWordMirror.onCommitText(action.result)
                activeMathResult = null
                scheduleAutoCapitalization(immediate = false)
            }

            is KeyAction.CycleCase -> {
                val selectedText = ic?.getSelectedText(0)?.toString()
                if (!selectedText.isNullOrEmpty()) {
                    val converted = CaseConverter.cycleCase(selectedText)
                    ic?.commitText(converted, 1)
                    typedWordMirror.onCommitText(converted)
                } else {
                    val textBefore = typedWordMirror.textBeforeCursor().ifEmpty {
                        if (typedWordMirror.isPasswordField) "" else (ic?.getTextBeforeCursor(50, 0)?.toString() ?: "")
                    }
                    if (textBefore.isNotEmpty()) {
                        val lastWord = textBefore.takeLastWhile { it.isLetterOrDigit() || it == '_' }
                        if (lastWord.isNotEmpty()) {
                            val converted = CaseConverter.cycleCase(lastWord)
                            ic?.deleteSurroundingText(lastWord.length, 0)
                            ic?.commitText(converted, 1)
                            typedWordMirror.onDeleteBeforeCursor(lastWord.length)
                            typedWordMirror.onCommitText(converted)
                        }
                    }
                }
            }

            is KeyAction.CycleFontMode -> {
                val modes = UnicodeFontConverter.UnicodeFontMode.values()
                val nextIdx = (currentFontMode.ordinal + 1) % modes.size
                val nextMode = modes[nextIdx]
                currentFontMode = nextMode
                KeyboardPreferences.setUnicodeFontMode(this, nextMode)
            }

            is KeyAction.SetFontMode -> {
                currentFontMode = action.mode
                KeyboardPreferences.setUnicodeFontMode(this, action.mode)
            }

            is KeyAction.ToggleOneHanded -> {
                val nextMode = when (currentOneHandedMode) {
                    OneHandedMode.FULL_WIDTH -> OneHandedMode.LEFT_HANDED
                    OneHandedMode.LEFT_HANDED -> OneHandedMode.RIGHT_HANDED
                    OneHandedMode.RIGHT_HANDED -> OneHandedMode.FULL_WIDTH
                }
                currentOneHandedMode = nextMode
                KeyboardPreferences.setOneHandedMode(this, nextMode)
            }

            is KeyAction.SendHardwareKey -> {
                if (activeMods.fn) {
                    when (val mapped = EditingActionHandler.applyFnToKeyCode(action.keyCode)) {
                        is FnMappedAction.KeyCode -> {
                            editingActions.sendDownUpKeyEvent(ic, mapped.code, editingActions.metaState)
                            return
                        }
                        is FnMappedAction.LiteralText -> {
                            ic?.commitText(mapped.text, 1)
                            typedWordMirror.onCommitText(mapped.text)
                            return
                        }
                        FnMappedAction.RedoAction -> {
                            performRedo()
                            return
                        }
                        FnMappedAction.PastePlainTextAction -> {
                            editingActions.performEditingShortcut(ic, ContextMenuShortcut.PASTE_AS_PLAIN_TEXT, typedWordMirror)
                            return
                        }
                        null -> Unit
                    }
                }

                if (action.keyCode == KeyEvent.KEYCODE_ENTER && !typedWordMirror.isPasswordField) {
                    checkAndExpandMacro()
                }
                if (action.metaState != 0) {
                    editingActions.sendBracketedShortcut(
                        ic,
                        action.keyCode,
                        ctrl = (action.metaState and KeyEvent.META_CTRL_ON) != 0,
                        alt = (action.metaState and KeyEvent.META_ALT_ON) != 0,
                        shift = (action.metaState and KeyEvent.META_SHIFT_ON) != 0,
                        meta = (action.metaState and KeyEvent.META_META_ON) != 0
                    )
                } else {
                    editingActions.sendDownUpKeyEvent(ic, action.keyCode, editingActions.metaState)
                }
                if (action.keyCode == KeyEvent.KEYCODE_ENTER) {
                    typedWordMirror.onCommitText("\n")
                    if (!typedWordMirror.isPasswordField) {
                        scheduleAutoCapitalization(immediate = false)
                    }
                }
            }

            is KeyAction.Backspace -> {
                if (action.deleteWord) {
                    deleteWordBeforeCursor(activeMods.ctrl)
                } else {
                    editingActions.handleBackspace(
                        ic = ic,
                        mirror = typedWordMirror,
                        isTerminalApp = isTerminalApp(),
                        isCtrlActive = activeMods.ctrl
                    )
                }
                if (activeMathResult != null) {
                    activeMathResult = null
                }
                if (!typedWordMirror.isPasswordField && typedWordMirror.isAtStartOfInput()) {
                    scheduleAutoCapitalization(immediate = false)
                }
            }

            is KeyAction.ForwardDelete -> {
                if (activeMods.ctrl) {
                    editingActions.sendBracketedShortcut(ic, KeyEvent.KEYCODE_FORWARD_DEL, ctrl = true)
                } else {
                    editingActions.sendDownUpKeyEvent(ic, KeyEvent.KEYCODE_FORWARD_DEL, editingActions.metaState)
                }
                if (activeMathResult != null) {
                    activeMathResult = null
                }
            }

            is KeyAction.MoveCursor -> {
                val kind = when (action.direction) {
                    -1 -> SliderKind.CURSOR_LEFT
                    1 -> SliderKind.CURSOR_RIGHT
                    -2 -> SliderKind.CURSOR_UP
                    else -> SliderKind.CURSOR_DOWN
                }
                val steps = if (action.direction == -1 || action.direction == -2) -1 else 1
                CursorNavigator.moveCursor(
                    ic = ic,
                    kind = kind,
                    steps = steps,
                    isShiftActive = activeMods.shift,
                    isCtrlActive = activeMods.ctrl,
                    isAltActive = activeMods.alt,
                    isMetaActive = activeMods.meta,
                    packageName = currentEditorInfo?.packageName,
                    mirror = typedWordMirror
                ) { code, count ->
                    repeat(count) {
                        editingActions.sendDownUpKeyEvent(ic, code, editingActions.metaState)
                    }
                }
            }

            is KeyAction.ToggleShift -> {
                val now = System.currentTimeMillis()
                when {
                    modifierState.isCapsLock -> {
                        pointerEngine.setFakePointerState(EngineModifier.SHIFT, latched = false, locked = false)
                        lastShiftPressTime = 0L
                    }
                    modifierState.isShifted -> {
                        if (now - lastShiftPressTime < 500) {
                            pointerEngine.setFakePointerState(EngineModifier.SHIFT, latched = false, locked = true)
                            lastShiftPressTime = 0L
                        } else {
                            pointerEngine.setFakePointerState(EngineModifier.SHIFT, latched = false, locked = false)
                            lastShiftPressTime = 0L
                        }
                    }
                    else -> {
                        pointerEngine.setFakePointerState(EngineModifier.SHIFT, latched = true, locked = false)
                        lastShiftPressTime = now
                    }
                }
            }

            is KeyAction.ToggleCapsLock -> {
                val nextLocked = !modifierState.isCapsLock
                pointerEngine.setFakePointerState(EngineModifier.SHIFT, latched = false, locked = nextLocked)
                lastShiftPressTime = 0L
            }

            is KeyAction.ToggleCtrl -> {
                val next = !modifierState.isCtrlActive
                pointerEngine.setFakePointerState(EngineModifier.CTRL, latched = next, locked = false)
            }

            is KeyAction.ToggleAlt -> {
                val next = !modifierState.isAltActive
                pointerEngine.setFakePointerState(EngineModifier.ALT, latched = next, locked = false)
            }

            is KeyAction.ToggleMeta -> {
                val next = !modifierState.isMetaActive
                pointerEngine.setFakePointerState(EngineModifier.META, latched = next, locked = false)
            }

            is KeyAction.ToggleFn -> {
                val next = !modifierState.isFnActive
                pointerEngine.setFakePointerState(EngineModifier.FN, latched = next, locked = false)
            }

            is KeyAction.ToggleSym -> {
                modifierState = modifierState.copy(isSymLayer = !modifierState.isSymLayer)
            }

            is KeyAction.CycleTheme -> {
                val nextTheme = when (currentThemeMode) {
                    KeyboardThemeMode.AMOLED_BLACK -> KeyboardThemeMode.CYBER_NEON
                    KeyboardThemeMode.CYBER_NEON, KeyboardThemeMode.CYBER_DARK -> KeyboardThemeMode.SLATE_DARK
                    KeyboardThemeMode.SLATE_DARK, KeyboardThemeMode.SLATE -> KeyboardThemeMode.FROST_LIGHT
                    KeyboardThemeMode.FROST_LIGHT, KeyboardThemeMode.LIGHT -> KeyboardThemeMode.AMOLED_BLACK
                    else -> KeyboardThemeMode.AMOLED_BLACK
                }
                currentThemeMode = nextTheme
                KeyboardPreferences.setThemeMode(this, nextTheme)
            }

            is KeyAction.SetTheme -> {
                currentThemeMode = action.mode
                KeyboardPreferences.setThemeMode(this, action.mode)
            }

            is KeyAction.SwitchMode -> {
                currentViewMode = action.mode
            }

            is KeyAction.PasteClip -> {
                currentInputConnection?.commitText(action.text, 1)
                typedWordMirror.onCommitText(action.text)
                activeMathResult = null
                scheduleAutoCapitalization(immediate = false)
            }

            is KeyAction.ToggleNumberRow -> {
                val newValue = !showNumberRow
                showNumberRow = newValue
                KeyboardPreferences.setNumberRowEnabled(this, newValue)
            }

            is KeyAction.ToggleVoiceInput -> {
                toggleVoiceRecognition()
            }

            is KeyAction.ToggleTranslate -> {
                isTranslatorOpen = !isTranslatorOpen
                if (!isTranslatorOpen) {
                    translatorInputText = ""
                }
            }

            is KeyAction.ClearTranslatorText -> {
                translatorInputText = ""
            }

            is KeyAction.SetTranslatorTargetLang -> {
                translatorTargetLang = action.targetLang
            }

            is KeyAction.ToggleFloatingMode -> {
                isFloatingMode = !isFloatingMode
            }

            is KeyAction.PerformTranslation -> {
                executeTranslation(action.text, action.targetLang)
            }

            is KeyAction.Undo -> {
                if (activeMods.fn) {
                    performRedo()
                } else {
                    performUndo()
                }
            }

            is KeyAction.Redo -> {
                performRedo()
            }

            is KeyAction.OpenSettings -> {
                val intent = android.content.Intent(this, MainActivity::class.java).apply {
                    addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP)
                }
                startActivity(intent)
            }

            is KeyAction.OpenInputMethodPicker -> {
                val imm = getSystemService(INPUT_METHOD_SERVICE) as? android.view.inputmethod.InputMethodManager
                imm?.showInputMethodPicker()
            }
        }
    }

    /**
     * Toggles speech recognition using native SpeechRecognizer.
     */
    private fun toggleVoiceRecognition() {
        if (!PermissionActivity.hasRecordAudioPermission(this)) {
            PermissionActivity.requestRecordAudio(this) {
                toggleVoiceRecognition()
            }
            return
        }

        if (voiceInputHelper == null) {
            voiceInputHelper = VoiceInputHelper(
                context = this,
                onResult = { spokenText ->
                    val ic = currentInputConnection
                    if (ic != null && spokenText.isNotBlank()) {
                        ic.finishComposingText()
                        ic.commitText("$spokenText ", 1)
                        typedWordMirror.onCommitText("$spokenText ")
                        scheduleAutoCapitalization(immediate = false)
                        activeMathResult = null
                    }
                    isVoiceListening = false
                    voiceTranscription = ""
                },
                onPartial = { partialText ->
                    voiceTranscription = partialText
                    val ic = currentInputConnection
                    if (ic != null && partialText.isNotBlank()) {
                        // Real-time dictation: display words live in the active text field!
                        ic.setComposingText(partialText, 1)
                    }
                },
                onListeningState = { listening ->
                    isVoiceListening = listening
                    if (!listening) {
                        currentInputConnection?.finishComposingText()
                        voiceTranscription = ""
                    }
                },
                onError = { errorMsg ->
                    currentInputConnection?.finishComposingText()
                    isVoiceListening = false
                    voiceTranscription = ""
                    Toast.makeText(this, errorMsg, Toast.LENGTH_SHORT).show()
                }
            )
        }

        voiceInputHelper?.toggleListening()
    }

    /**
     * Translates text into target language and commits it directly to input.
     */
    private fun executeTranslation(text: String, targetLang: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        serviceScope.launch {
            val result = TranslatorHelper.translate(trimmed, sourceLang = "auto", targetLang = targetLang)
            result.onSuccess { translatedText ->
                val ic = currentInputConnection
                if (ic != null && translatedText.isNotEmpty()) {
                    ic.commitText(translatedText, 1)
                    typedWordMirror.onCommitText(translatedText)
                    scheduleAutoCapitalization(immediate = false)
                    activeMathResult = null
                }
                isTranslatorOpen = false
                translatorInputText = ""
            }.onFailure { err ->
                Toast.makeText(this@ComposeKeyboardService, "Translation error: ${err.localizedMessage}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    /**
     * Determines whether a character should trigger auto-wrapping around selected text.
     */
    private fun isBracketOrQuote(str: String): Boolean {
        return str in listOf("(", ")", "[", "]", "{", "}", "<", ">", "\"", "'", "`", "“", "”", "‘", "’", "«", "»")
    }

    /**
     * Wraps the selected text with matching open and close pairs.
     */
    private fun wrapTextWithBracket(content: String, trigger: String): String {
        val (open, close) = when (trigger) {
            "(", ")" -> "(" to ")"
            "[", "]" -> "[" to "]"
            "{", "}" -> "{" to "}"
            "<", ">" -> "<" to ">"
            "\"", "“", "”" -> "\"" to "\""
            "'", "‘", "’" -> "'" to "'"
            "`" -> "`" to "`"
            "«", "»" -> "«" to "»"
            else -> trigger to trigger
        }
        return "$open$content$close"
    }

    /**
     * Inspects local mirror buffer and expands triggered macros (e.g. ;date, ;time, ;sh, custom).
     * Uses async ordered loop with short delays when sending terminal backspaces so key order is preserved.
     */
    private fun checkAndExpandMacro() {
        val ic = currentInputConnection ?: return
        if (typedWordMirror.isPasswordField) return
        val textBefore = typedWordMirror.textBeforeCursor()
        if (textBefore.isEmpty()) return

        val match = MacroEngine.checkExpansion(this, textBefore)
        if (match != null) {
            typedWordMirror.onDeleteBeforeCursor(match.triggerLength)
            typedWordMirror.onCommitText(match.expansion)
            if (isTerminalApp()) {
                serviceScope.launch {
                    val liveIc = currentInputConnection ?: return@launch
                    repeat(match.triggerLength) {
                        editingActions.sendDownUpKeyEvent(liveIc, KeyEvent.KEYCODE_DEL, 0)
                        delay(4L)
                    }
                    liveIc.commitText(match.expansion, 1)
                }
            } else {
                ic.deleteSurroundingText(match.triggerLength, 0)
                ic.commitText(match.expansion, 1)
            }
        }
    }

    /**
     * Evaluates whether a math formula ending with "=" precedes the cursor using the local mirror.
     */
    private fun updateMathDetectionFromMirror() {
        if (typedWordMirror.isPasswordField) {
            activeMathResult = null
            return
        }
        val textBefore = typedWordMirror.textBeforeCursor()
        activeMathResult = MathCalculatorEngine.detectMathExpression(textBefore)
    }

    private fun performUndo() {
        editingActions.performEditingShortcut(currentInputConnection, ContextMenuShortcut.UNDO, typedWordMirror)
        activeMathResult = null
    }

    private fun performRedo() {
        editingActions.performEditingShortcut(currentInputConnection, ContextMenuShortcut.REDO, typedWordMirror)
        activeMathResult = null
    }

    /**
     * Deletes the word immediately preceding the cursor using the local mirror (zero extra IPC).
     */
    private fun deleteWordBeforeCursor(isCtrlActive: Boolean = false) {
        val ic = currentInputConnection ?: return
        if (isCtrlActive || isTerminalApp()) {
            editingActions.sendBracketedShortcut(ic, KeyEvent.KEYCODE_DEL, ctrl = true)
            return
        }
        val textBefore = typedWordMirror.textBeforeCursor()
        if (textBefore.isEmpty()) {
            editingActions.sendBracketedShortcut(ic, KeyEvent.KEYCODE_DEL, ctrl = true)
            return
        }

        var i = textBefore.length - 1
        while (i >= 0 && textBefore[i].isWhitespace()) {
            i--
        }
        while (i >= 0 && !textBefore[i].isWhitespace()) {
            i--
        }
        val charsToDelete = textBefore.length - 1 - i
        if (charsToDelete > 0) {
            ic.deleteSurroundingText(charsToDelete, 0)
            typedWordMirror.onDeleteBeforeCursor(charsToDelete)
        } else {
            editingActions.sendDownUpKeyEvent(ic, KeyEvent.KEYCODE_DEL, editingActions.metaState)
            typedWordMirror.onDeleteBeforeCursor(1)
        }
    }
}
