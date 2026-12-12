package com.morphix.app.island

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PriorityEngineTest {

    private val music = IslandActivity("music", ActivityCategory.MUSIC, "Song", priority = IslandPriority.MUSIC)
    private val timer = IslandActivity("timer", ActivityCategory.TIMER, "04:00", priority = IslandPriority.TIMER)
    private val nav = IslandActivity("nav", ActivityCategory.NAVIGATION, "Turn left", priority = IslandPriority.NAVIGATION)
    private val alert = IslandActivity(
        "notif",
        ActivityCategory.NOTIFICATION,
        "Message",
        priority = IslandPriority.NOTIFICATION,
        isTransient = true
    )
    private val incomingCall = IslandActivity(
        "call",
        ActivityCategory.CALL,
        "Incoming Call",
        priority = IslandPriority.INCOMING_CALL
    )

    @Test
    fun resolvesConflictsAndSelectsOngoingSecondaryBubble() {
        val resolution = PriorityEngine.resolve(
            activities = listOf(music, timer, nav),
            currentState = IslandState.Compact(music),
            pinnedId = null
        )

        assertEquals(listOf(nav, timer, music), resolution.ordered)
        assertEquals(nav, resolution.primary)
        assertEquals(timer, resolution.secondary)
    }

    @Test
    fun equalPriorityBreaksTiesDeterministicallyBySequenceThenId() {
        val alertA = IslandActivity("a", ActivityCategory.NOTIFICATION, "A", priority = 70, isTransient = true)
        val alertB = IslandActivity("b", ActivityCategory.NOTIFICATION, "B", priority = 70, isTransient = true)

        val ordered = PriorityEngine.order(
            activities = listOf(alertA, alertB),
            sequenceById = mapOf("a" to 1L, "b" to 2L)
        )
        assertEquals(listOf(alertB, alertA), ordered)

        // Same sequence -> alphabetical id ascending
        val sameSeq = PriorityEngine.order(
            activities = listOf(alertB, alertA),
            sequenceById = mapOf("a" to 5L, "b" to 5L)
        )
        assertEquals(listOf(alertA, alertB), sameSeq)
    }

    @Test
    fun expandedCardIsProtectedFromTransientAlertButInterruptedByActionable() {
        val protectedRes = PriorityEngine.resolve(
            activities = listOf(music, alert),
            currentState = IslandState.Expanded(music),
            pinnedId = null
        )
        assertEquals(music, protectedRes.primary)
        // Transient alert must never become secondary bubble
        assertNull(protectedRes.secondary)

        val interruptedRes = PriorityEngine.resolve(
            activities = listOf(music, alert, incomingCall),
            currentState = IslandState.Expanded(music),
            pinnedId = null
        )
        assertEquals(incomingCall, interruptedRes.primary)
        assertEquals(music, interruptedRes.secondary)
    }

    @Test
    fun transientExpiryRestoresPinnedOngoingActivityInRegistry() = runBlocking {
        val stateManager = IslandStateManager(IslandState.Idle)
        val registry = ActivityProviderRegistry(stateManager).apply { transientDurationMs = 60L }
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val flow = MutableSharedFlow<ProviderEvent>(extraBufferCapacity = 8)
        val fake = object : ActivityProvider {
            override val id = "fake"
            override val category = ActivityCategory.EXTENSION
            override val requiredPermission: String? = null
            override val isAvailable: StateFlow<Boolean> = MutableStateFlow(true)
            override val events: Flow<ProviderEvent> = flow
            override fun start() = Unit
            override fun stop() = Unit
        }
        registry.register(fake)
        registry.startAll(scope)

        flow.tryEmit(ProviderEvent.ActivityUpdated(music))
        flow.tryEmit(ProviderEvent.ActivityUpdated(timer))
        // Pin lower-priority music
        registry.focus("music")
        assertEquals("music", stateManager.state.value.activityOrNull?.id)
        assertEquals("timer", registry.secondaryActivity.value?.id)

        // Transient alert interrupts, then expires and restores pinned music
        flow.tryEmit(ProviderEvent.ActivityUpdated(alert))
        assertEquals("notif", stateManager.state.value.activityOrNull?.id)

        withTimeout(2_000) {
            stateManager.state.first { it.activityOrNull?.id == "music" }
        }
        assertEquals("music", stateManager.state.value.activityOrNull?.id)
        assertEquals("timer", registry.secondaryActivity.value?.id)

        registry.stopAll()
        scope.cancel()
    }
}
