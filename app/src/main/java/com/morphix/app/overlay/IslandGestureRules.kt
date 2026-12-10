package com.morphix.app.overlay

import kotlin.math.abs

enum class SwipeDirection {
    LEFT,
    RIGHT,
    UP,
    DOWN
}

sealed interface IslandSwipeOutcome {
    data object None : IslandSwipeOutcome
    data object Expand : IslandSwipeOutcome
    data object Collapse : IslandSwipeOutcome
    data object Dismiss : IslandSwipeOutcome
    data class SwitchActivity(val delta: Int) : IslandSwipeOutcome
}

/**
 * Pure-Kotlin gesture rules for swipe-to-dismiss, swipe-to-expand/collapse,
 * and swipe-to-switch-activity on the Morphix island.
 */
object IslandGestureRules {

    const val DEFAULT_THRESHOLD_DP = 28f

    fun evaluateSwipe(
        totalDragXPx: Float,
        totalDragYPx: Float,
        thresholdPx: Float,
        isExpanded: Boolean,
        activityCount: Int,
        canDismiss: Boolean = true
    ): IslandSwipeOutcome {
        val safeThreshold = thresholdPx.coerceAtLeast(1f)
        val absX = abs(totalDragXPx)
        val absY = abs(totalDragYPx)

        if (absX < safeThreshold && absY < safeThreshold) {
            return IslandSwipeOutcome.None
        }

        val direction = if (absX > absY) {
            if (totalDragXPx < 0f) SwipeDirection.LEFT else SwipeDirection.RIGHT
        } else {
            if (totalDragYPx < 0f) SwipeDirection.UP else SwipeDirection.DOWN
        }

        return when (direction) {
            SwipeDirection.UP -> when {
                isExpanded -> IslandSwipeOutcome.Collapse
                canDismiss && activityCount > 0 -> IslandSwipeOutcome.Dismiss
                else -> IslandSwipeOutcome.None
            }

            SwipeDirection.DOWN -> if (!isExpanded) {
                IslandSwipeOutcome.Expand
            } else {
                IslandSwipeOutcome.None
            }

            SwipeDirection.LEFT -> when {
                activityCount > 1 -> IslandSwipeOutcome.SwitchActivity(delta = 1)
                canDismiss && activityCount == 1 -> IslandSwipeOutcome.Dismiss
                else -> IslandSwipeOutcome.None
            }

            SwipeDirection.RIGHT -> when {
                activityCount > 1 -> IslandSwipeOutcome.SwitchActivity(delta = -1)
                canDismiss && activityCount == 1 -> IslandSwipeOutcome.Dismiss
                else -> IslandSwipeOutcome.None
            }
        }
    }

    fun resolveActivityIndex(currentIndex: Int, delta: Int, count: Int): Int {
        if (count <= 0) return 0
        return (currentIndex + delta).mod(count)
    }
}
