package com.example.ui.theme

import android.app.Activity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private val AmoledDarkColors = darkColorScheme(
    primary = CursorPrimary,
    onPrimary = CursorOnPrimary,
    primaryContainer = CursorPrimaryContainer,
    onPrimaryContainer = CursorOnPrimaryContainer,
    secondary = CursorSecondary,
    onSecondary = CursorOnSecondary,
    secondaryContainer = CursorSecondaryContainer,
    onSecondaryContainer = CursorOnSecondaryContainer,
    tertiary = CursorTertiary,
    onTertiary = CursorOnTertiary,
    tertiaryContainer = CursorTertiaryContainer,
    onTertiaryContainer = CursorOnTertiaryContainer,
    background = CursorBackground,
    onBackground = CursorOnBackground,
    surface = CursorSurface,
    onSurface = CursorOnSurface,
    surfaceVariant = CursorSurfaceVariant,
    onSurfaceVariant = CursorOnSurfaceVariant,
    surfaceContainerLowest = CursorSurfaceContainerLowest,
    surfaceContainerLow = CursorSurfaceContainerLow,
    surfaceContainer = CursorSurfaceContainer,
    surfaceContainerHigh = CursorSurfaceContainerHigh,
    surfaceContainerHighest = CursorSurfaceContainerHighest,
    outline = CursorOutline,
    outlineVariant = CursorOutlineVariant,
    error = CursorError,
    onError = CursorOnError
)

@Composable
fun MyApplicationTheme(
    content: @Composable () -> Unit
) {
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = false
                isAppearanceLightNavigationBars = false
            }
        }
    }

    MaterialTheme(
        colorScheme = AmoledDarkColors,
        typography = Typography,
        content = content
    )
}
