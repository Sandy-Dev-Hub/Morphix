package com.morphix.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable

private val MorphixDarkColorScheme = darkColorScheme(
    primary = MorphixColors.Accent,
    onPrimary = MorphixColors.OnAccent,
    primaryContainer = MorphixColors.AccentContainer,
    onPrimaryContainer = MorphixColors.TextPrimary,
    background = MorphixColors.Black,
    onBackground = MorphixColors.TextPrimary,
    surface = MorphixColors.Surface,
    onSurface = MorphixColors.TextPrimary,
    surfaceVariant = MorphixColors.SurfaceElevated,
    onSurfaceVariant = MorphixColors.TextSecondary,
    outline = MorphixColors.SurfaceBorder,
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
    content: @Composable () -> Unit
) {
    CompositionLocalProvider(LocalMorphixSpacing provides MorphixSpacing()) {
        MaterialTheme(
            colorScheme = MorphixDarkColorScheme,
            typography = MorphixTypography,
            shapes = MorphixShapes,
            content = content
        )
    }
}
