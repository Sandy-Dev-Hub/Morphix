package com.morphix.app.overlay

import org.junit.Assert.assertEquals
import org.junit.Test

class IslandGestureRulesTest {

    private val threshold = 80f

    @Test
    fun dragBelowThresholdReturnsNone() {
        val outcome = IslandGestureRules.evaluateSwipe(
            totalDragXPx = 30f,
            totalDragYPx = -20f,
            thresholdPx = threshold,
            isExpanded = false,
            activityCount = 2
        )
        assertEquals(IslandSwipeOutcome.None, outcome)
    }

    @Test
    fun swipeUpCollapsesWhenExpandedAndDismissesWhenCompact() {
        val collapse = IslandGestureRules.evaluateSwipe(
            totalDragXPx = 5f,
            totalDragYPx = -120f,
            thresholdPx = threshold,
            isExpanded = true,
            activityCount = 1
        )
        assertEquals(IslandSwipeOutcome.Collapse, collapse)

        val dismiss = IslandGestureRules.evaluateSwipe(
            totalDragXPx = 5f,
            totalDragYPx = -120f,
            thresholdPx = threshold,
            isExpanded = false,
            activityCount = 1
        )
        assertEquals(IslandSwipeOutcome.Dismiss, dismiss)
    }

    @Test
    fun swipeDownExpandsWhenCompact() {
        val expand = IslandGestureRules.evaluateSwipe(
            totalDragXPx = 0f,
            totalDragYPx = 120f,
            thresholdPx = threshold,
            isExpanded = false,
            activityCount = 1
        )
        assertEquals(IslandSwipeOutcome.Expand, expand)

        val alreadyExpanded = IslandGestureRules.evaluateSwipe(
            totalDragXPx = 0f,
            totalDragYPx = 120f,
            thresholdPx = threshold,
            isExpanded = true,
            activityCount = 1
        )
        assertEquals(IslandSwipeOutcome.None, alreadyExpanded)
    }

    @Test
    fun horizontalSwipeDismissesSingleActivityOrSwitchesMultiple() {
        val singleLeft = IslandGestureRules.evaluateSwipe(
            totalDragXPx = -120f,
            totalDragYPx = 10f,
            thresholdPx = threshold,
            isExpanded = false,
            activityCount = 1,
            canDismiss = true
        )
        assertEquals(IslandSwipeOutcome.Dismiss, singleLeft)

        val singleNotDismissible = IslandGestureRules.evaluateSwipe(
            totalDragXPx = -120f,
            totalDragYPx = 10f,
            thresholdPx = threshold,
            isExpanded = false,
            activityCount = 1,
            canDismiss = false
        )
        assertEquals(IslandSwipeOutcome.None, singleNotDismissible)

        val multiLeft = IslandGestureRules.evaluateSwipe(
            totalDragXPx = -120f,
            totalDragYPx = 10f,
            thresholdPx = threshold,
            isExpanded = false,
            activityCount = 3
        )
        assertEquals(IslandSwipeOutcome.SwitchActivity(1), multiLeft)

        val multiRight = IslandGestureRules.evaluateSwipe(
            totalDragXPx = 120f,
            totalDragYPx = 10f,
            thresholdPx = threshold,
            isExpanded = false,
            activityCount = 3
        )
        assertEquals(IslandSwipeOutcome.SwitchActivity(-1), multiRight)
    }

    @Test
    fun resolveActivityIndexWrapsAroundCleanly() {
        assertEquals(0, IslandGestureRules.resolveActivityIndex(2, 1, 3))
        assertEquals(2, IslandGestureRules.resolveActivityIndex(0, -1, 3))
        assertEquals(1, IslandGestureRules.resolveActivityIndex(0, 1, 3))
        assertEquals(0, IslandGestureRules.resolveActivityIndex(0, 1, 0))
    }
}
