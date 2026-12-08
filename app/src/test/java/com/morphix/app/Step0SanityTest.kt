package com.morphix.app

import com.morphix.app.overlay.OverlayPrototypeManager
import org.junit.Assert.assertEquals
import org.junit.Test

class Step0SanityTest {
    @Test
    fun initialTapCountIsZero() {
        assertEquals(0, OverlayPrototypeManager.tapCount.value)
        assertEquals(false, OverlayPrototypeManager.isShowing.value)
    }
}
