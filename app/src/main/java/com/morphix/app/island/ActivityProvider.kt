package com.morphix.app.island

import kotlinx.coroutines.flow.StateFlow

/**
 * Minimal provider contract for system and extension activity sources
 * (music, battery, notifications, Bluetooth, timers, navigation, assistant, extensions).
 *
 * Lifecycle methods (start/stop), required permissions, and availability checks
 * will be finalized in Phase 3.
 */
interface ActivityProvider {
    val category: ActivityCategory
    val activity: StateFlow<IslandActivity?>
}
