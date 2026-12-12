package com.morphix.app.providers

import com.morphix.app.island.ActivityCategory
import com.morphix.app.island.IslandPriority
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpideyActivityProviderTest {

    @Test
    fun idleStateMapsToNullAndClearsActivity() {
        assertNull(
            SpideyStateMapper.toIslandActivity(
                state = SpideyState.IDLE,
                subtitle = "ignored",
                privacyModeEnabled = false
            )
        )
    }

    @Test
    fun listeningSpeakingAndConfirmationMapWithExpectedPrioritiesAndActions() {
        val listening = SpideyStateMapper.toIslandActivity(
            state = SpideyState.LISTENING,
            subtitle = "Hey Spidey...",
            privacyModeEnabled = false
        )
        assertNotNull(listening)
        assertEquals(ActivityCategory.ASSISTANT, listening!!.category)
        assertEquals(IslandPriority.ASSISTANT, listening.priority)
        assertEquals("Listening", listening.compactBadge)
        assertEquals(1, listening.actions.size)
        assertEquals(SpideyStateMapper.ACTION_STOP, listening.actions.first().index)

        val confirm = SpideyStateMapper.toIslandActivity(
            state = SpideyState.CONFIRMATION,
            subtitle = "Send WhatsApp to Alice?",
            privacyModeEnabled = false
        )
        assertNotNull(confirm)
        assertEquals(IslandPriority.ACTIONABLE, confirm!!.priority)
        assertTrue(confirm.autoExpand)
        assertEquals(2, confirm.actions.size)
        assertEquals("Confirm", confirm.actions[0].label)
        assertEquals("Cancel", confirm.actions[1].label)
    }

    @Test
    fun privacyModeRedactsSensitiveSpideySubtitles() {
        val confirm = SpideyStateMapper.toIslandActivity(
            state = SpideyState.CONFIRMATION,
            subtitle = "Send WhatsApp to Alice: Meet at 5pm",
            privacyModeEnabled = true
        )
        assertNotNull(confirm)
        assertFalse(confirm!!.subtitle.orEmpty().contains("Alice"))
        assertFalse(confirm.subtitle.orEmpty().contains("Meet at 5pm"))
        assertEquals("Action confirmation needed", confirm.subtitle)

        val speaking = SpideyStateMapper.toIslandActivity(
            state = SpideyState.SPEAKING,
            subtitle = "Your OTP is 1234",
            privacyModeEnabled = true
        )
        assertNotNull(speaking)
        assertEquals("Speaking…", speaking!!.subtitle)
    }

    @Test
    fun providerRejectsUntrustedSenderPackagesAndDisabledState() {
        SpideyActivityProvider.updateConfig(enabled = false, privacyMode = false)
        assertFalse(
            SpideyActivityProvider.onStateReceived(
                state = SpideyState.LISTENING,
                subtitle = null,
                senderPackage = SpideyActivityProvider.SPIDEY_PACKAGE,
                nowMs = 1000L
            )
        )

        SpideyActivityProvider.updateConfig(enabled = true, privacyMode = false)
        assertFalse(
            SpideyActivityProvider.onStateReceived(
                state = SpideyState.LISTENING,
                subtitle = "spoof",
                senderPackage = "com.evil.app",
                nowMs = 2000L
            )
        )
        assertTrue(
            SpideyActivityProvider.onStateReceived(
                state = SpideyState.LISTENING,
                subtitle = "Listening…",
                senderPackage = SpideyActivityProvider.SPIDEY_PACKAGE,
                nowMs = 3000L
            )
        )
        // Cleanup
        SpideyActivityProvider.updateConfig(enabled = false, privacyMode = false)
    }
}
