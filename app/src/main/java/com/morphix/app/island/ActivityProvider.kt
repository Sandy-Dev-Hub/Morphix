package com.morphix.app.island

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/**
 * Events emitted by an [ActivityProvider] using callbacks or broadcasts (never polling).
 */
sealed interface ProviderEvent {
    data class ActivityUpdated(val activity: IslandActivity) : ProviderEvent
    data class ActivityCleared(val activityId: String? = null) : ProviderEvent
    data class AvailabilityChanged(
        val available: Boolean,
        val reason: String? = null
    ) : ProviderEvent
}

/**
 * Contract for system and extension activity sources
 * (music, battery, notifications, Bluetooth, timers, navigation, assistant, extensions).
 */
interface ActivityProvider {
    val id: String
    val category: ActivityCategory
    val requiredPermission: String?
    val isAvailable: StateFlow<Boolean>
    val events: Flow<ProviderEvent>

    fun start()
    fun stop()
}
