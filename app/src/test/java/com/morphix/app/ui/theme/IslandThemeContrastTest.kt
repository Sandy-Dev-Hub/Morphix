package com.morphix.app.ui.theme

import org.junit.Assert.assertTrue
import org.junit.Test

class IslandThemeContrastTest {

    @Test
    fun allThemesMaintainReadableTextContrast() {
        IslandThemeStyle.entries.forEach { theme ->
            val primaryRatio = ContrastUtils.contrastRatio(theme.contentHex, theme.containerHex)
            val secondaryRatio = ContrastUtils.contrastRatio(theme.secondaryHex, theme.containerHex)
            assertTrue(
                "Primary text contrast too low for ${theme.name}: $primaryRatio",
                primaryRatio >= 4.5
            )
            assertTrue(
                "Secondary text contrast too low for ${theme.name}: $secondaryRatio",
                secondaryRatio >= 4.5
            )
        }
    }

    @Test
    fun allThemeAndAccentPairsMaintainReadableContrast() {
        IslandThemeStyle.entries.forEach { theme ->
            IslandAccent.entries.forEach { accent ->
                val accentHex = accent.hexFor(theme)
                val ratio = ContrastUtils.contrastRatio(accentHex, theme.containerHex)
                assertTrue(
                    "Accent ${accent.name} contrast too low on ${theme.name}: $ratio",
                    ratio >= 4.5
                )
            }
        }
    }

    @Test
    fun allAccentsMaintainReadableButtonLabelContrast() {
        IslandAccent.entries.forEach { accent ->
            val ratio = ContrastUtils.contrastRatio(accent.onAccentHex, accent.darkSurfaceHex)
            assertTrue(
                "onPrimary contrast too low for ${accent.name}: $ratio",
                ratio >= 4.5
            )
        }
    }
}
