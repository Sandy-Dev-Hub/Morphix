package com.morphix.app.island

/**
 * Visual and behavioural states of the Morphix island.
 */
sealed interface IslandState {
    data object Hidden : IslandState
    data object Idle : IslandState
    data class Compact(val activity: IslandActivity) : IslandState
    data class Expanded(val activity: IslandActivity) : IslandState
    data class Transitioning(
        val from: IslandState,
        val to: IslandState
    ) : IslandState
}
