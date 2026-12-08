package com.morphix.app

import com.morphix.app.island.IslandState
import com.morphix.app.overlay.IslandOverlayController
import org.junit.Assert.assertEquals
import org.junit.Test

class Step0SanityTest {
    @Test
    fun initialOverlayStateIsHiddenWithZeroTaps() {
        assertEquals(0, IslandOverlayController.tapCount.value)
        assertEquals(false, IslandOverlayController.isShowing.value)
        assertEquals(IslandState.Hidden, IslandOverlayController.stateManager.state.value)
    }
}
