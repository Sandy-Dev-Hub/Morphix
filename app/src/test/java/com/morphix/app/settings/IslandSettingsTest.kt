package com.morphix.app.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class IslandSettingsTest {

    @Test
    fun defaultValuesMatchBaselineIslandGeometry() {
        val defaults = IslandSettings.DEFAULT
        assertEquals(0f, defaults.offsetXdp)
        assertEquals(0f, defaults.offsetYdp)
        assertEquals(126f, defaults.widthDp)
        assertEquals(34f, defaults.heightDp)
        assertEquals(17f, defaults.cornerRadiusDp)
        assertFalse(defaults.isWhitePill)
        assertFalse(defaults.hasCompletedOnboarding)
        assertFalse(defaults.isIslandEnabled)
    }

    @Test
    fun clampedConstrainsOutOfBoundsValues() {
        val extreme = IslandSettings(
            offsetXdp = 500f,
            offsetYdp = -200f,
            widthDp = 10f,
            heightDp = 300f,
            cornerRadiusDp = 99f,
            isWhitePill = true
        ).clamped()

        assertEquals(IslandSettings.MAX_OFFSET_X_DP, extreme.offsetXdp)
        assertEquals(IslandSettings.MIN_OFFSET_Y_DP, extreme.offsetYdp)
        assertEquals(IslandSettings.MIN_WIDTH_DP, extreme.widthDp)
        assertEquals(IslandSettings.MAX_HEIGHT_DP, extreme.heightDp)
        assertEquals(IslandSettings.MAX_CORNER_RADIUS_DP, extreme.cornerRadiusDp)
    }
}
