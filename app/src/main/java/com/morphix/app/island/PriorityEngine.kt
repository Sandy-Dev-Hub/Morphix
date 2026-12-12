package com.morphix.app.island

/**
 * Result of resolving simultaneous activities for display in the island.
 *
 * @property ordered all active activities sorted from highest to lowest priority.
 * @property primary the activity that owns the main island pill/card, or null when idle.
 * @property secondary the next ongoing activity shown as a compact side bubble, or null.
 */
data class PriorityResolution(
    val ordered: List<IslandActivity>,
    val primary: IslandActivity?,
    val secondary: IslandActivity?
)

/**
 * Pure-Kotlin priority engine for simultaneous island activities.
 *
 * Resolution rules (evaluated in order):
 * 1. Actionable override: activities with priority >= [IslandPriority.ACTIONABLE] (90)
 *    always take focus, even if another card is currently expanded.
 * 2. Expanded-card protection: if the user currently has a card expanded and it is still
 *    active, non-actionable updates do not steal focus away from it.
 * 3. Transient interruption: a transient alert (e.g. notification, charging, ringer change)
 *    takes focus ahead of ongoing sessions until it expires or is dismissed.
 * 4. User focus pinning: if the user cycled/selected an ongoing activity ([pinnedId]),
 *    it keeps focus over other ongoing sessions while still active.
 * 5. Highest priority default: otherwise the top-ranked activity takes focus.
 *
 * Equal-priority ties are broken deterministically by [sequenceById] (most recent first),
 * then by [IslandActivity.id] ascending.
 */
object PriorityEngine {

    fun order(
        activities: Collection<IslandActivity>,
        sequenceById: Map<String, Long> = emptyMap()
    ): List<IslandActivity> = activities.sortedWith(
        compareByDescending<IslandActivity> { it.priority }
            .thenByDescending { sequenceById[it.id] ?: 0L }
            .thenBy { it.id }
    )

    fun resolve(
        activities: Collection<IslandActivity>,
        currentState: IslandState,
        pinnedId: String?,
        sequenceById: Map<String, Long> = emptyMap()
    ): PriorityResolution {
        val ordered = order(activities, sequenceById)
        val byId = ordered.associateBy { it.id }

        val top = ordered.firstOrNull()
        val primary = when {
            top == null -> null
            top.priority >= IslandPriority.ACTIONABLE -> top
            currentState is IslandState.Expanded && byId.containsKey(currentState.activity.id) ->
                byId.getValue(currentState.activity.id)
            top.isTransient -> top
            pinnedId != null && byId.containsKey(pinnedId) -> byId.getValue(pinnedId)
            else -> top
        }

        val secondary = ordered.firstOrNull { it.id != primary?.id && !it.isTransient }
        return PriorityResolution(
            ordered = ordered,
            primary = primary,
            secondary = secondary
        )
    }
}
