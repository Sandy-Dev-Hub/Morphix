package com.morphix.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable

private fun morphixDarkColorScheme(accent: IslandAccent) = darkColorScheme(
    primary = accent.darkSurfaceColor,
    onPrimary = accent.onAccentColor,
    primaryContainer = accent.containerColor,
    onPrimaryContainer = AppPalette.Cream,
    background = AppPalette.Background,
    onBackground = AppPalette.Cream,
    surface = AppPalette.Card,
    onSurface = AppPalette.Cream,
    surfaceVariant = AppPalette.Card,
    onSurfaceVariant = AppPalette.CreamMuted,
    outline = AppPalette.Outline,
    error = MorphixColors.Negative,
    onError = MorphixColors.Black
)

object MorphixThemeTokens {
    val spacing: MorphixSpacing
        @Composable
        @ReadOnlyComposable
        get() = LocalMorphixSpacing.current
}

@Composable
fun MorphixTheme(
    accent: IslandAccent = IslandAccent.BLUE,
    content: @Composable () -> Unit
) {
    CompositionLocalProvider(LocalMorphixSpacing provides MorphixSpacing()) {
        MaterialTheme(
            colorScheme = morphixDarkColorScheme(accent),
            typography = MorphixTypography,
            shapes = MorphixShapes,
            content = content
        )
    }
}
