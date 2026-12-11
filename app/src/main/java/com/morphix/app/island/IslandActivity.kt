package com.morphix.app.island

/**
 * Supported activity domains for Morphix.
 */
enum class ActivityCategory {
    MUSIC,
    BATTERY,
    NOTIFICATION,
    BLUETOOTH,
    TIMER,
    NAVIGATION,
    ASSISTANT,
    EXTENSION
}

/**
 * Lightweight representation of a live activity shown inside the island.
 */
data class IslandActivity(
    val id: String,
    val category: ActivityCategory,
    val title: String,
    val subtitle: String? = null,
    val compactBadge: String? = null,
    val priority: Int = 0
)
