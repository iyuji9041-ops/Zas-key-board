package com.example

import android.view.HapticFeedbackConstants
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Dedicated Custom & Categorized Symbols Picker:
 * - High-speed, offline symbols picker matching Emoji UI architecture
 * - Category Tabs: Custom (user configured in app home screen), Math, Arrows, Currency, Shapes, Quotes, Kaomoji
 * - Continuous Backspace key with tactile haptic repeat
 * - Direct tap to insert symbol or kaomoji string
 */
@Composable
fun CustomSymbolsPicker(
    colors: KeyboardColorScheme,
    panelHeight: Dp,
    onAction: (KeyAction) -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    var selectedCategoryIndex by remember { mutableStateOf(0) } // Default: Custom Symbols
    LaunchedEffect(context) {
        CustomSymbolsManager.refreshFlow(context)
    }
    val flowCategories by CustomSymbolsManager.categoriesFlow.collectAsState()
    val categories = remember(flowCategories) {
        flowCategories.ifEmpty { CustomSymbolsManager.getAllCategories(context) }
    }

    val activeCategory = categories.getOrNull(selectedCategoryIndex) ?: categories.first()
    val activeSymbols = activeCategory.symbols

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(panelHeight)
            .padding(horizontal = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        // --- TOP CATEGORY TABS + CONTINUOUS BACKSPACE ---
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(38.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(colors.keyBackgroundNormal.copy(alpha = 0.6f))
                .padding(horizontal = 2.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Scrollable Category Tabs
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                categories.forEachIndexed { index, cat ->
                    val isSelected = selectedCategoryIndex == index
                    Box(
                        modifier = Modifier
                            .height(32.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (isSelected) colors.keyBackgroundModifierActive else Color.Transparent)
                            .clickable {
                                selectedCategoryIndex = index
                            }
                            .padding(horizontal = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "${cat.icon} ${cat.name}",
                            fontSize = 12.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                            color = if (isSelected) Color.White else colors.textCenterNormal,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }

            // Continuous Backspace Button (Tap or Hold to repeat delete)
            var isBackspacePressed by remember { mutableStateOf(false) }
            Box(
                modifier = Modifier
                    .size(width = 46.dp, height = 34.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(if (isBackspacePressed) colors.keyBackgroundPressed else colors.keyBackgroundNormal)
                    .pointerInput(Unit) {
                        coroutineScope {
                            while (isActive) {
                                awaitPointerEventScope {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    val pointerId = down.id
                                    isBackspacePressed = true
                                    view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                    onAction(KeyAction.Backspace(deleteWord = false))

                                    val repeatJob = launch {
                                        delay(350L)
                                        while (isActive) {
                                            onAction(KeyAction.Backspace(deleteWord = false))
                                            view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                            delay(50L)
                                        }
                                    }

                                    try {
                                        while (true) {
                                            val event = awaitPointerEvent()
                                            val change = event.changes.firstOrNull { it.id == pointerId }
                                            if (change == null || !change.pressed) {
                                                break
                                            }
                                            change.consume()
                                        }
                                    } finally {
                                        repeatJob.cancel()
                                        isBackspacePressed = false
                                    }
                                }
                            }
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "⌫",
                    color = colors.textCenterNormal,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // --- EMPTY STATE FOR CUSTOM CATEGORY OR SYMBOLS GRID ---
        if (activeCategory.isCustom && activeSymbols.isEmpty()) {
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
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "No symbols in \"${activeCategory.name}\" yet!",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.textCenterNormal
                    )
                    Text(
                        text = "Add your custom symbols & kaomoji to this pack in App Settings",
                        fontSize = 12.sp,
                        color = colors.textCornerNormal,
                        textAlign = TextAlign.Center
                    )
                    Button(
                        onClick = { onAction(KeyAction.OpenSettings) },
                        colors = ButtonDefaults.buttonColors(containerColor = colors.keyBackgroundModifierActive),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text("Open Settings to Add", fontSize = 12.sp, color = Color.White)
                    }
                }
            }
        } else {
            // SYMBOLS / KAOMOJI GRID
            val isKaomoji = activeCategory.name == "Kaomoji"
            LazyVerticalGrid(
                columns = if (isKaomoji) GridCells.Adaptive(minSize = 90.dp) else GridCells.Adaptive(minSize = 44.dp),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(colors.keyBackgroundNormal.copy(alpha = 0.3f))
                    .padding(4.dp),
                contentPadding = PaddingValues(2.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items(activeSymbols) { symbol ->
                    Box(
                        modifier = Modifier
                            .height(if (isKaomoji) 38.dp else 42.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(colors.keyBackgroundNormal)
                            .clickable {
                                view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                onAction(KeyAction.InsertText(symbol))
                            }
                            .padding(horizontal = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = symbol,
                            fontSize = if (isKaomoji) 12.sp else if (symbol.length > 2) 13.sp else 18.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textCenterNormal,
                            textAlign = TextAlign.Center,
                            fontFamily = FontFamily.Default
                        )
                    }
                }
            }
        }
    }
}
