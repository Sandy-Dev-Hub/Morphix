package com.morphix.app.providers

import android.app.Notification
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LiveNotificationClassifierTest {

    private fun classify(
        category: String? = null,
        ongoing: Boolean = true,
        configure: LiveNotificationTraits.() -> LiveNotificationTraits = { this }
    ) = LiveNotificationClassifier.classify(LiveNotificationTraits(category, ongoing).configure())

    @Test
    fun callTypeDecidesBetweenIncomingAndOngoing() {
        val call = Notification.CATEGORY_CALL
        assertEquals(
            LiveKind.INCOMING_CALL,
            classify(call) { copy(callType = LiveNotificationTraits.CALL_TYPE_INCOMING) }
        )
        assertEquals(
            LiveKind.ONGOING_CALL,
            classify(call) {
                copy(callType = LiveNotificationTraits.CALL_TYPE_ONGOING, hasFullScreenIntent = true)
            }
        )
    }

    @Test
    fun callsWithoutCallStyleFallBackToFullScreenIntent() {
        val call = Notification.CATEGORY_CALL
        assertEquals(LiveKind.INCOMING_CALL, classify(call) { copy(hasFullScreenIntent = true) })
        assertEquals(LiveKind.INCOMING_CALL, classify(call) { copy(hasAnswerIntent = true) })
        assertEquals(LiveKind.ONGOING_CALL, classify(call))
        assertNull(classify(call, ongoing = false))
    }

    @Test
    fun navigationAndProgressMustBeOngoing() {
        assertEquals(LiveKind.NAVIGATION, classify(Notification.CATEGORY_NAVIGATION))
        assertNull(classify(Notification.CATEGORY_NAVIGATION, ongoing = false))
        assertEquals(LiveKind.PROGRESS, classify { copy(hasProgress = true) })
        assertNull(classify(ongoing = false) { copy(hasProgress = true) })
    }

    @Test
    fun finishedProgressEndsTheActivity() {
        assertNull(classify { copy(hasProgress = true, isProgressComplete = true) })
    }

    @Test
    fun promotedOngoingNotificationsAreLive() {
        assertEquals(LiveKind.PROGRESS, classify { copy(isPromotedOngoing = true) })
    }

    @Test
    fun ignoresPlainServicesMediaAndGroupSummaries() {
        assertNull(classify(Notification.CATEGORY_SERVICE))
        assertNull(classify { copy(hasProgress = true, hasMediaSession = true) })
        assertNull(classify { copy(hasProgress = true, isGroupSummary = true) })
    }
}
