package com.morphix.app.settings

import com.morphix.app.overlay.AnimationSpeed
import com.morphix.app.overlay.IslandMotionConfig
import com.morphix.app.ui.theme.IslandAccent
import com.morphix.app.ui.theme.IslandThemeStyle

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
    val islandTheme: IslandThemeStyle = IslandThemeStyle.AMOLED,
    val accentColor: IslandAccent = IslandAccent.BLUE,
    val animationPreset: AnimationPreset = AnimationPreset.BALANCED,
    val animationSpeed: AnimationSpeed = AnimationSpeed.NORMAL,
    val motionStiffness: Float = IslandMotionConfig.fromPreset(AnimationPreset.BALANCED).stiffness,
    val motionDamping: Float = IslandMotionConfig.fromPreset(AnimationPreset.BALANCED).dampingRatio,
    val hapticsEnabled: Boolean = true,
    val musicEnabled: Boolean = false,
    val notificationsEnabled: Boolean = false,
    val liveActivitiesEnabled: Boolean = false,
    val systemAlertsEnabled: Boolean = true,
    val timerEnabled: Boolean = true,
    val spideyEnabled: Boolean = false,
    val privacyModeEnabled: Boolean = false,
    val showIdlePill: Boolean = false,
    val alertDurationMs: Int = DEFAULT_ALERT_DURATION_MS,
    val blockedNotificationPackages: Set<String> = emptySet(),
    /** Apps the user added to the filter list. Listing an app does not block it. */
    val listedNotificationPackages: Set<String> = emptySet(),
    val hasCompletedOnboarding: Boolean = false,
    val isIslandEnabled: Boolean = false
) {
    fun clamped(): IslandSettings = copy(
        offsetXdp = offsetXdp.coerceIn(MIN_OFFSET_X_DP, MAX_OFFSET_X_DP),
        offsetYdp = offsetYdp.coerceIn(MIN_OFFSET_Y_DP, MAX_OFFSET_Y_DP),
        widthDp = widthDp.coerceIn(MIN_WIDTH_DP, MAX_WIDTH_DP),
        heightDp = heightDp.coerceIn(MIN_HEIGHT_DP, MAX_HEIGHT_DP),
        cornerRadiusDp = cornerRadiusDp.coerceIn(MIN_CORNER_RADIUS_DP, MAX_CORNER_RADIUS_DP),
        motionStiffness = motionStiffness.coerceIn(
            IslandMotionConfig.MIN_STIFFNESS,
            IslandMotionConfig.MAX_STIFFNESS
        ),
        motionDamping = motionDamping.coerceIn(
            IslandMotionConfig.MIN_DAMPING_RATIO,
            IslandMotionConfig.MAX_DAMPING_RATIO
        ),
        alertDurationMs = alertDurationMs.coerceIn(MIN_ALERT_DURATION_MS, MAX_ALERT_DURATION_MS)
    )

    fun motionConfig(reducedMotion: Boolean = false): IslandMotionConfig =
        IslandMotionConfig(stiffness = motionStiffness, dampingRatio = motionDamping)
            .clamped()
            .withSpeed(animationSpeed, reducedMotion = reducedMotion)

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
        const val MIN_ALERT_DURATION_MS = 1_500
        const val MAX_ALERT_DURATION_MS = 6_000
        const val DEFAULT_ALERT_DURATION_MS = 2_500

        val DEFAULT = IslandSettings()
    }
}
