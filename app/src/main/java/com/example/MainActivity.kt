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
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.material.icons.filled.Info
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.MyApplicationTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MyApplicationTheme {
                KeyboardSetupAndSandboxScreen()
            }
        }
    }
}

/**
 * Setup and Sandbox Screen for Custom Pro Keyboard.
 * Includes:
 * 1. 2-Step Onboarding Screen ("1. Enable Keyboard" & "2. Select Keyboard")
 * 2. Live Interactive Test Text Box
 * 3. Settings: Key Height Slider, Swipe Sensitivity Slider, Haptic Vibration Toggle, Top Number Row Toggle, 4 Themes, and One-Handed Mode
 * 4. Text Expansion & Custom Macro Manager
 * 5. 4-Corner Gesture Tutorial & Interactive Compass
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KeyboardSetupAndSandboxScreen() {
    val context = LocalContext.current
    var isKeyboardEnabled by remember { mutableStateOf(false) }
    var isKeyboardSelected by remember { mutableStateOf(false) }
    var testText by remember { mutableStateOf("") }

    // Settings States
    var currentTheme by remember { mutableStateOf(KeyboardPreferences.getThemeMode(context)) }
    var isNumberRowEnabled by remember { mutableStateOf(KeyboardPreferences.isNumberRowEnabled(context)) }
    var isHapticEnabled by remember { mutableStateOf(KeyboardPreferences.isHapticEnabled(context)) }
    var keyHeightDp by remember { mutableStateOf(KeyboardPreferences.getKeyHeight(context)) }
    var swipeSensitivityPx by remember { mutableStateOf(KeyboardPreferences.getSwipeSensitivity(context)) }
    var oneHandedMode by remember { mutableStateOf(KeyboardPreferences.getOneHandedMode(context)) }
    var customMacros by remember { mutableStateOf(MacroEngine.getCustomMacros(context)) }
    var newMacroTrigger by remember { mutableStateOf("") }
    var newMacroExpansion by remember { mutableStateOf("") }
    var customCategories by remember { mutableStateOf(CustomSymbolsManager.getCustomCategories(context)) }
    var selectedCustomCatIndex by remember { mutableStateOf(0) }
    var newCategoryName by remember { mutableStateOf("") }
    var isAddingNewPack by remember { mutableStateOf(false) }
    var newSymbolText by remember { mutableStateOf("") }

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

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // Zaswix Brand Logo on Top-Left (tap to open GitHub profile)
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color.Black)
                                .border(1.5.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(10.dp))
                                .clickable {
                                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/iyuji9041-ops"))
                                    context.startActivity(intent)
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
                            text = "Zas key board",
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.titleMedium,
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
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Status Overview Header
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = if (isKeyboardEnabled && isKeyboardSelected) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                        }
                    ),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isKeyboardEnabled && isKeyboardSelected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
                                    }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (isKeyboardEnabled && isKeyboardSelected) {
                                    Icons.Default.CheckCircle
                                } else {
                                    Icons.Filled.Keyboard
                                },
                                contentDescription = null,
                                tint = if (isKeyboardEnabled && isKeyboardSelected) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(22.dp)
                            )
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isKeyboardEnabled && isKeyboardSelected) {
                                    "Keyboard is Active & Ready"
                                } else {
                                    "Setup Required"
                                },
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = if (isKeyboardEnabled && isKeyboardSelected) {
                                    "Ready to use across all apps & Termux. Test it below!"
                                } else {
                                    "Complete Step 1 & 2 to enable and select."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                // 2-Step Onboarding Cards
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Step 1: Enable Keyboard
                    Card(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = if (isKeyboardEnabled) Icons.Default.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                                    contentDescription = null,
                                    tint = if (isKeyboardEnabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "1. Enable Keyboard",
                                    fontWeight = FontWeight.SemiBold,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                            Button(
                                onClick = {
                                    context.startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("enable_keyboard_button"),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(if (isKeyboardEnabled) "Enabled" else "Enable", fontSize = 13.sp)
                            }
                        }
                    }

                    // Step 2: Select Keyboard
                    Card(
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = if (isKeyboardSelected) Icons.Default.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                                    contentDescription = null,
                                    tint = if (isKeyboardSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "2. Select Keyboard",
                                    fontWeight = FontWeight.SemiBold,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                            Button(
                                onClick = {
                                    refreshStatus()
                                    val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
                                    try {
                                        imm?.showInputMethodPicker()
                                    } catch (_: Exception) {
                                        context.startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS))
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("select_keyboard_button"),
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(if (isKeyboardSelected) "Active" else "Select", fontSize = 13.sp)
                            }
                        }
                    }
                }

                // Interactive Live Test Text Box
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.TouchApp,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Live Test Text Box",
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.titleSmall
                            )
                        }

                        Text(
                            text = "Tap below to test 4-corner swipes, spacebar trackpad cursor scrubbing, and smart backspace.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        OutlinedTextField(
                            value = testText,
                            onValueChange = { testText = it },
                            placeholder = {
                                Text("Tap here to type with Zas key board...")
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("sandbox_text_field"),
                            shape = RoundedCornerShape(10.dp),
                            trailingIcon = {
                                if (testText.isNotEmpty()) {
                                    IconButton(onClick = { testText = "" }) {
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
                                text = "${testText.length} characters typed",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            if (testText.isNotEmpty()) {
                                OutlinedButton(
                                    onClick = { testText = "" },
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text("Clear", fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }

                // 4-Corner Gesture Tutorial & Interactive Compass (Moved directly below Live Test Text Box)
                GestureTutorialCard(swipeSensitivityPx = swipeSensitivityPx)

                // Customization & Settings Card
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Settings,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Keyboard Customization & Settings",
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.titleSmall
                            )
                        }

                        // 1. Key Height Slider (56dp - 88dp)
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Key Height",
                                    fontWeight = FontWeight.SemiBold,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Text(
                                    text = "$keyHeightDp dp",
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                            Text(
                                text = "Controls keyboard height (Unexpected Keyboard default: 70 dp, ~35% of screen height). Increase up to 88 dp for extra large keys.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Slider(
                                value = keyHeightDp.toFloat(),
                                onValueChange = { newValue ->
                                    keyHeightDp = newValue.toInt()
                                    KeyboardPreferences.setKeyHeight(context, newValue.toInt())
                                },
                                valueRange = 56f..88f,
                                steps = 31,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        // 2. Swipe Sensitivity Slider (20px - 60px)
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Swipe Sensitivity Threshold",
                                    fontWeight = FontWeight.SemiBold,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Text(
                                    text = "${swipeSensitivityPx.toInt()} px",
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                            Text(
                                text = "Drag distance required to activate a corner. Lower values trigger with smaller flicks.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Slider(
                                value = swipeSensitivityPx,
                                onValueChange = { newValue ->
                                    swipeSensitivityPx = newValue
                                    KeyboardPreferences.setSwipeSensitivity(context, newValue)
                                },
                                valueRange = 20f..60f,
                                steps = 39,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        // 3. Haptic Vibration Toggle
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                Text(
                                    text = "Haptic Vibration Feedback",
                                    fontWeight = FontWeight.SemiBold,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Text(
                                    text = "Subtle tactile feedback when tapping keys, scrubbing cursor, and reaching corner gestures.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = isHapticEnabled,
                                onCheckedChange = { enabled ->
                                    isHapticEnabled = enabled
                                    KeyboardPreferences.setHapticEnabled(context, enabled)
                                }
                            )
                        }

                        // 4. Dedicated Number Row Toggle (Default: disabled)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                Text(
                                    text = "Dedicated Top Number Row (0-9)",
                                    fontWeight = FontWeight.SemiBold,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Text(
                                    text = "Disabled by default. Numbers 1-0 are always accessible via top-left corner flicks on Q-P.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = isNumberRowEnabled,
                                onCheckedChange = { enabled ->
                                    isNumberRowEnabled = enabled
                                    KeyboardPreferences.setNumberRowEnabled(context, enabled)
                                }
                            )
                        }

                        // 5. One-Handed Thumb Ergonomics
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "One-Handed Mode",
                                fontWeight = FontWeight.SemiBold,
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OneHandedMode.values().forEach { mode ->
                                    val isSelected = oneHandedMode == mode
                                    OutlinedButton(
                                        onClick = {
                                            oneHandedMode = mode
                                            KeyboardPreferences.setOneHandedMode(context, mode)
                                        },
                                        modifier = Modifier.weight(1f),
                                        colors = if (isSelected) androidx.compose.material3.ButtonDefaults.outlinedButtonColors(
                                            containerColor = MaterialTheme.colorScheme.primaryContainer
                                        ) else androidx.compose.material3.ButtonDefaults.outlinedButtonColors()
                                    ) {
                                        Text(
                                            text = mode.displayName,
                                            fontSize = 11.sp,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                }
                            }
                        }

                        // 6. 4 Pro Keyboard Themes (AMOLED Black, Cyber Neon, Slate Dark, Frost Light)
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Palette,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Keyboard Theme",
                                    fontWeight = FontWeight.SemiBold,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                ThemeCard(
                                    title = "AMOLED",
                                    color = Color(0xFF000000),
                                    accentColor = Color(0xFF00E5FF),
                                    isSelected = currentTheme == KeyboardThemeMode.AMOLED_BLACK,
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        currentTheme = KeyboardThemeMode.AMOLED_BLACK
                                        KeyboardPreferences.setThemeMode(context, KeyboardThemeMode.AMOLED_BLACK)
                                    }
                                )
                                ThemeCard(
                                    title = "Cyber Neon",
                                    color = Color(0xFF090A10),
                                    accentColor = Color(0xFF818CF8),
                                    isSelected = currentTheme == KeyboardThemeMode.CYBER_NEON || currentTheme == KeyboardThemeMode.CYBER_DARK,
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        currentTheme = KeyboardThemeMode.CYBER_NEON
                                        KeyboardPreferences.setThemeMode(context, KeyboardThemeMode.CYBER_NEON)
                                    }
                                )
                                ThemeCard(
                                    title = "Slate Dark",
                                    color = Color(0xFF181B22),
                                    accentColor = Color(0xFF14B8A6),
                                    isSelected = currentTheme == KeyboardThemeMode.SLATE_DARK || currentTheme == KeyboardThemeMode.SLATE,
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        currentTheme = KeyboardThemeMode.SLATE_DARK
                                        KeyboardPreferences.setThemeMode(context, KeyboardThemeMode.SLATE_DARK)
                                    }
                                )
                                ThemeCard(
                                    title = "Frost Light",
                                    color = Color(0xFFE2E8F0),
                                    accentColor = Color(0xFF2563EB),
                                    isSelected = currentTheme == KeyboardThemeMode.FROST_LIGHT || currentTheme == KeyboardThemeMode.LIGHT,
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        currentTheme = KeyboardThemeMode.FROST_LIGHT
                                        KeyboardPreferences.setThemeMode(context, KeyboardThemeMode.FROST_LIGHT)
                                    }
                                )
                            }
                        }
                    }
                }

                // Text Expansion & Custom Macro Manager Card
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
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
                                text = "Text Expansion & Custom Macros",
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.titleSmall
                            )
                        }

                        Text(
                            text = "Type any shortcut and it automatically expands into your full text snippet! Built-in: ;date, ;time, ;sh.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        // Existing user macros
                        customMacros.forEach { (trigger, expansion) ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = trigger,
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 13.sp,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = expansion,
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        MacroEngine.removeCustomMacro(context, trigger)
                                        customMacros = MacroEngine.getCustomMacros(context)
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Clear,
                                        contentDescription = "Delete",
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }

                        // Add new macro inputs
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = newMacroTrigger,
                                onValueChange = { newMacroTrigger = it },
                                label = { Text("Shortcut (;xyz)") },
                                modifier = Modifier.weight(1f),
                                singleLine = true
                            )
                            OutlinedTextField(
                                value = newMacroExpansion,
                                onValueChange = { newMacroExpansion = it },
                                label = { Text("Expanded Text") },
                                modifier = Modifier.weight(1.3f),
                                singleLine = true
                            )
                        }

                        Button(
                            onClick = {
                                if (newMacroTrigger.isNotBlank() && newMacroExpansion.isNotBlank()) {
                                    val trigger = if (newMacroTrigger.startsWith(";")) newMacroTrigger else ";$newMacroTrigger"
                                    MacroEngine.addCustomMacro(context, trigger, newMacroExpansion)
                                    customMacros = MacroEngine.getCustomMacros(context)
                                    newMacroTrigger = ""
                                    newMacroExpansion = ""
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text("Add Custom Macro Shortcut")
                        }
                    }
                }

                // Custom Symbols & Kaomoji Manager Card (with Custom Named Packs support)
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                ) {
                    val activeCatIndex = selectedCustomCatIndex.coerceIn(0, (customCategories.size - 1).coerceAtLeast(0))
                    val activeCat = customCategories.getOrNull(activeCatIndex) ?: customCategories.firstOrNull() ?: SymbolCategory("My Symbols", "★", emptyList(), true)

                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Symbols,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Keyboard Custom Symbols & Kaomoji Packs",
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.titleSmall
                            )
                        }

                        Text(
                            text = "Create your own custom-named packs (e.g. Gaming, Kaomoji, MathX) and add custom symbols to them! Each pack appears as a dedicated tab on your keyboard.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        // --- USER-DEFINED CATEGORY TABS + ADD NEW PACK BUTTON ---
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            customCategories.forEachIndexed { idx, cat ->
                                val isSelected = idx == activeCatIndex
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant)
                                        .border(
                                            1.dp,
                                            if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
                                            RoundedCornerShape(8.dp)
                                        )
                                        .clickable { selectedCustomCatIndex = idx }
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "${cat.icon} ${cat.name}",
                                        fontSize = 12.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                    )
                                    if (customCategories.size > 1) {
                                        Icon(
                                            imageVector = Icons.Default.Clear,
                                            contentDescription = "Delete Pack",
                                            tint = MaterialTheme.colorScheme.error.copy(alpha = 0.7f),
                                            modifier = Modifier
                                                .size(14.dp)
                                                .clickable {
                                                    CustomSymbolsManager.deleteCategory(context, cat.name)
                                                    customCategories = CustomSymbolsManager.getCustomCategories(context)
                                                    selectedCustomCatIndex = 0
                                                }
                                        )
                                    }
                                }
                            }

                            // Add New Pack Pill
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.7f), RoundedCornerShape(8.dp))
                                    .clickable { isAddingNewPack = !isAddingNewPack }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (isAddingNewPack) "✕ Cancel" else "+ New Pack",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        // --- EXPANDABLE ROW TO CREATE A NEW PACK WITH CUSTOM NAME ---
                        if (isAddingNewPack) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = newCategoryName,
                                    onValueChange = { newCategoryName = it },
                                    label = { Text("New Pack Name (e.g. Gaming, MathX)") },
                                    modifier = Modifier.weight(1f),
                                    singleLine = true
                                )
                                Button(
                                    onClick = {
                                        if (newCategoryName.isNotBlank()) {
                                            CustomSymbolsManager.addCategory(context, newCategoryName.trim())
                                            customCategories = CustomSymbolsManager.getCustomCategories(context)
                                            selectedCustomCatIndex = customCategories.size - 1
                                            newCategoryName = ""
                                            isAddingNewPack = false
                                        }
                                    },
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text("Create")
                                }
                            }
                        }

                        // Input field to add custom symbol to the active category
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = newSymbolText,
                                onValueChange = { newSymbolText = it },
                                label = { Text("Add to '${activeCat.name}' (e.g. ★, ⚡, (^^))") },
                                modifier = Modifier.weight(1f),
                                singleLine = true
                            )
                            Button(
                                onClick = {
                                    when (CustomSymbolsManager.addSymbolToCategory(context, activeCat.name, newSymbolText)) {
                                        AddSymbolResult.ADDED -> {
                                            customCategories = CustomSymbolsManager.getCustomCategories(context)
                                            newSymbolText = ""
                                            Toast.makeText(context, "Added to '${activeCat.name}'", Toast.LENGTH_SHORT).show()
                                        }
                                        AddSymbolResult.DUPLICATE -> {
                                            Toast.makeText(context, "Symbol already exists in '${activeCat.name}'", Toast.LENGTH_SHORT).show()
                                        }
                                        AddSymbolResult.EMPTY -> {
                                            Toast.makeText(context, "Enter a symbol first", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                },
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text("Add")
                            }
                        }

                        // Preset quick-add packs (added directly into active pack)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    var added = 0
                                    listOf("★", "☆", "✦", "⚡", "❤", "✓", "✕", "∞").forEach {
                                        if (CustomSymbolsManager.addSymbolToCategory(context, activeCat.name, it) == AddSymbolResult.ADDED) {
                                            added++
                                        }
                                    }
                                    customCategories = CustomSymbolsManager.getCustomCategories(context)
                                    val msg = if (added > 0) "Added $added symbol(s)" else "All symbols already in pack"
                                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                },
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text("+ Stars & Shapes", fontSize = 11.sp)
                            }
                            OutlinedButton(
                                onClick = {
                                    var added = 0
                                    listOf("(•‿•)", "(^^)", "¯\\_(ツ)_/¯", "(◕ᴗ◕✿)", "(｡•̀ᴗ-)✧").forEach {
                                        if (CustomSymbolsManager.addSymbolToCategory(context, activeCat.name, it) == AddSymbolResult.ADDED) {
                                            added++
                                        }
                                    }
                                    customCategories = CustomSymbolsManager.getCustomCategories(context)
                                    val msg = if (added > 0) "Added $added kaomoji" else "All kaomoji already in pack"
                                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                },
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text("+ Kaomoji Pack", fontSize = 11.sp)
                            }
                            OutlinedButton(
                                onClick = {
                                    var added = 0
                                    listOf("±", "≠", "≈", "√", "π", "∫", "∑", "≤", "≥").forEach {
                                        if (CustomSymbolsManager.addSymbolToCategory(context, activeCat.name, it) == AddSymbolResult.ADDED) {
                                            added++
                                        }
                                    }
                                    customCategories = CustomSymbolsManager.getCustomCategories(context)
                                    val msg = if (added > 0) "Added $added math symbol(s)" else "All math symbols already in pack"
                                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                },
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text("+ Math Pack", fontSize = 11.sp)
                            }
                            OutlinedButton(
                                onClick = {
                                    CustomSymbolsManager.resetToDefaults(context)
                                    customCategories = CustomSymbolsManager.getCustomCategories(context)
                                    selectedCustomCatIndex = 0
                                },
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text("Reset Defaults", fontSize = 11.sp)
                            }
                        }

                        // Display chips of existing custom symbols in active pack
                        Text(
                            text = "'${activeCat.name}' Symbols (${activeCat.symbols.size}):",
                            fontWeight = FontWeight.SemiBold,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        // Horizontally scrollable row of active symbols in this pack
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (activeCat.symbols.isEmpty()) {
                                Text(
                                    text = "No symbols in this pack yet. Type one above to add!",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                activeCat.symbols.forEach { sym ->
                                    Row(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(MaterialTheme.colorScheme.surfaceVariant)
                                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp))
                                            .padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = sym,
                                            fontWeight = FontWeight.Medium,
                                            fontSize = 14.sp,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Icon(
                                            imageVector = Icons.Default.Clear,
                                            contentDescription = "Remove",
                                            tint = MaterialTheme.colorScheme.error,
                                            modifier = Modifier
                                                .size(14.dp)
                                                .clickable {
                                                    CustomSymbolsManager.removeSymbolFromCategory(context, activeCat.name, sym)
                                                    customCategories = CustomSymbolsManager.getCustomCategories(context)
                                                }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Privacy, Offline Voice & Translation Policy Card (Glassmorphism)
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Info,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Privacy & Usage Policy",
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        Text(
                            text = "1. Zero Data Collection & Local Storage:\n" +
                                   "Zas key board is engineered with a strict privacy-first architecture. We do not monitor, log, collect, or transmit your keystrokes, personal messages, passwords, credit card numbers, or clipboard data to any external server or third party. All user preferences, custom shortcuts, and symbol packs are stored exclusively on your device inside secure, sandboxed Android storage.\n\n" +
                                   "2. Voice-to-Text & Microphone Permissions:\n" +
                                   "Microphone access is requested solely to enable real-time speech dictation when you tap the mic key. Speech processing is handled through Android's native SpeechRecognizer system service. Audio streams are converted to text dynamically and are never recorded, saved to disk, or transmitted to any private server. If an offline speech language pack is installed on your Android device, voice recognition functions completely offline without any internet connection.\n\n" +
                                   "⚠️ 3. Live Translation & Google Server Transmission Notice:\n" +
                                   "The in-keyboard live translation feature requires an active internet connection to query Google Translate API endpoints. When you submit text in the translation buffer, that specific text is transmitted directly to Google Translation Servers for linguistic processing. Zas key board does not store, log, or associate your translation queries with your device identity. Users must exercise discretion and avoid translating sensitive personal credentials or confidential passwords.\n\n" +
                                   "4. Security & Safety Guidelines:\n" +
                                   "An automated Password Guard prevents sensitive input fields from being logged into temporary clipboard memory. The keyboard is safe for use across command-line environments (Termux), development utilities, and all standard Android applications.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            lineHeight = 18.sp
                        )

                        // Clickable button to view live web Privacy Policy
                        Button(
                            onClick = {
                                val intent = Intent(
                                    Intent.ACTION_VIEW,
                                    Uri.parse("https://iyuji9041-ops.github.io/Zas-key-board/privacy.html")
                                )
                                context.startActivity(intent)
                            },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text("View Official Privacy Policy (Web) ↗", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = "Zas key board • Ultra-fast Compose IME",
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                )
            }
        }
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
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .border(
                width = if (isSelected) 2.dp else 1.dp,
                color = if (isSelected) accentColor else Color.Gray.copy(alpha = 0.3f),
                shape = RoundedCornerShape(10.dp)
            ),
        colors = CardDefaults.cardColors(containerColor = color),
        shape = RoundedCornerShape(10.dp)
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
                textAlign = TextAlign.Center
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
    var triggerCount by remember { mutableStateOf(0) }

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

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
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
                    text = "4-Corner Gesture Tutorial & Compass",
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleSmall
                )
            }

            Text(
                text = "Each key holds 5 actions: Center (tap) and 4 Corners (diagonal swipes). Flick towards any corner to test the quadrant sensor below.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Interactive Practice Key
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
                            .clip(RoundedCornerShape(8.dp))
                            .background(
                                if (activeDirection != null) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant
                                }
                            )
                            .border(
                                width = 1.5.dp,
                                color = if (activeDirection != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                                shape = RoundedCornerShape(8.dp)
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

                // 4-Corner Compass Grid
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

            // Real-time Gesture State Log
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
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
                    text = "Last Typed: '${getCharForDirection(lastTriggeredDirection)}' ($triggerCount times)",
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
            .clip(RoundedCornerShape(6.dp))
            .background(
                if (isHighlight) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
            )
            .border(
                1.dp,
                if (isHighlight) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.2f),
                RoundedCornerShape(6.dp)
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
