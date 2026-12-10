package com.morphix.app.overlay

import com.morphix.app.island.ActivityCategory
import com.morphix.app.island.IslandActivity
import com.morphix.app.island.IslandState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IslandOverlayToggleTest {

    @Test
    fun twentyQuickTogglesStayConsistent() {
        val manager = IslandOverlayController.stateManager
        manager.hide()
        manager.show()
        manager.presentActivity(
            IslandActivity(
                id = "test",
                category = ActivityCategory.ASSISTANT,
                title = "Morphix"
            )
        )

        repeat(20) { index ->
            val expanded = IslandOverlayController.toggleExpanded()
            val expectedExpanded = (index % 2 == 0)
            assertEquals(expectedExpanded, expanded)
            assertEquals(expectedExpanded, IslandOverlayController.isExpanded.value)
            if (expectedExpanded) {
                assertTrue(manager.state.value is IslandState.Expanded)
            } else {
                assertTrue(manager.state.value is IslandState.Compact)
            }
        }

        assertFalse(IslandOverlayController.isExpanded.value)
        assertTrue(manager.state.value is IslandState.Compact)
        manager.hide()
    }

    @Test
    fun longPressExpandsWithActionsWithoutIncrementingTapCount() {
        val manager = IslandOverlayController.stateManager
        manager.hide()
        manager.show()
        manager.presentActivity(
            IslandActivity(
                id = "test",
                category = ActivityCategory.ASSISTANT,
                title = "Morphix"
            )
        )

        val tapsBefore = IslandOverlayController.tapCount.value
        val longPressesBefore = IslandOverlayController.longPressCount.value

        IslandOverlayController.expandWithActions()

        assertTrue(IslandOverlayController.isExpanded.value)
        assertTrue(IslandOverlayController.showExpandedActions.value)
        assertTrue(manager.state.value is IslandState.Expanded)
        assertEquals(tapsBefore, IslandOverlayController.tapCount.value)
        assertEquals(longPressesBefore + 1, IslandOverlayController.longPressCount.value)

        // Collapsing resets showExpandedActions
        IslandOverlayController.toggleExpanded()
        assertFalse(IslandOverlayController.showExpandedActions.value)
        manager.hide()
    }
}
