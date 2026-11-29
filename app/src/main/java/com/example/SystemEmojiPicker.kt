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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
 * Built-in Native System Emoji Picker (Zero Google Emoji Library):
 * - Uses phone's built-in Android System Emoji font for 0ms lag
 * - 8 Rich Categories: Recent, Smileys, Gestures, Hearts, Animals, Food, Objects, Flags
 * - Continuous Backspace key with tactile haptic repeat
 * - Persists recently picked emojis in SharedPreferences
 */
@Composable
fun SystemEmojiPicker(
    colors: KeyboardColorScheme,
    panelHeight: Dp,
    onAction: (KeyAction) -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    var selectedCategoryIndex by remember { mutableStateOf(1) } // Default: Smileys
    val categories = remember { EmojiData.getAllCategories(context) }
    var recentList by remember { mutableStateOf(EmojiData.getRecentEmojis(context)) }

    val activeEmojis = if (selectedCategoryIndex == 0) {
        recentList
    } else {
        categories[selectedCategoryIndex].emojis
    }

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
            // Scrollable Category Icons
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                categories.forEachIndexed { index, cat ->
                    val isSelected = selectedCategoryIndex == index
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (isSelected) colors.keyBackgroundModifierActive else Color.Transparent)
                            .clickable { selectedCategoryIndex = index },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = cat.icon,
                            fontSize = 17.sp,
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

        // --- EMOJI GRID (Native System Font) ---
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 42.dp),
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
            items(activeEmojis) { emoji ->
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(colors.keyBackgroundNormal)
                        .clickable {
                            onAction(KeyAction.InsertText(emoji))
                            EmojiData.addRecentEmoji(context, emoji)
                            recentList = EmojiData.getRecentEmojis(context)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = emoji,
                        fontSize = 24.sp,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}
