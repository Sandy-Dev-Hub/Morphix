package com.morphix.app.island

import com.morphix.app.overlay.IslandOverlayController
import com.morphix.app.settings.IslandSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Idle, transient, persistent and concurrent rules from the behaviour guide. */
class IslandLifecycleRulesTest {

    private class FakeProvider(override val id: String) : ActivityProvider {
        override val category = ActivityCategory.EXTENSION
        override val requiredPermission: String? = null
        override val isAvailable: StateFlow<Boolean> = MutableStateFlow(true)
        private val flow = MutableSharedFlow<ProviderEvent>(extraBufferCapacity = 16)
        override val events: Flow<ProviderEvent> = flow
        override fun start() = Unit
        override fun stop() = Unit
        fun show(activity: IslandActivity) = flow.tryEmit(ProviderEvent.ActivityUpdated(activity))
        fun clear(id: String? = null) = flow.tryEmit(ProviderEvent.ActivityCleared(id))
    }

    private val state = IslandStateManager(initialState = IslandState.Idle)
    private val registry = ActivityProviderRegistry(state).apply { transientDurationMs = 80L }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    private val provider = FakeProvider("fake")

    private val music = IslandActivity("music", ActivityCategory.MUSIC, "Song", priority = IslandPriority.MUSIC)
    private val timer = IslandActivity("timer", ActivityCategory.TIMER, "05:00", priority = IslandPriority.TIMER)
    private val charging = IslandActivity(
        "battery", ActivityCategory.BATTERY, "Charging",
        priority = IslandPriority.SYSTEM_ALERT, isTransient = true
    )
    private val incomingCall = IslandActivity(
        "call", ActivityCategory.CALL, "Asha", priority = IslandPriority.INCOMING_CALL
    )

    private val shownId get() = state.state.value.activityOrNull?.id

    private suspend fun awaitShown(id: String?) = withTimeout(2_000) {
        state.state.first { it.activityOrNull?.id == id }
    }

    @Before
    fun setUp() {
        registry.register(provider)
        registry.startAll(scope)
    }

    @After
    fun tearDown() {
        registry.stopAll()
        scope.cancel()
    }

    @Test
    fun idleIslandIsHiddenUnlessTheUserWantsThePill() {
        val defaults = IslandSettings.DEFAULT
        assertFalse(IslandOverlayController.isIslandVisible(IslandState.Idle, defaults))
        assertTrue(
            IslandOverlayController.isIslandVisible(IslandState.Idle, defaults.copy(showIdlePill = true))
        )
        assertTrue(IslandOverlayController.isIslandVisible(IslandState.Compact(music), defaults))
        assertFalse(
            IslandOverlayController.isIslandVisible(IslandState.Hidden, defaults.copy(showIdlePill = true))
        )
    }

    @Test
    fun transientAlertInterruptsThenRestoresPreviousActivity() = runBlocking {
        provider.show(music)
        provider.show(charging)
        assertEquals("battery", shownId)

        awaitShown("music")
        assertEquals(listOf(music), registry.activeActivities.value)
    }

    @Test
    fun transientAlertAloneReturnsToIdle() = runBlocking {
        provider.show(charging)
        awaitShown(null)
        assertEquals(IslandState.Idle, state.state.value)
    }

    @Test
    fun repeatedTransientAlertRestartsItsTimeout() = runBlocking {
        registry.transientDurationMs = 400L
        provider.show(charging)
        delay(250)
        provider.show(charging)
        delay(250)
        assertEquals("battery", shownId)
        awaitShown(null)
        Unit
    }

    @Test
    fun ongoingActivityDoesNotExpire() = runBlocking {
        provider.show(music)
        delay(200)
        assertEquals("music", shownId)
        provider.clear("music")
        assertEquals(IslandState.Idle, state.state.value)
    }

    @Test
    fun expandedAlertStaysUntilCollapsed() = runBlocking {
        provider.show(charging)
        state.expand()
        delay(200)
        assertEquals("battery", shownId)

        state.collapse()
        awaitShown(null)
        Unit
    }

    @Test
    fun alertDoesNotReplaceAnOpenCardButAnIncomingCallDoes() {
        provider.show(music)
        state.expand()

        provider.show(charging)
        assertEquals(IslandState.Expanded(music), state.state.value)

        provider.show(incomingCall)
        assertEquals(IslandState.Expanded(incomingCall), state.state.value)

        provider.clear("call")
        assertEquals("music", registry.activeActivities.value.last().id)
    }

    @Test
    fun secondOngoingActivityIsOfferedAsBubble() = runBlocking {
        provider.show(music)
        assertNull(registry.secondaryActivity.value)

        provider.show(timer)
        assertEquals("timer", shownId)
        assertEquals("music", registry.secondaryActivity.value?.id)

        provider.clear("music")
        assertNull(registry.secondaryActivity.value)
    }

    @Test
    fun cyclingSticksAcrossUpdates() {
        provider.show(music)
        provider.show(timer)
        registry.cycle(1)
        assertEquals("music", shownId)
        assertEquals("timer", registry.secondaryActivity.value?.id)

        provider.show(timer.copy(title = "04:59"))
        assertEquals("music", shownId)

        registry.cycle(1)
        assertEquals("04:59", state.state.value.activityOrNull?.title)
    }

    @Test
    fun dismissedActivityReturnsOnlyForANewSession() {
        val firstTrack = music.copy(sessionKey = "track-1")
        provider.show(firstTrack)
        registry.dismiss("music")
        assertEquals(IslandState.Idle, state.state.value)

        provider.show(firstTrack.copy(compactBadge = "paused"))
        assertEquals(IslandState.Idle, state.state.value)

        provider.show(music.copy(sessionKey = "track-2"))
        assertEquals("music", shownId)
    }

    @Test
    fun dismissedAlertShowsAgainOnItsNextEvent() {
        provider.show(charging)
        registry.dismiss("battery")
        assertEquals(IslandState.Idle, state.state.value)
        provider.show(charging)
        assertEquals("battery", shownId)
    }

    @Test
    fun oneProviderCanHoldSeveralActivities() {
        provider.show(music)
        provider.show(timer)
        provider.clear("timer")
        assertEquals("music", shownId)

        provider.show(timer)
        provider.clear()
        assertEquals(IslandState.Idle, state.state.value)
    }
}
