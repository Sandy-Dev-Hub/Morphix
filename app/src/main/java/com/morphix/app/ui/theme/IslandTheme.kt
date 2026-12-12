package com.morphix.app.ui.theme

import androidx.compose.ui.graphics.Color
import kotlin.math.pow

/**
 * Visual surface themes for the Morphix island and expanded card.
 */
enum class IslandThemeStyle(
    val label: String,
    val isLight: Boolean,
    val containerHex: Long,
    val contentHex: Long,
    val secondaryHex: Long,
    val borderHex: Long,
    val actionSurfaceHex: Long
) {
    AMOLED(
        label = "AMOLED",
        isLight = false,
        containerHex = 0xFF000000,
        contentHex = 0xFFF5F5F7,
        secondaryHex = 0xFFA1A1AA,
        borderHex = 0xFF26262C,
        actionSurfaceHex = 0xFF16161A
    ),
    OBSIDIAN(
        label = "Obsidian",
        isLight = false,
        containerHex = 0xFF12141A,
        contentHex = 0xFFF5F5F7,
        secondaryHex = 0xFF9CA3AF,
        borderHex = 0xFF2C3240,
        actionSurfaceHex = 0xFF1E222C
    ),
    FROST(
        label = "Light Frost",
        isLight = true,
        containerHex = 0xFFFFFFFF,
        contentHex = 0xFF111113,
        secondaryHex = 0xFF52525B,
        borderHex = 0xFFD4D4D8,
        actionSurfaceHex = 0xFFE4E4E7
    );

    val containerColor: Color get() = Color(containerHex)
    val contentColor: Color get() = Color(contentHex)
    val secondaryColor: Color get() = Color(secondaryHex)
    val borderColor: Color get() = Color(borderHex)
    val actionSurfaceColor: Color get() = Color(actionSurfaceHex)
}

/**
 * Curated accent colours with surface-aware variants so contrast stays readable
 * on both dark (AMOLED / Obsidian) and light (Light Frost) island themes.
 */
enum class IslandAccent(
    val label: String,
    val darkSurfaceHex: Long,
    val lightSurfaceHex: Long,
    val containerHex: Long,
    val onAccentHex: Long
) {
    BLUE(
        label = "Blue",
        darkSurfaceHex = 0xFF5E9CFF,
        lightSurfaceHex = 0xFF1D4ED8,
        containerHex = 0xFF16243D,
        onAccentHex = 0xFF000B1F
    ),
    EMERALD(
        label = "Emerald",
        darkSurfaceHex = 0xFF34D399,
        lightSurfaceHex = 0xFF047857,
        containerHex = 0xFF0F2D22,
        onAccentHex = 0xFF001A10
    ),
    VIOLET(
        label = "Violet",
        darkSurfaceHex = 0xFFA78BFA,
        lightSurfaceHex = 0xFF6D28D9,
        containerHex = 0xFF23193D,
        onAccentHex = 0xFF100526
    ),
    AMBER(
        label = "Amber",
        darkSurfaceHex = 0xFFFBBF24,
        lightSurfaceHex = 0xFFB45309,
        containerHex = 0xFF36250B,
        onAccentHex = 0xFF1F1200
    ),
    ROSE(
        label = "Rose",
        darkSurfaceHex = 0xFFFB7185,
        lightSurfaceHex = 0xFFBE123C,
        containerHex = 0xFF3B131D,
        onAccentHex = 0xFF210008
    ),
    CYAN(
        label = "Cyan",
        darkSurfaceHex = 0xFF22D3EE,
        lightSurfaceHex = 0xFF0E7490,
        containerHex = 0xFF0D2B33,
        onAccentHex = 0xFF00171C
    );

    fun colorFor(theme: IslandThemeStyle): Color =
        Color(if (theme.isLight) lightSurfaceHex else darkSurfaceHex)

    fun hexFor(theme: IslandThemeStyle): Long =
        if (theme.isLight) lightSurfaceHex else darkSurfaceHex

    val darkSurfaceColor: Color get() = Color(darkSurfaceHex)
    val containerColor: Color get() = Color(containerHex)
    val onAccentColor: Color get() = Color(onAccentHex)
}

/**
 * Pure-Kotlin WCAG 2.1 relative luminance and contrast ratio calculations.
 */
object ContrastUtils {
    fun relativeLuminance(argb: Long): Double {
        val r = ((argb shr 16) and 0xFF) / 255.0
        val g = ((argb shr 8) and 0xFF) / 255.0
        val b = (argb and 0xFF) / 255.0
        return 0.2126 * linearize(r) + 0.7152 * linearize(g) + 0.0722 * linearize(b)
    }

    fun contrastRatio(foregroundArgb: Long, backgroundArgb: Long): Double {
        val l1 = relativeLuminance(foregroundArgb)
        val l2 = relativeLuminance(backgroundArgb)
        val lighter = maxOf(l1, l2)
        val darker = minOf(l1, l2)
        return (lighter + 0.05) / (darker + 0.05)
    }

    private fun linearize(channel: Double): Double =
        if (channel <= 0.03928) channel / 12.92 else ((channel + 0.055) / 1.055).pow(2.4)
}
