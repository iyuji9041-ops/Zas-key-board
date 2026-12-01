package com.example

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.ui.theme.MyApplicationTheme
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private data class HomeNavTab(
    val label: String,
    val icon: ImageVector
)

private val HOME_TABS = listOf(
    HomeNavTab("Keyboard", Icons.Filled.Keyboard),
    HomeNavTab("Customize", Icons.Filled.ThemePalette),
    HomeNavTab("Settings", Icons.Filled.Settings)
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MyApplicationTheme {
                KeyboardSetupAndSandboxScreen()
            }
        }
    }
}

/**
 * PhoneCursor-inspired AMOLED Home Screen for Zas Keyboard.
 * Features a 3-tab HorizontalPager + FloatingBottomDock:
 * 1. Keyboard: Setup status, Enable/Select steps, Live Test Sandbox, 4-Corner Gesture Tutorial, Privacy Policy
 * 2. Customize: Keyboard Theme swatches, Custom Macros, Custom Symbols & Kaomoji Packs
 * 3. Settings: Typing & Gesture Engine (Key Repeat, Circle Gestures, Swipe Distance, Slider Sensitivity) & Layout/Feedback
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KeyboardSetupAndSandboxScreen() {
    val context = LocalContext.current
    var isKeyboardEnabled by remember { mutableStateOf(false) }
    var isKeyboardSelected by remember { mutableStateOf(false) }
    var testText by remember { mutableStateOf("") }

    // Preferences state
    var currentTheme by remember { mutableStateOf(KeyboardPreferences.getThemeMode(context)) }
    var isNumberRowEnabled by remember { mutableStateOf(KeyboardPreferences.isNumberRowEnabled(context)) }
    var isHapticEnabled by remember { mutableStateOf(KeyboardPreferences.isHapticEnabled(context)) }
    var keyHeightDp by remember { mutableIntStateOf(KeyboardPreferences.getKeyHeight(context)) }
    var swipeSensitivityPx by remember { mutableFloatStateOf(KeyboardPreferences.getSwipeSensitivity(context)) }
    var oneHandedMode by remember { mutableStateOf(KeyboardPreferences.getOneHandedMode(context)) }
    var isKeyRepeatEnabled by remember { mutableStateOf(KeyboardPreferences.isKeyRepeatEnabled(context)) }
    var isCircleGesturesEnabled by remember { mutableStateOf(KeyboardPreferences.isCircleGesturesEnabled(context)) }
    var sliderSensitivityPct by remember { mutableIntStateOf((KeyboardPreferences.getSliderSensitivity(context) * 100f).roundToInt()) }

    // Macros & Custom Symbols state
    var customMacros by remember { mutableStateOf(MacroEngine.getCustomMacros(context)) }
    var newMacroTrigger by remember { mutableStateOf("") }
    var newMacroExpansion by remember { mutableStateOf("") }
    var customCategories by remember { mutableStateOf(CustomSymbolsManager.getCustomCategories(context)) }
    var selectedCustomCatIndex by remember { mutableIntStateOf(0) }
    var newCategoryName by remember { mutableStateOf("") }
    var isAddingNewPack by remember { mutableStateOf(false) }
    var newSymbolText by remember { mutableStateOf("") }

    var showPrivacyDialog by remember { mutableStateOf(false) }

    fun refreshStatus() {
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        val enabledList = imm?.enabledInputMethodList ?: emptyList()
        isKeyboardEnabled = enabledList.any { it.packageName == context.packageName }

        val defaultIme = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.DEFAULT_INPUT_METHOD
        )
        isKeyboardSelected = defaultIme?.contains(context.packageName) == true
        currentTheme = KeyboardPreferences.getThemeMode(context)
        isNumberRowEnabled = KeyboardPreferences.isNumberRowEnabled(context)
        isHapticEnabled = KeyboardPreferences.isHapticEnabled(context)
        keyHeightDp = KeyboardPreferences.getKeyHeight(context)
        swipeSensitivityPx = KeyboardPreferences.getSwipeSensitivity(context)
        oneHandedMode = KeyboardPreferences.getOneHandedMode(context)
        isKeyRepeatEnabled = KeyboardPreferences.isKeyRepeatEnabled(context)
        isCircleGesturesEnabled = KeyboardPreferences.isCircleGesturesEnabled(context)
        sliderSensitivityPct = (KeyboardPreferences.getSliderSensitivity(context) * 100f).roundToInt()
        customMacros = MacroEngine.getCustomMacros(context)
        customCategories = CustomSymbolsManager.getCustomCategories(context)
    }

    LaunchedEffect(Unit) {
        refreshStatus()
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshStatus()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val pagerState = rememberPagerState(pageCount = { HOME_TABS.size })
    val scope = rememberCoroutineScope()

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing.only(
            WindowInsetsSides.Top + WindowInsetsSides.Horizontal
        ),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color.Black)
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp))
                                .clickable {
                                    context.startActivity(
                                        Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/iyuji9041-ops"))
                                    )
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.zaswix_logo),
                                contentDescription = "Zaswix Logo",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        Text(
                            text = "Zas Keyboard",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            HorizontalPager(
                state = pagerState,
                beyondViewportPageCount = 2,
                modifier = Modifier.fillMaxSize()
            ) { page ->
                val tabContentPadding = PaddingValues(bottom = 104.dp)
                when (page) {
                    0 -> KeyboardHomeTab(
                        isKeyboardEnabled = isKeyboardEnabled,
                        isKeyboardSelected = isKeyboardSelected,
                        testText = testText,
                        onTestTextChange = { testText = it },
                        swipeSensitivityPx = swipeSensitivityPx,
                        contentPadding = tabContentPadding,
                        onEnableClick = {
                            context.startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
                        },
                        onSelectClick = {
                            val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                            imm?.showInputMethodPicker()
                        },
                        onOpenPrivacy = { showPrivacyDialog = true }
                    )

                    1 -> CustomizeKeyboardTab(
                        currentTheme = currentTheme,
                        onThemeChange = { mode ->
                            currentTheme = mode
                            KeyboardPreferences.setThemeMode(context, mode)
                        },
                        customMacros = customMacros,
                        newMacroTrigger = newMacroTrigger,
                        onNewMacroTriggerChange = { newMacroTrigger = it },
                        newMacroExpansion = newMacroExpansion,
                        onNewMacroExpansionChange = { newMacroExpansion = it },
                        onAddMacro = {
                            if (newMacroTrigger.isNotBlank() && newMacroExpansion.isNotBlank()) {
                                val trigger = if (newMacroTrigger.startsWith(";")) newMacroTrigger else ";$newMacroTrigger"
                                MacroEngine.addCustomMacro(context, trigger, newMacroExpansion)
                                customMacros = MacroEngine.getCustomMacros(context)
                                newMacroTrigger = ""
                                newMacroExpansion = ""
                            }
                        },
                        onDeleteMacro = { trigger ->
                            MacroEngine.removeCustomMacro(context, trigger)
                            customMacros = MacroEngine.getCustomMacros(context)
                        },
                        customCategories = customCategories,
                        selectedCustomCatIndex = selectedCustomCatIndex,
                        onSelectCustomCat = { selectedCustomCatIndex = it },
                        isAddingNewPack = isAddingNewPack,
                        onToggleAddingPack = { isAddingNewPack = !isAddingNewPack },
                        newCategoryName = newCategoryName,
                        onNewCategoryNameChange = { newCategoryName = it },
                        onCreateCategory = {
                            if (newCategoryName.isNotBlank()) {
                                CustomSymbolsManager.addCategory(context, newCategoryName.trim())
                                customCategories = CustomSymbolsManager.getCustomCategories(context)
                                selectedCustomCatIndex = (customCategories.size - 1).coerceAtLeast(0)
                                newCategoryName = ""
                                isAddingNewPack = false
                            }
                        },
                        onDeleteCategory = { name ->
                            CustomSymbolsManager.deleteCategory(context, name)
                            customCategories = CustomSymbolsManager.getCustomCategories(context)
                            selectedCustomCatIndex = selectedCustomCatIndex.coerceIn(0, (customCategories.size - 1).coerceAtLeast(0))
                        },
                        newSymbolText = newSymbolText,
                        onNewSymbolTextChange = { newSymbolText = it },
                        onAddSymbol = { catName ->
                            when (CustomSymbolsManager.addSymbolToCategory(context, catName, newSymbolText)) {
                                AddSymbolResult.ADDED -> {
                                    customCategories = CustomSymbolsManager.getCustomCategories(context)
                                    newSymbolText = ""
                                    Toast.makeText(context, "Added to '$catName'", Toast.LENGTH_SHORT).show()
                                }
                                AddSymbolResult.DUPLICATE -> {
                                    Toast.makeText(context, "Symbol already exists in '$catName'", Toast.LENGTH_SHORT).show()
                                }
                                AddSymbolResult.EMPTY -> {
                                    Toast.makeText(context, "Enter a symbol first", Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        onQuickAddPack = { catName, symbols, label ->
                            var added = 0
                            symbols.forEach {
                                if (CustomSymbolsManager.addSymbolToCategory(context, catName, it) == AddSymbolResult.ADDED) {
                                    added++
                                }
                            }
                            customCategories = CustomSymbolsManager.getCustomCategories(context)
                            val msg = if (added > 0) "Added $added $label" else "All $label already in pack"
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                        },
                        onRemoveSymbol = { catName, sym ->
                            CustomSymbolsManager.removeSymbolFromCategory(context, catName, sym)
                            customCategories = CustomSymbolsManager.getCustomCategories(context)
                        },
                        onResetSymbols = {
                            CustomSymbolsManager.resetToDefaults(context)
                            customCategories = CustomSymbolsManager.getCustomCategories(context)
                            selectedCustomCatIndex = 0
                        },
                        contentPadding = tabContentPadding
                    )

                    else -> KeyboardSettingsTab(
                        keyHeightDp = keyHeightDp,
                        onKeyHeightChange = {
                            keyHeightDp = it
                            KeyboardPreferences.setKeyHeight(context, it)
                        },
                        isNumberRowEnabled = isNumberRowEnabled,
                        onNumberRowChange = {
                            isNumberRowEnabled = it
                            KeyboardPreferences.setNumberRowEnabled(context, it)
                        },
                        oneHandedMode = oneHandedMode,
                        onOneHandedModeChange = {
                            oneHandedMode = it
                            KeyboardPreferences.setOneHandedMode(context, it)
                        },
                        isHapticEnabled = isHapticEnabled,
                        onHapticChange = {
                            isHapticEnabled = it
                            KeyboardPreferences.setHapticEnabled(context, it)
                        },
                        isKeyRepeatEnabled = isKeyRepeatEnabled,
                        onKeyRepeatChange = {
                            isKeyRepeatEnabled = it
                            KeyboardPreferences.setKeyRepeatEnabled(context, it)
                        },
                        isCircleGesturesEnabled = isCircleGesturesEnabled,
                        onCircleGesturesChange = {
                            isCircleGesturesEnabled = it
                            KeyboardPreferences.setCircleGesturesEnabled(context, it)
                        },
                        swipeSensitivityPx = swipeSensitivityPx,
                        onSwipeSensitivityChange = {
                            swipeSensitivityPx = it
                            KeyboardPreferences.setSwipeSensitivity(context, it)
                        },
                        sliderSensitivityPct = sliderSensitivityPct,
                        onSliderSensitivityChange = {
                            sliderSensitivityPct = it
                            KeyboardPreferences.setSliderSensitivityPct(context, it)
                        },
                        onResetAll = {
                            KeyboardPreferences.resetAll(context)
                            refreshStatus()
                            Toast.makeText(context, "Settings reset to defaults", Toast.LENGTH_SHORT).show()
                        },
                        contentPadding = tabContentPadding
                    )
                }
            }

            FloatingBottomDock(
                selectedIndex = pagerState.currentPage,
                onSelect = { index ->
                    scope.launch {
                        pagerState.animateScrollToPage(index)
                    }
                },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 14.dp)
            )
        }
    }

    if (showPrivacyDialog) {
        AlertDialog(
            onDismissRequest = { showPrivacyDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            title = { Text("Privacy & Usage Policy") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "1. Zero Data Collection & Local Storage:\n" +
                            "Zas Keyboard is engineered with a strict privacy-first architecture. Keystrokes, passwords, and clipboard history stay strictly on your device.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "2. Voice-to-Text:\n" +
                            "Microphone access is used only when tapping the mic key via Android's SpeechRecognizer. Audio is never saved or logged.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "3. 100% Offline (No Internet Permission):\n" +
                            "Zas Keyboard does not declare android.permission.INTERNET and never makes network requests.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "4. License (GPL-3.0):\n" +
                            "Input gesture and modifier engine behaviour is reimplemented from Unexpected Keyboard (GPL-3.0).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    showPrivacyDialog = false
                    context.startActivity(
                        Intent(
                            Intent.ACTION_VIEW,
                            Uri.parse("https://iyuji9041-ops.github.io/Zas-key-board/privacy.html")
                        )
                    )
                }) {
                    Text("Web Policy ↗")
                }
            },
            dismissButton = {
                TextButton(onClick = { showPrivacyDialog = false }) {
                    Text("Close")
                }
            }
        )
    }
}

@Composable
private fun FloatingBottomDock(
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(32.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 6.dp,
        shadowElevation = 8.dp,
        border = BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
        ),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            HOME_TABS.forEachIndexed { index, tab ->
                val selected = selectedIndex == index
                val pillColor by animateColorAsState(
                    targetValue = if (selected) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        Color.Transparent
                    },
                    label = "navPillColor"
                )
                val contentColor by animateColorAsState(
                    targetValue = if (selected) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    label = "navContentColor"
                )

                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = pillColor,
                    modifier = Modifier
                        .clip(RoundedCornerShape(24.dp))
                        .clickable { onSelect(index) }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = tab.icon,
                            contentDescription = tab.label,
                            tint = contentColor,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            color = contentColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun KeyboardHomeTab(
    isKeyboardEnabled: Boolean,
    isKeyboardSelected: Boolean,
    testText: String,
    onTestTextChange: (String) -> Unit,
    swipeSensitivityPx: Float,
    contentPadding: PaddingValues,
    onEnableClick: () -> Unit,
    onSelectClick: () -> Unit,
    onOpenPrivacy: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxWidth()
                .padding(contentPadding)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Hero Banner Card (matching PhoneCursor's primaryContainer hero card)
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Icon(
                        imageVector = if (isKeyboardEnabled && isKeyboardSelected) {
                            Icons.Filled.CheckCircle
                        } else {
                            Icons.Filled.Keyboard
                        },
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(24.dp)
                    )
                    Column {
                        Text(
                            text = if (isKeyboardEnabled && isKeyboardSelected) {
                                "Zas Keyboard • Active & Ready"
                            } else {
                                "Zas Keyboard • Fast Gesture IME"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = if (isKeyboardEnabled && isKeyboardSelected) {
                                "16-sector swipe typing, Termux shortcuts, and live trackpad ready."
                            } else {
                                "Complete the 2 quick setup steps below to start typing."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }

            ActionCard(
                icon = if (isKeyboardEnabled) Icons.Filled.CheckCircle else Icons.Filled.Settings,
                iconTint = MaterialTheme.colorScheme.primary,
                title = "1. Enable Keyboard",
                subtitle = if (isKeyboardEnabled) {
                    "Enabled in Android Language & Input settings."
                } else {
                    "Turn ON Zas Keyboard in system input settings."
                },
                onClick = onEnableClick
            ) {
                OutlinedButton(
                    onClick = onEnableClick,
                    modifier = Modifier.testTag("enable_keyboard_button")
                ) {
                    Text(if (isKeyboardEnabled) "Settings" else "Enable")
                }
            }

            ActionCard(
                icon = if (isKeyboardSelected) Icons.Filled.CheckCircle else Icons.Filled.Keyboard,
                iconTint = MaterialTheme.colorScheme.primary,
                title = "2. Select Keyboard",
                subtitle = if (isKeyboardSelected) {
                    "Currently active as your default keyboard."
                } else {
                    "Switch your active input method to Zas Keyboard."
                },
                onClick = onSelectClick
            ) {
                OutlinedButton(
                    onClick = onSelectClick,
                    enabled = isKeyboardEnabled,
                    modifier = Modifier.testTag("select_keyboard_button")
                ) {
                    Text(if (isKeyboardSelected) "Active" else "Select")
                }
            }

            // Live Test Sandbox Card
            ElevatedCard(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.elevatedCardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.TouchApp,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "Live Test Sandbox",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Text(
                        text = "Test corner swipes, hold-to-repeat, spacebar cursor scrubbing, and Ctrl shortcuts.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = testText,
                        onValueChange = onTestTextChange,
                        placeholder = { Text("Tap here to type with Zas Keyboard...") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sandbox_text_field"),
                        shape = RoundedCornerShape(12.dp),
                        trailingIcon = {
                            if (testText.isNotEmpty()) {
                                IconButton(onClick = { onTestTextChange("") }) {
                                    Icon(
                                        imageVector = Icons.Default.Clear,
                                        contentDescription = "Clear text",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        },
                        maxLines = 5
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${testText.length} characters",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (testText.isNotEmpty()) {
                            TextButton(onClick = { onTestTextChange("") }) {
                                Text("Clear")
                            }
                        }
                    }
                }
            }

            GestureTutorialCard(swipeSensitivityPx = swipeSensitivityPx)

            ActionCard(
                icon = Icons.Filled.Info,
                iconTint = MaterialTheme.colorScheme.primary,
                title = "Privacy & GPL-3.0 Policy",
                subtitle = "100% local keystrokes, offline voice option, and open-source notice.",
                onClick = onOpenPrivacy
            ) {
                TextButton(onClick = onOpenPrivacy) { Text("View") }
            }
        }
    }
}

@Composable
private fun CustomizeKeyboardTab(
    currentTheme: KeyboardThemeMode,
    onThemeChange: (KeyboardThemeMode) -> Unit,
    customMacros: Map<String, String>,
    newMacroTrigger: String,
    onNewMacroTriggerChange: (String) -> Unit,
    newMacroExpansion: String,
    onNewMacroExpansionChange: (String) -> Unit,
    onAddMacro: () -> Unit,
    onDeleteMacro: (String) -> Unit,
    customCategories: List<SymbolCategory>,
    selectedCustomCatIndex: Int,
    onSelectCustomCat: (Int) -> Unit,
    isAddingNewPack: Boolean,
    onToggleAddingPack: () -> Unit,
    newCategoryName: String,
    onNewCategoryNameChange: (String) -> Unit,
    onCreateCategory: () -> Unit,
    onDeleteCategory: (String) -> Unit,
    newSymbolText: String,
    onNewSymbolTextChange: (String) -> Unit,
    onAddSymbol: (String) -> Unit,
    onQuickAddPack: (String, List<String>, String) -> Unit,
    onRemoveSymbol: (String, String) -> Unit,
    onResetSymbols: () -> Unit,
    contentPadding: PaddingValues
) {
    val activeCat = customCategories.getOrNull(selectedCustomCatIndex)
        ?: customCategories.firstOrNull()
        ?: SymbolCategory("My Symbols", "★", emptyList(), isCustom = true)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxWidth()
                .padding(contentPadding)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Keyboard Theme Selector
            SettingsSectionCard(title = "Keyboard Surface Theme") {
                Text(
                    text = "Select the visual style of your keyboard keys & accents.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ThemeCard(
                        title = "AMOLED",
                        color = Color(0xFF000000),
                        accentColor = Color(0xFF7BE8DF),
                        isSelected = currentTheme == KeyboardThemeMode.AMOLED_BLACK,
                        modifier = Modifier.weight(1f),
                        onClick = { onThemeChange(KeyboardThemeMode.AMOLED_BLACK) }
                    )
                    ThemeCard(
                        title = "Cyber",
                        color = Color(0xFF090A10),
                        accentColor = Color(0xFFFF007F),
                        isSelected = currentTheme == KeyboardThemeMode.CYBER_NEON || currentTheme == KeyboardThemeMode.CYBER_DARK,
                        modifier = Modifier.weight(1f),
                        onClick = { onThemeChange(KeyboardThemeMode.CYBER_NEON) }
                    )
                    ThemeCard(
                        title = "Slate",
                        color = Color(0xFF181B22),
                        accentColor = Color(0xFF14B8A6),
                        isSelected = currentTheme == KeyboardThemeMode.SLATE_DARK || currentTheme == KeyboardThemeMode.SLATE,
                        modifier = Modifier.weight(1f),
                        onClick = { onThemeChange(KeyboardThemeMode.SLATE_DARK) }
                    )
                    ThemeCard(
                        title = "Frost",
                        color = Color(0xFF334155),
                        accentColor = Color(0xFF3B82F6),
                        isSelected = currentTheme == KeyboardThemeMode.FROST_LIGHT || currentTheme == KeyboardThemeMode.LIGHT,
                        modifier = Modifier.weight(1f),
                        onClick = { onThemeChange(KeyboardThemeMode.FROST_LIGHT) }
                    )
                }
            }

            // 2. Text Expansion & Custom Macros
            SettingsSectionCard(title = "Text Expansion & Macros") {
                Text(
                    text = "Built-in: ;date, ;time, ;sh. Add your own shortcuts below.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    customMacros.forEach { (trigger, expansion) ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Text(
                                        text = trigger,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 13.sp
                                    )
                                    Text("→", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
                                    Text(
                                        text = expansion,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        fontSize = 13.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(
                                    onClick = { onDeleteMacro(trigger) },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Delete,
                                        contentDescription = "Delete Macro",
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = newMacroTrigger,
                        onValueChange = onNewMacroTriggerChange,
                        label = { Text("Shortcut (;xyz)") },
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = newMacroExpansion,
                        onValueChange = onNewMacroExpansionChange,
                        label = { Text("Expanded Text") },
                        modifier = Modifier.weight(1.3f),
                        singleLine = true
                    )
                }
                Button(
                    onClick = onAddMacro,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Add Custom Macro Shortcut")
                }
            }

            // 3. Custom Symbols & Kaomoji Packs
            SettingsSectionCard(title = "Custom Symbols & Kaomoji Packs") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Manage custom symbol packs synced live to the keyboard.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onToggleAddingPack) {
                        Text(if (isAddingNewPack) "Cancel" else "+ New Pack")
                    }
                }

                // Pack selector pills
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    customCategories.forEachIndexed { index, cat ->
                        val isSel = selectedCustomCatIndex == index
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = if (isSel) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHighest
                            },
                            border = BorderStroke(
                                1.dp,
                                if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                            ),
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .clickable { onSelectCustomCat(index) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "${cat.icon} ${cat.name} (${cat.symbols.size})",
                                    fontSize = 12.sp,
                                    fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (isSel) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    }
                                )
                                if (customCategories.size > 1) {
                                    Text(
                                        text = "✕",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.clickable { onDeleteCategory(cat.name) }
                                    )
                                }
                            }
                        }
                    }
                }

                if (isAddingNewPack) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = newCategoryName,
                            onValueChange = onNewCategoryNameChange,
                            label = { Text("New Pack Name (e.g. Gaming)") },
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                        Button(onClick = onCreateCategory, shape = RoundedCornerShape(10.dp)) {
                            Text("Create")
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = newSymbolText,
                        onValueChange = onNewSymbolTextChange,
                        label = { Text("Add to '${activeCat.name}' (★, ⚡, (^^))") },
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                    Button(
                        onClick = { onAddSymbol(activeCat.name) },
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Add")
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            onQuickAddPack(
                                activeCat.name,
                                listOf("★", "☆", "✦", "⚡", "❤", "✓", "✕", "∞"),
                                "symbol(s)"
                            )
                        },
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("+ Shapes", fontSize = 11.sp)
                    }
                    OutlinedButton(
                        onClick = {
                            onQuickAddPack(
                                activeCat.name,
                                listOf("(•‿•)", "(^^)", "¯\\_(ツ)_/¯", "(◕ᴗ◕✿)", "(｡•̀ᴗ-)✧"),
                                "kaomoji"
                            )
                        },
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("+ Kaomoji", fontSize = 11.sp)
                    }
                    OutlinedButton(
                        onClick = {
                            onQuickAddPack(
                                activeCat.name,
                                listOf("±", "≠", "≈", "√", "π", "∫", "∑", "≤", "≥"),
                                "math symbol(s)"
                            )
                        },
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("+ Math", fontSize = 11.sp)
                    }
                    OutlinedButton(onClick = onResetSymbols, shape = RoundedCornerShape(10.dp)) {
                        Text("Reset", fontSize = 11.sp)
                    }
                }

                if (activeCat.symbols.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        activeCat.symbols.forEach { sym ->
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = sym,
                                        fontSize = 14.sp,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "✕",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.clickable { onRemoveSymbol(activeCat.name, sym) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun KeyboardSettingsTab(
    keyHeightDp: Int,
    onKeyHeightChange: (Int) -> Unit,
    isNumberRowEnabled: Boolean,
    onNumberRowChange: (Boolean) -> Unit,
    oneHandedMode: OneHandedMode,
    onOneHandedModeChange: (OneHandedMode) -> Unit,
    isHapticEnabled: Boolean,
    onHapticChange: (Boolean) -> Unit,
    isKeyRepeatEnabled: Boolean,
    onKeyRepeatChange: (Boolean) -> Unit,
    isCircleGesturesEnabled: Boolean,
    onCircleGesturesChange: (Boolean) -> Unit,
    swipeSensitivityPx: Float,
    onSwipeSensitivityChange: (Float) -> Unit,
    sliderSensitivityPct: Int,
    onSliderSensitivityChange: (Int) -> Unit,
    onResetAll: () -> Unit,
    contentPadding: PaddingValues
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxWidth()
                .padding(contentPadding)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            SettingsSectionCard(title = "Typing & Gesture Engine") {
                SettingsToggleRow(
                    title = "Key Repeat on Hold",
                    subtitle = "Hold center or swiped character keys (600 ms) to repeat-type continuously.",
                    checked = isKeyRepeatEnabled,
                    onCheckedChange = onKeyRepeatChange
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                SettingsToggleRow(
                    title = "Circle & Round-Trip Gestures",
                    subtitle = "Clockwise circle for Shift variant, anticlockwise for secondary, return to center for round-trip.",
                    checked = isCircleGesturesEnabled,
                    onCheckedChange = onCircleGesturesChange
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                SettingsSliderRow(
                    label = "Swipe Distance Threshold",
                    valueText = "${swipeSensitivityPx.roundToInt()} px",
                    value = swipeSensitivityPx,
                    range = 20f..60f,
                    onValueChange = onSwipeSensitivityChange
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                SettingsSliderRow(
                    label = "Cursor Slider Sensitivity",
                    valueText = "$sliderSensitivityPct%",
                    value = sliderSensitivityPct.toFloat(),
                    range = 10f..100f,
                    onValueChange = { onSliderSensitivityChange(it.roundToInt()) }
                )
            }

            SettingsSectionCard(title = "Layout & Feedback") {
                SettingsSliderRow(
                    label = "Key Height",
                    valueText = "$keyHeightDp dp",
                    value = keyHeightDp.toFloat(),
                    range = 56f..88f,
                    onValueChange = { onKeyHeightChange(it.roundToInt()) }
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                SettingsToggleRow(
                    title = "Dedicated Top Number Row",
                    subtitle = "Show 1–0 number row above QWERTY (disabled by default).",
                    checked = isNumberRowEnabled,
                    onCheckedChange = onNumberRowChange
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "One-Handed Ergonomics",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OneHandedMode.entries.forEach { mode ->
                            val isSel = oneHandedMode == mode
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (isSel) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHighest
                                },
                                border = BorderStroke(
                                    1.dp,
                                    if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { onOneHandedModeChange(mode) }
                            ) {
                                Text(
                                    text = mode.displayName,
                                    fontSize = 11.sp,
                                    fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (isSel) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp)
                                )
                            }
                        }
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                SettingsToggleRow(
                    title = "Haptic Tick Feedback",
                    subtitle = "Vibrate subtly on key press and gesture direction change.",
                    checked = isHapticEnabled,
                    onCheckedChange = onHapticChange
                )
            }

            OutlinedButton(
                onClick = onResetAll,
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.error
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Reset All Settings to Original Defaults")
            }

            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
private fun ActionCard(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    trailing: @Composable () -> Unit
) {
    ElevatedCard(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(24.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            trailing()
        }
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    ElevatedCard(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary
            )
            content()
        }
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}

@Composable
private fun SettingsSliderRow(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.secondaryContainer)
                    .padding(horizontal = 8.dp, vertical = 2.dp)
            ) {
                Text(
                    text = valueText,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onValueChange,
            valueRange = range
        )
    }
}

@Composable
private fun ThemeCard(
    title: String,
    color: Color,
    accentColor: Color,
    isSelected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Card(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .border(
                width = if (isSelected) 2.dp else 1.dp,
                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                shape = RoundedCornerShape(12.dp)
            ),
        colors = CardDefaults.cardColors(containerColor = color),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(accentColor)
            )
            Text(
                text = title,
                fontSize = 11.sp,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                color = Color.White,
                textAlign = TextAlign.Center,
                maxLines = 1
            )
        }
    }
}

/**
 * 4-Corner Gesture Tutorial Card.
 * Allows users to practice swipes into 4 corners and inspect real-time quadrant resolution on a compass.
 */
@Composable
fun GestureTutorialCard(swipeSensitivityPx: Float) {
    var activeDirection by remember { mutableStateOf<SwipeDirection?>(null) }
    var lastTriggeredDirection by remember { mutableStateOf<SwipeDirection?>(null) }
    var triggerCount by remember { mutableIntStateOf(0) }

    val centerChar = "e"
    val topLeftChar = "3"
    val topRightChar = "#"
    val bottomLeftChar = "{"
    val bottomRightChar = "}"

    fun getCharForDirection(direction: SwipeDirection?): String {
        return when (direction) {
            SwipeDirection.CENTER -> centerChar
            SwipeDirection.TOP_LEFT -> topLeftChar
            SwipeDirection.TOP_RIGHT -> topRightChar
            SwipeDirection.BOTTOM_LEFT -> bottomLeftChar
            SwipeDirection.BOTTOM_RIGHT -> bottomRightChar
            else -> centerChar
        }
    }

    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Gesture,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "4-Corner Gesture Tutorial",
                    fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.titleMedium
                )
            }

            Text(
                text = "Tap center or flick toward any corner (hold 600 ms to repeat-type).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "PRACTICE KEY",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )

                    Box(
                        modifier = Modifier
                            .size(width = 84.dp, height = 72.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (activeDirection != null) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHighest
                                }
                            )
                            .border(
                                width = 1.5.dp,
                                color = if (activeDirection != null) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant
                                },
                                shape = RoundedCornerShape(10.dp)
                            )
                            .swipeableKeyWithDragGestures(
                                thresholdPx = swipeSensitivityPx,
                                onDirectionChange = { dir -> activeDirection = dir },
                                onTrigger = { dir ->
                                    lastTriggeredDirection = dir
                                    triggerCount++
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = topLeftChar,
                            fontSize = 12.sp,
                            fontWeight = if (activeDirection == SwipeDirection.TOP_LEFT) FontWeight.Bold else FontWeight.SemiBold,
                            color = if (activeDirection == SwipeDirection.TOP_LEFT) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(start = 6.dp, top = 4.dp)
                        )
                        Text(
                            text = topRightChar,
                            fontSize = 12.sp,
                            fontWeight = if (activeDirection == SwipeDirection.TOP_RIGHT) FontWeight.Bold else FontWeight.SemiBold,
                            color = if (activeDirection == SwipeDirection.TOP_RIGHT) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(end = 6.dp, top = 4.dp)
                        )
                        Text(
                            text = centerChar,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            color = if (activeDirection == SwipeDirection.CENTER) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = bottomLeftChar,
                            fontSize = 12.sp,
                            fontWeight = if (activeDirection == SwipeDirection.BOTTOM_LEFT) FontWeight.Bold else FontWeight.SemiBold,
                            color = if (activeDirection == SwipeDirection.BOTTOM_LEFT) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(start = 6.dp, bottom = 4.dp)
                        )
                        Text(
                            text = bottomRightChar,
                            fontSize = 12.sp,
                            fontWeight = if (activeDirection == SwipeDirection.BOTTOM_RIGHT) FontWeight.Bold else FontWeight.SemiBold,
                            color = if (activeDirection == SwipeDirection.BOTTOM_RIGHT) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(end = 6.dp, bottom = 4.dp)
                        )
                    }
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "4-CORNER COMPASS",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            CompassCell("↖ $topLeftChar", activeDirection == SwipeDirection.TOP_LEFT)
                            CompassCell("↗ $topRightChar", activeDirection == SwipeDirection.TOP_RIGHT)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            CompassCell("↙ $bottomLeftChar", activeDirection == SwipeDirection.BOTTOM_LEFT)
                            CompassCell("↘ $bottomRightChar", activeDirection == SwipeDirection.BOTTOM_RIGHT)
                        }
                    }
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Active: ${activeDirection?.name ?: "IDLE"}",
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Last: '${getCharForDirection(lastTriggeredDirection)}' ($triggerCount×)",
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun CompassCell(text: String, isHighlight: Boolean) {
    Box(
        modifier = Modifier
            .size(width = 56.dp, height = 32.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(
                if (isHighlight) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest
            )
            .border(
                1.dp,
                if (isHighlight) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                RoundedCornerShape(8.dp)
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            fontSize = 11.sp,
            fontWeight = if (isHighlight) FontWeight.Bold else FontWeight.Normal,
            color = if (isHighlight) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
