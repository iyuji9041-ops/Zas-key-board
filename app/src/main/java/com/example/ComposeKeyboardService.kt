package com.example

import android.inputmethodservice.InputMethodService
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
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

    private val prefsListener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        when (key) {
            "keyboard_theme_mode" -> currentThemeMode = KeyboardPreferences.getThemeMode(this)
            "keyboard_show_number_row" -> showNumberRow = KeyboardPreferences.isNumberRowEnabled(this)
            "keyboard_key_height" -> currentKeyHeight = KeyboardPreferences.getKeyHeight(this)
            "keyboard_swipe_sensitivity" -> currentSensitivity = KeyboardPreferences.getSwipeSensitivity(this)
            "keyboard_haptic_enabled" -> isHapticEnabled = KeyboardPreferences.isHapticEnabled(this)
            "keyboard_one_handed_mode" -> currentOneHandedMode = KeyboardPreferences.getOneHandedMode(this)
            "keyboard_unicode_font_mode" -> currentFontMode = KeyboardPreferences.getUnicodeFontMode(this)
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
                    onAction = ::handleKeyAction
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
     */
    private fun updateAutoCapitalization() {
        if (modifierState.isCapsLock) return
        val ic = currentInputConnection ?: return
        val info = currentEditorInfo ?: currentInputEditorInfo ?: return
        val inputType = info.inputType
        if ((inputType and android.text.InputType.TYPE_MASK_CLASS) != android.text.InputType.TYPE_CLASS_TEXT) {
            return
        }
        val capsMode = ic.getCursorCapsMode(inputType)
        val shouldShift = capsMode != 0
        if (modifierState.isShifted != shouldShift) {
            modifierState = modifierState.copy(isShifted = shouldShift)
        }
    }

    /**
     * Dispatches user key actions to the active input connection or hardware key subsystem.
     */
    private fun handleKeyAction(action: KeyAction) {
        val ic = currentInputConnection

        // Intercept typing directly into translator if open
        if (isTranslatorOpen) {
            when (action) {
                is KeyAction.CommitText -> {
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
            is KeyAction.CommitText -> {
                if (modifierState.isFnActive) {
                    val text = action.text
                    val lower = text.lowercase()
                    val fnMapped = FN_MAP[lower]
                    if (fnMapped != null) {
                        val fKeyCode = F_KEY_CODES[fnMapped]
                        if (fKeyCode != null) {
                            sendHardwareKeyEvent(fKeyCode)
                        } else {
                            ic?.commitText(fnMapped, 1)
                            typedWordMirror.onCommitText(fnMapped)
                        }
                        modifierState = modifierState.copy(isFnActive = false)
                        if (fnMapped.contains('=')) {
                            updateMathDetectionFromMirror()
                        } else if (activeMathResult != null) {
                            activeMathResult = null
                        }
                        return
                    }
                    modifierState = modifierState.copy(isFnActive = false)
                }

                if (modifierState.isCtrlActive || modifierState.isAltActive) {
                    // Terminal & Power-User Mode: Send hardware key with Meta mask (Ctrl+A/C/V/Z, etc.)
                    val text = action.text
                    if (text.length == 1) {
                        val ch = text[0].lowercaseChar()
                        val keyCode = charToKeyCode(ch)
                        if (keyCode != KeyEvent.KEYCODE_UNKNOWN) {
                            sendHardwareKeyEvent(keyCode)
                            // Single-shot reset for modifier
                            modifierState = modifierState.copy(isCtrlActive = false, isAltActive = false)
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

                // Auto-reset Shift after typing one character (if CapsLock is off)
                if (modifierState.isShifted && !modifierState.isCapsLock) {
                    modifierState = modifierState.copy(isShifted = false)
                }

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
                if (action.keyCode == KeyEvent.KEYCODE_ENTER && !typedWordMirror.isPasswordField) {
                    checkAndExpandMacro()
                }
                sendHardwareKeyEvent(action.keyCode, action.metaState)
                if (action.keyCode == KeyEvent.KEYCODE_ENTER) {
                    typedWordMirror.onCommitText("\n")
                    if (!typedWordMirror.isPasswordField) {
                        scheduleAutoCapitalization(immediate = false)
                    }
                }
                // Reset transient modifiers if not dpad navigation
                if (action.keyCode !in listOf(
                        KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT,
                        KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN
                    )
                ) {
                    modifierState = modifierState.copy(isCtrlActive = false, isAltActive = false)
                }
            }

            is KeyAction.Backspace -> {
                if (action.deleteWord) {
                    deleteWordBeforeCursor()
                } else {
                    sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
                    typedWordMirror.onDeleteBeforeCursor(1)
                }
                if (activeMathResult != null) {
                    activeMathResult = null
                }
                if (!typedWordMirror.isPasswordField && typedWordMirror.isAtStartOfInput()) {
                    scheduleAutoCapitalization(immediate = false)
                }
            }

            is KeyAction.ForwardDelete -> {
                sendDownUpKeyEvents(KeyEvent.KEYCODE_FORWARD_DEL)
                if (activeMathResult != null) {
                    activeMathResult = null
                }
            }

            is KeyAction.MoveCursor -> {
                when (action.direction) {
                    -1 -> sendDownUpKeyEvents(KeyEvent.KEYCODE_DPAD_LEFT)
                    1 -> sendDownUpKeyEvents(KeyEvent.KEYCODE_DPAD_RIGHT)
                    -2 -> sendDownUpKeyEvents(KeyEvent.KEYCODE_DPAD_UP)
                    2 -> sendDownUpKeyEvents(KeyEvent.KEYCODE_DPAD_DOWN)
                }
            }

            is KeyAction.ToggleShift -> {
                val now = System.currentTimeMillis()
                when {
                    modifierState.isCapsLock -> {
                        modifierState = modifierState.copy(isShifted = false, isCapsLock = false)
                        lastShiftPressTime = 0L
                    }
                    modifierState.isShifted -> {
                        if (now - lastShiftPressTime < 500) {
                            modifierState = modifierState.copy(isShifted = false, isCapsLock = true)
                            lastShiftPressTime = 0L
                        } else {
                            modifierState = modifierState.copy(isShifted = false, isCapsLock = false)
                            lastShiftPressTime = 0L
                        }
                    }
                    else -> {
                        modifierState = modifierState.copy(isShifted = true, isCapsLock = false)
                        lastShiftPressTime = now
                    }
                }
            }

            is KeyAction.ToggleCapsLock -> {
                modifierState = if (modifierState.isCapsLock) {
                    modifierState.copy(isCapsLock = false, isShifted = false)
                } else {
                    modifierState.copy(isCapsLock = true, isShifted = false)
                }
                lastShiftPressTime = 0L
            }

            is KeyAction.ToggleCtrl -> {
                modifierState = modifierState.copy(isCtrlActive = !modifierState.isCtrlActive)
            }

            is KeyAction.ToggleAlt -> {
                modifierState = modifierState.copy(isAltActive = !modifierState.isAltActive)
            }

            is KeyAction.ToggleFn -> {
                modifierState = modifierState.copy(isFnActive = !modifierState.isFnActive)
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
                performUndo()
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
     * Zero per-key getTextBeforeCursor IPC on the typing path.
     */
    private fun checkAndExpandMacro() {
        val ic = currentInputConnection ?: return
        if (typedWordMirror.isPasswordField) return
        val textBefore = typedWordMirror.textBeforeCursor()
        if (textBefore.isEmpty()) return

        val match = MacroEngine.checkExpansion(this, textBefore)
        if (match != null) {
            val isTermux = currentEditorInfo?.packageName?.contains("termux", ignoreCase = true) == true
            if (isTermux) {
                repeat(match.triggerLength) {
                    sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
                }
            } else {
                ic.deleteSurroundingText(match.triggerLength, 0)
            }
            ic.commitText(match.expansion, 1)
            typedWordMirror.onDeleteBeforeCursor(match.triggerLength)
            typedWordMirror.onCommitText(match.expansion)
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

    /**
     * Undo via editor context menu action with hardware Ctrl+Z fallback.
     * (Snapshot-based 2000-char rewriting removed; refined further in Phase 5.)
     */
    private fun performUndo() {
        val ic = currentInputConnection
        val handled = ic?.performContextMenuAction(android.R.id.undo) == true
        if (!handled) {
            sendHardwareShortcut(KeyEvent.KEYCODE_Z, ctrl = true)
        }
        activeMathResult = null
    }

    /**
     * Redo via editor context menu action with hardware Ctrl+Shift+Z / Ctrl+Y fallback.
     */
    private fun performRedo() {
        val ic = currentInputConnection
        val handled = ic?.performContextMenuAction(android.R.id.redo) == true
        if (!handled) {
            sendHardwareShortcut(KeyEvent.KEYCODE_Z, ctrl = true, shift = true)
            sendHardwareShortcut(KeyEvent.KEYCODE_Y, ctrl = true)
        }
        activeMathResult = null
    }

    /**
     * Sends hardware shortcut keystrokes with genuine modifier key-down/up sequences.
     */
    private fun sendHardwareShortcut(keyCode: Int, ctrl: Boolean = true, shift: Boolean = false) {
        val ic = currentInputConnection ?: return
        val now = SystemClock.uptimeMillis()
        var meta = 0
        if (ctrl) meta = meta or KeyEvent.META_CTRL_ON or KeyEvent.META_CTRL_LEFT_ON
        if (shift) meta = meta or KeyEvent.META_SHIFT_ON or KeyEvent.META_SHIFT_LEFT_ON

        if (ctrl) {
            ic.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_CTRL_LEFT, 0, meta))
        }
        if (shift) {
            ic.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_SHIFT_LEFT, 0, meta))
        }
        ic.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0, meta))
        ic.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0, meta))
        if (shift) {
            ic.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_SHIFT_LEFT, 0, 0))
        }
        if (ctrl) {
            ic.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_CTRL_LEFT, 0, 0))
        }
    }

    /**
     * Sends hardware key down & up events via InputConnection.sendKeyEvent
     * with active modifier masks (Ctrl / Alt / Shift) for Termux and app shortcuts.
     */
    private fun sendHardwareKeyEvent(keyCode: Int, baseMetaState: Int = 0) {
        val ic = currentInputConnection
        val now = SystemClock.uptimeMillis()
        var meta = baseMetaState
        if (modifierState.isCtrlActive) {
            meta = meta or KeyEvent.META_CTRL_ON or KeyEvent.META_CTRL_LEFT_ON
        }
        if (modifierState.isAltActive) {
            meta = meta or KeyEvent.META_ALT_ON or KeyEvent.META_ALT_LEFT_ON
        }
        if (modifierState.isShifted || modifierState.isCapsLock) {
            meta = meta or KeyEvent.META_SHIFT_ON or KeyEvent.META_SHIFT_LEFT_ON
        }

        if (ic != null) {
            val eventDown = KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0, meta)
            val eventUp = KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0, meta)
            ic.sendKeyEvent(eventDown)
            ic.sendKeyEvent(eventUp)
        } else {
            sendDownUpKeyEvents(keyCode)
        }
    }

    /**
     * Deletes the word immediately preceding the cursor using the local mirror (zero extra IPC).
     */
    private fun deleteWordBeforeCursor() {
        val ic = currentInputConnection ?: return
        val textBefore = typedWordMirror.textBeforeCursor()
        if (textBefore.isEmpty()) {
            // No read IPC during backspace repeat: issue hardware Ctrl+DEL or single DEL directly
            sendHardwareShortcut(KeyEvent.KEYCODE_DEL, ctrl = true)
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
            sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
            typedWordMirror.onDeleteBeforeCursor(1)
        }
    }

    /**
     * Maps ASCII characters to their Android hardware key codes for Termux and developer shortcuts.
     */
    private fun charToKeyCode(ch: Char): Int {
        return when (ch) {
            in 'a'..'z' -> KeyEvent.KEYCODE_A + (ch - 'a')
            in '0'..'9' -> KeyEvent.KEYCODE_0 + (ch - '0')
            ' ' -> KeyEvent.KEYCODE_SPACE
            '\n' -> KeyEvent.KEYCODE_ENTER
            '\t' -> KeyEvent.KEYCODE_TAB
            '/' -> KeyEvent.KEYCODE_SLASH
            '\\' -> KeyEvent.KEYCODE_BACKSLASH
            '-' -> KeyEvent.KEYCODE_MINUS
            '=' -> KeyEvent.KEYCODE_EQUALS
            '[' -> KeyEvent.KEYCODE_LEFT_BRACKET
            ']' -> KeyEvent.KEYCODE_RIGHT_BRACKET
            ';' -> KeyEvent.KEYCODE_SEMICOLON
            '\'' -> KeyEvent.KEYCODE_APOSTROPHE
            '`' -> KeyEvent.KEYCODE_GRAVE
            ',' -> KeyEvent.KEYCODE_COMMA
            '.' -> KeyEvent.KEYCODE_PERIOD
            else -> KeyEvent.KEYCODE_UNKNOWN
        }
    }
}
