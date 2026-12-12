package com.morphix.app.providers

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
}
