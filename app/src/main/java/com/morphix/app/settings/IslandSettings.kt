package com.morphix.app.settings

enum class AnimationPreset(val label: String) {
    SNAPPY("Snappy"),
    BALANCED("Balanced"),
    GENTLE("Gentle")
}

/**
 * User-configurable geometry, appearance, and motion settings for the Morphix island.
 */
data class IslandSettings(
    val offsetXdp: Float = 0f,
    val offsetYdp: Float = 0f,
    val widthDp: Float = 126f,
    val heightDp: Float = 34f,
    val cornerRadiusDp: Float = 17f,
    val isWhitePill: Boolean = false,
    val animationPreset: AnimationPreset = AnimationPreset.BALANCED,
    val hasCompletedOnboarding: Boolean = false,
    val isIslandEnabled: Boolean = false
) {
    fun clamped(): IslandSettings = copy(
        offsetXdp = offsetXdp.coerceIn(MIN_OFFSET_X_DP, MAX_OFFSET_X_DP),
        offsetYdp = offsetYdp.coerceIn(MIN_OFFSET_Y_DP, MAX_OFFSET_Y_DP),
        widthDp = widthDp.coerceIn(MIN_WIDTH_DP, MAX_WIDTH_DP),
        heightDp = heightDp.coerceIn(MIN_HEIGHT_DP, MAX_HEIGHT_DP),
        cornerRadiusDp = cornerRadiusDp.coerceIn(MIN_CORNER_RADIUS_DP, MAX_CORNER_RADIUS_DP)
    )

    companion object {
        const val MIN_OFFSET_X_DP = -80f
        const val MAX_OFFSET_X_DP = 80f
        const val MIN_OFFSET_Y_DP = -20f
        const val MAX_OFFSET_Y_DP = 60f
        const val MIN_WIDTH_DP = 80f
        const val MAX_WIDTH_DP = 220f
        const val MIN_HEIGHT_DP = 24f
        const val MAX_HEIGHT_DP = 56f
        const val MIN_CORNER_RADIUS_DP = 4f
        const val MAX_CORNER_RADIUS_DP = 28f

        val DEFAULT = IslandSettings()
    }
}
