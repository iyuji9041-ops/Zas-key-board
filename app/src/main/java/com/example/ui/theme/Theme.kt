package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

/**
 * Modern Glassmorphism Material Theme for Zas key board.
 * Clean, translucent frosted glass cards with vibrant Electric Cyan accents and zero red.
 */
val GlassmorphismDarkColorScheme = darkColorScheme(
    primary = GlassPrimary,
    onPrimary = GlassOnPrimary,
    primaryContainer = GlassPrimaryContainer,
    onPrimaryContainer = GlassOnPrimaryContainer,
    secondary = GlassSecondary,
    onSecondary = GlassBackground,
    secondaryContainer = GlassSecondaryContainer,
    onSecondaryContainer = GlassSecondary,
    background = GlassBackground,
    onBackground = GlassOnBackground,
    surface = GlassSurfaceCard,
    onSurface = GlassOnSurface,
    surfaceVariant = GlassSurfaceVariant,
    onSurfaceVariant = GlassOnSurfaceVariant,
    outline = GlassOutline,
    outlineVariant = GlassOutlineVariant,
    error = GlassWarning
)

@Composable
fun MyApplicationTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = GlassmorphismDarkColorScheme,
        typography = Typography,
        content = content
    )
}
