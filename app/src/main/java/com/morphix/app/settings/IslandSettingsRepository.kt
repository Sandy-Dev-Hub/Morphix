package com.morphix.app.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.morphix.app.overlay.AnimationSpeed
import com.morphix.app.ui.theme.IslandAccent
import com.morphix.app.ui.theme.IslandThemeStyle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.islandSettingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "morphix_island_settings"
)

class IslandSettingsRepository(private val context: Context) {

    private val appContext = context.applicationContext

    val settings: Flow<IslandSettings> = appContext.islandSettingsDataStore.data.map { prefs ->
        IslandSettings(
            offsetXdp = prefs[KEY_OFFSET_X] ?: IslandSettings.DEFAULT.offsetXdp,
            offsetYdp = prefs[KEY_OFFSET_Y] ?: IslandSettings.DEFAULT.offsetYdp,
            widthDp = prefs[KEY_WIDTH] ?: IslandSettings.DEFAULT.widthDp,
            heightDp = prefs[KEY_HEIGHT] ?: IslandSettings.DEFAULT.heightDp,
            cornerRadiusDp = prefs[KEY_CORNER_RADIUS] ?: IslandSettings.DEFAULT.cornerRadiusDp,
            isWhitePill = (prefs[KEY_ISLAND_THEME]
                ?.let { name -> IslandThemeStyle.entries.firstOrNull { it.name == name } }
                ?: if (prefs[KEY_IS_WHITE_PILL] == true) IslandThemeStyle.FROST else IslandSettings.DEFAULT.islandTheme) == IslandThemeStyle.FROST,
            islandTheme = prefs[KEY_ISLAND_THEME]
                ?.let { name -> IslandThemeStyle.entries.firstOrNull { it.name == name } }
                ?: if (prefs[KEY_IS_WHITE_PILL] == true) IslandThemeStyle.FROST else IslandSettings.DEFAULT.islandTheme,
            accentColor = prefs[KEY_ACCENT_COLOR]
                ?.let { name -> IslandAccent.entries.firstOrNull { it.name == name } }
                ?: IslandSettings.DEFAULT.accentColor,
            animationPreset = prefs[KEY_ANIMATION_PRESET]
                ?.let { name -> AnimationPreset.entries.firstOrNull { it.name == name } }
                ?: IslandSettings.DEFAULT.animationPreset,
            animationSpeed = prefs[KEY_ANIMATION_SPEED]
                ?.let { name -> AnimationSpeed.entries.firstOrNull { it.name == name } }
                ?: IslandSettings.DEFAULT.animationSpeed,
            motionStiffness = prefs[KEY_MOTION_STIFFNESS]
                ?: IslandSettings.DEFAULT.motionStiffness,
            motionDamping = prefs[KEY_MOTION_DAMPING]
                ?: IslandSettings.DEFAULT.motionDamping,
            hapticsEnabled = prefs[KEY_HAPTICS_ENABLED]
                ?: IslandSettings.DEFAULT.hapticsEnabled,
            musicEnabled = prefs[KEY_MUSIC_ENABLED]
                ?: IslandSettings.DEFAULT.musicEnabled,
            notificationsEnabled = prefs[KEY_NOTIFICATIONS_ENABLED]
                ?: IslandSettings.DEFAULT.notificationsEnabled,
            liveActivitiesEnabled = prefs[KEY_LIVE_ACTIVITIES_ENABLED]
                ?: IslandSettings.DEFAULT.liveActivitiesEnabled,
            systemAlertsEnabled = prefs[KEY_SYSTEM_ALERTS_ENABLED]
                ?: IslandSettings.DEFAULT.systemAlertsEnabled,
            timerEnabled = prefs[KEY_TIMER_ENABLED]
                ?: IslandSettings.DEFAULT.timerEnabled,
            spideyEnabled = prefs[KEY_SPIDEY_ENABLED]
                ?: IslandSettings.DEFAULT.spideyEnabled,
            privacyModeEnabled = prefs[KEY_PRIVACY_MODE_ENABLED]
                ?: IslandSettings.DEFAULT.privacyModeEnabled,
            showIdlePill = prefs[KEY_SHOW_IDLE_PILL]
                ?: IslandSettings.DEFAULT.showIdlePill,
            alertDurationMs = prefs[KEY_ALERT_DURATION_MS]
                ?: IslandSettings.DEFAULT.alertDurationMs,
            blockedNotificationPackages = prefs[KEY_BLOCKED_NOTIFICATION_PACKAGES]
                ?: IslandSettings.DEFAULT.blockedNotificationPackages,
            listedNotificationPackages = prefs[KEY_LISTED_NOTIFICATION_PACKAGES]
                ?: IslandSettings.DEFAULT.listedNotificationPackages,
            hasCompletedOnboarding = prefs[KEY_ONBOARDING_COMPLETED]
                ?: IslandSettings.DEFAULT.hasCompletedOnboarding,
            isIslandEnabled = prefs[KEY_ISLAND_ENABLED]
                ?: IslandSettings.DEFAULT.isIslandEnabled
        ).clamped()
    }

    suspend fun save(settings: IslandSettings) {
        val safe = settings.clamped()
        appContext.islandSettingsDataStore.edit { prefs ->
            prefs[KEY_OFFSET_X] = safe.offsetXdp
            prefs[KEY_OFFSET_Y] = safe.offsetYdp
            prefs[KEY_WIDTH] = safe.widthDp
            prefs[KEY_HEIGHT] = safe.heightDp
            prefs[KEY_CORNER_RADIUS] = safe.cornerRadiusDp
            prefs[KEY_IS_WHITE_PILL] = safe.islandTheme == IslandThemeStyle.FROST
            prefs[KEY_ISLAND_THEME] = safe.islandTheme.name
            prefs[KEY_ACCENT_COLOR] = safe.accentColor.name
            prefs[KEY_ANIMATION_PRESET] = safe.animationPreset.name
            prefs[KEY_ANIMATION_SPEED] = safe.animationSpeed.name
            prefs[KEY_MOTION_STIFFNESS] = safe.motionStiffness
            prefs[KEY_MOTION_DAMPING] = safe.motionDamping
            prefs[KEY_HAPTICS_ENABLED] = safe.hapticsEnabled
            prefs[KEY_MUSIC_ENABLED] = safe.musicEnabled
            prefs[KEY_NOTIFICATIONS_ENABLED] = safe.notificationsEnabled
            prefs[KEY_LIVE_ACTIVITIES_ENABLED] = safe.liveActivitiesEnabled
            prefs[KEY_SYSTEM_ALERTS_ENABLED] = safe.systemAlertsEnabled
            prefs[KEY_TIMER_ENABLED] = safe.timerEnabled
            prefs[KEY_SPIDEY_ENABLED] = safe.spideyEnabled
            prefs[KEY_PRIVACY_MODE_ENABLED] = safe.privacyModeEnabled
            prefs[KEY_SHOW_IDLE_PILL] = safe.showIdlePill
            prefs[KEY_ALERT_DURATION_MS] = safe.alertDurationMs
            prefs[KEY_BLOCKED_NOTIFICATION_PACKAGES] = safe.blockedNotificationPackages
            prefs[KEY_LISTED_NOTIFICATION_PACKAGES] = safe.listedNotificationPackages
            prefs[KEY_ONBOARDING_COMPLETED] = safe.hasCompletedOnboarding
            prefs[KEY_ISLAND_ENABLED] = safe.isIslandEnabled
        }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        appContext.islandSettingsDataStore.edit { prefs ->
            prefs[KEY_ONBOARDING_COMPLETED] = completed
        }
    }

    suspend fun setIslandEnabled(enabled: Boolean) {
        appContext.islandSettingsDataStore.edit { prefs ->
            prefs[KEY_ISLAND_ENABLED] = enabled
        }
    }

    suspend fun reset() {
        appContext.islandSettingsDataStore.edit { prefs ->
            val onboarded = prefs[KEY_ONBOARDING_COMPLETED] ?: false
            val defaults = IslandSettings.DEFAULT.copy(hasCompletedOnboarding = onboarded)
            prefs[KEY_OFFSET_X] = defaults.offsetXdp
            prefs[KEY_OFFSET_Y] = defaults.offsetYdp
            prefs[KEY_WIDTH] = defaults.widthDp
            prefs[KEY_HEIGHT] = defaults.heightDp
            prefs[KEY_CORNER_RADIUS] = defaults.cornerRadiusDp
            prefs[KEY_IS_WHITE_PILL] = defaults.isWhitePill
            prefs[KEY_ISLAND_THEME] = defaults.islandTheme.name
            prefs[KEY_ACCENT_COLOR] = defaults.accentColor.name
            prefs[KEY_ANIMATION_PRESET] = defaults.animationPreset.name
            prefs[KEY_ANIMATION_SPEED] = defaults.animationSpeed.name
            prefs[KEY_MOTION_STIFFNESS] = defaults.motionStiffness
            prefs[KEY_MOTION_DAMPING] = defaults.motionDamping
            prefs[KEY_HAPTICS_ENABLED] = defaults.hapticsEnabled
            prefs[KEY_MUSIC_ENABLED] = defaults.musicEnabled
            prefs[KEY_NOTIFICATIONS_ENABLED] = defaults.notificationsEnabled
            prefs[KEY_LIVE_ACTIVITIES_ENABLED] = defaults.liveActivitiesEnabled
            prefs[KEY_SYSTEM_ALERTS_ENABLED] = defaults.systemAlertsEnabled
            prefs[KEY_TIMER_ENABLED] = defaults.timerEnabled
            prefs[KEY_SPIDEY_ENABLED] = defaults.spideyEnabled
            prefs[KEY_PRIVACY_MODE_ENABLED] = defaults.privacyModeEnabled
            prefs[KEY_SHOW_IDLE_PILL] = defaults.showIdlePill
            prefs[KEY_ALERT_DURATION_MS] = defaults.alertDurationMs
            prefs[KEY_BLOCKED_NOTIFICATION_PACKAGES] = defaults.blockedNotificationPackages
            prefs[KEY_LISTED_NOTIFICATION_PACKAGES] = defaults.listedNotificationPackages
            prefs[KEY_ONBOARDING_COMPLETED] = defaults.hasCompletedOnboarding
        }
    }

    private companion object {
        val KEY_OFFSET_X = floatPreferencesKey("offset_x_dp")
        val KEY_OFFSET_Y = floatPreferencesKey("offset_y_dp")
        val KEY_WIDTH = floatPreferencesKey("width_dp")
        val KEY_HEIGHT = floatPreferencesKey("height_dp")
        val KEY_CORNER_RADIUS = floatPreferencesKey("corner_radius_dp")
        val KEY_IS_WHITE_PILL = booleanPreferencesKey("is_white_pill")
        val KEY_ISLAND_THEME = stringPreferencesKey("island_theme")
        val KEY_ACCENT_COLOR = stringPreferencesKey("accent_color")
        val KEY_ANIMATION_PRESET = stringPreferencesKey("animation_preset")
        val KEY_ANIMATION_SPEED = stringPreferencesKey("animation_speed")
        val KEY_MOTION_STIFFNESS = floatPreferencesKey("motion_stiffness")
        val KEY_MOTION_DAMPING = floatPreferencesKey("motion_damping")
        val KEY_HAPTICS_ENABLED = booleanPreferencesKey("haptics_enabled")
        val KEY_MUSIC_ENABLED = booleanPreferencesKey("music_enabled")
        val KEY_NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        val KEY_LIVE_ACTIVITIES_ENABLED = booleanPreferencesKey("live_activities_enabled")
        val KEY_SYSTEM_ALERTS_ENABLED = booleanPreferencesKey("system_alerts_enabled")
        val KEY_TIMER_ENABLED = booleanPreferencesKey("timer_enabled")
        val KEY_SPIDEY_ENABLED = booleanPreferencesKey("spidey_enabled")
        val KEY_PRIVACY_MODE_ENABLED = booleanPreferencesKey("privacy_mode_enabled")
        val KEY_SHOW_IDLE_PILL = booleanPreferencesKey("show_idle_pill")
        val KEY_ALERT_DURATION_MS = intPreferencesKey("alert_duration_ms")
        val KEY_BLOCKED_NOTIFICATION_PACKAGES = stringSetPreferencesKey("blocked_notification_packages")
        val KEY_LISTED_NOTIFICATION_PACKAGES = stringSetPreferencesKey("listed_notification_packages")
        val KEY_ONBOARDING_COMPLETED = booleanPreferencesKey("has_completed_onboarding")
        val KEY_ISLAND_ENABLED = booleanPreferencesKey("is_island_enabled")
    }
}
