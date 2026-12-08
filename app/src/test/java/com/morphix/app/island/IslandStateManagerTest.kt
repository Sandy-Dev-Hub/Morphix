package com.morphix.app.island

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class IslandStateManagerTest {

    private val musicActivity = IslandActivity(
        id = "music-1",
        category = ActivityCategory.MUSIC,
        title = "Radhimaa",
        subtitle = "Think Indie",
        priority = 10
    )

    private val timerActivity = IslandActivity(
        id = "timer-1",
        category = ActivityCategory.TIMER,
        title = "04:30",
        subtitle = "Tea timer",
        priority = 20
    )

    @Test
    fun initialStateIsHidden() {
        val manager = IslandStateManager()
        assertEquals(IslandState.Hidden, manager.state.value)
    }

    @Test
    fun allEightActivityCategoriesExist() {
        assertEquals(8, ActivityCategory.entries.size)
    }

    @Test
    fun allowedLifecycleTransitionsSucceed() {
        val manager = IslandStateManager()

        assertTrue(manager.show() is TransitionResult.Allowed)
        assertEquals(IslandState.Idle, manager.state.value)

        assertTrue(manager.presentActivity(musicActivity) is TransitionResult.Allowed)
        assertEquals(IslandState.Compact(musicActivity), manager.state.value)

        assertTrue(manager.expand() is TransitionResult.Allowed)
        assertEquals(IslandState.Expanded(musicActivity), manager.state.value)

        // Updating activity while expanded keeps it expanded
        assertTrue(manager.presentActivity(timerActivity) is TransitionResult.Allowed)
        assertEquals(IslandState.Expanded(timerActivity), manager.state.value)

        assertTrue(manager.collapse() is TransitionResult.Allowed)
        assertEquals(IslandState.Compact(timerActivity), manager.state.value)

        assertTrue(manager.clearActivity() is TransitionResult.Allowed)
        assertEquals(IslandState.Idle, manager.state.value)

        assertTrue(manager.hide() is TransitionResult.Allowed)
        assertEquals(IslandState.Hidden, manager.state.value)
    }

    @Test
    fun blockedTransitionsKeepCurrentStateUnchanged() {
        val manager = IslandStateManager()

        // Hidden -> Compact is blocked
        val hiddenToCompact = manager.presentActivity(musicActivity)
        assertTrue(hiddenToCompact is TransitionResult.Blocked)
        assertEquals(IslandState.Hidden, manager.state.value)

        // Hidden -> Expanded is blocked
        val hiddenToExpanded = manager.transitionTo(IslandState.Expanded(musicActivity))
        assertTrue(hiddenToExpanded is TransitionResult.Blocked)
        assertEquals(IslandState.Hidden, manager.state.value)

        // Move to Idle
        assertTrue(manager.show() is TransitionResult.Allowed)

        // Idle -> Expanded is blocked
        val idleToExpanded = manager.expand()
        assertTrue(idleToExpanded is TransitionResult.Blocked)
        assertEquals(IslandState.Idle, manager.state.value)

        val directIdleToExpanded = manager.transitionTo(IslandState.Expanded(musicActivity))
        assertTrue(directIdleToExpanded is TransitionResult.Blocked)
        assertEquals(IslandState.Idle, manager.state.value)
    }

    @Test
    fun transitioningStateAllowsTargetOrHideAndBlocksUnrelatedTransitions() {
        val manager = IslandStateManager(initialState = IslandState.Compact(musicActivity))
        val target = IslandState.Expanded(musicActivity)

        assertTrue(manager.beginTransition(target) is TransitionResult.Allowed)
        assertEquals(
            IslandState.Transitioning(from = IslandState.Compact(musicActivity), to = target),
            manager.state.value
        )

        // Unrelated transition to Idle while transitioning to Expanded is blocked
        val unrelated = manager.transitionTo(IslandState.Idle)
        assertTrue(unrelated is TransitionResult.Blocked)
        assertTrue(manager.state.value is IslandState.Transitioning)

        // Completing transition moves to target
        assertTrue(manager.completeTransition() is TransitionResult.Allowed)
        assertEquals(target, manager.state.value)
    }

    @Test
    fun hideIsAllowedFromTransitioningState() {
        val manager = IslandStateManager(initialState = IslandState.Compact(musicActivity))
        assertTrue(manager.beginTransition(IslandState.Expanded(musicActivity)) is TransitionResult.Allowed)

        assertTrue(manager.hide() is TransitionResult.Allowed)
        assertEquals(IslandState.Hidden, manager.state.value)
    }

    @Test
    fun invalidBeginAndCompleteTransitionCallsAreBlocked() {
        val manager = IslandStateManager(initialState = IslandState.Idle)

        // Cannot complete when not transitioning
        assertTrue(manager.completeTransition() is TransitionResult.Blocked)

        // Cannot begin transition to Expanded from Idle
        assertTrue(manager.beginTransition(IslandState.Expanded(musicActivity)) is TransitionResult.Blocked)
        assertEquals(IslandState.Idle, manager.state.value)

        // Cannot nest Transitioning states
        val nested = IslandState.Transitioning(IslandState.Idle, IslandState.Compact(musicActivity))
        assertTrue(manager.beginTransition(nested) is TransitionResult.Blocked)
        assertEquals(IslandState.Idle, manager.state.value)
    }
}
