package com.morphix.app.providers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotificationFilterTest {

    private val ownPkg = "com.morphix.app"

    @Test
    fun ignoresOwnAppGroupSummaryMediaAndOngoing() {
        assertFalse(
            NotificationFilter.shouldProcess(
                packageName = ownPkg,
                ownPackageName = ownPkg,
                isOngoing = false,
                isGroupSummary = false,
                hasMediaSession = false,
                blockedPackages = emptySet()
            )
        )
        assertFalse(
            NotificationFilter.shouldProcess(
                packageName = "com.whatsapp",
                ownPackageName = ownPkg,
                isOngoing = false,
                isGroupSummary = true,
                hasMediaSession = false,
                blockedPackages = emptySet()
            )
        )
        assertFalse(
            NotificationFilter.shouldProcess(
                packageName = "com.spotify.music",
                ownPackageName = ownPkg,
                isOngoing = false,
                isGroupSummary = false,
                hasMediaSession = true,
                blockedPackages = emptySet()
            )
        )
        assertFalse(
            NotificationFilter.shouldProcess(
                packageName = "com.android.systemui",
                ownPackageName = ownPkg,
                isOngoing = true,
                isGroupSummary = false,
                hasMediaSession = false,
                blockedPackages = emptySet()
            )
        )
    }

    @Test
    fun respectsPerAppBlocklistAndAllowsValidNotifications() {
        val blocked = setOf("com.example.noisy")

        assertFalse(
            NotificationFilter.shouldProcess(
                packageName = "com.example.noisy",
                ownPackageName = ownPkg,
                isOngoing = false,
                isGroupSummary = false,
                hasMediaSession = false,
                blockedPackages = blocked
            )
        )
        assertTrue(
            NotificationFilter.shouldProcess(
                packageName = "com.whatsapp",
                ownPackageName = ownPkg,
                isOngoing = false,
                isGroupSummary = false,
                hasMediaSession = false,
                blockedPackages = blocked
            )
        )
    }

    @Test
    fun privacyModeRedactsNotificationTitleAndText() {
        val redacted = NotificationActivityFormatter.format(
            appLabel = "WhatsApp",
            title = "Alice",
            text = "Meet me at 5pm, secret code 1234",
            privacyModeEnabled = true
        )
        assertEquals("WhatsApp", redacted.title)
        assertEquals(NotificationActivityFormatter.HIDDEN_CONTENT_SUBTITLE, redacted.subtitle)
        assertEquals("New", redacted.compactBadge)
        assertFalse(redacted.title.contains("Alice"))
        assertFalse(redacted.subtitle.orEmpty().contains("Meet me"))
        assertFalse(redacted.subtitle.orEmpty().contains("1234"))
    }

    @Test
    fun privacyModeOffPreservesNotificationTitleAndText() {
        val normal = NotificationActivityFormatter.format(
            appLabel = "WhatsApp",
            title = "Alice",
            text = "Hello!",
            privacyModeEnabled = false
        )
        assertEquals("Alice", normal.title)
        assertEquals("WhatsApp · Hello!", normal.subtitle)
        assertEquals("New", normal.compactBadge)
    }

    @Test
    fun privacyModeUsesFallbackLabelWhenAppLabelIsBlank() {
        val redacted = NotificationActivityFormatter.format(
            appLabel = "",
            title = "Bank OTP",
            text = "998877",
            privacyModeEnabled = true
        )
        assertEquals("Notification", redacted.title)
        assertEquals(NotificationActivityFormatter.HIDDEN_CONTENT_SUBTITLE, redacted.subtitle)
    }
}
