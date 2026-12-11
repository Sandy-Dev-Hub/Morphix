package com.morphix.app.island

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ActivityProviderRegistryTest {

    private class FakeActivityProvider(
        override val id: String,
        override val category: ActivityCategory,
        override val requiredPermission: String? = null
    ) : ActivityProvider {
        private val _isAvailable = MutableStateFlow(true)
        override val isAvailable: StateFlow<Boolean> = _isAvailable.asStateFlow()

        private val _events = MutableSharedFlow<ProviderEvent>(extraBufferCapacity = 16)
        override val events: Flow<ProviderEvent> = _events.asSharedFlow()

        var started = false
            private set
        var stopped = false
            private set

        override fun start() {
            started = true
        }

        override fun stop() {
            stopped = true
        }

        fun emit(event: ProviderEvent) {
            if (event is ProviderEvent.AvailabilityChanged) {
                _isAvailable.value = event.available
            }
            _events.tryEmit(event)
        }
    }

    @Test
    fun pipelinesFakeProviderEventsIntoStateManagerWithPriorityFallback() = runBlocking {
        val stateManager = IslandStateManager(initialState = IslandState.Idle)
        val registry = ActivityProviderRegistry(stateManager)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)

        val batteryFake = FakeActivityProvider("fake-battery", ActivityCategory.BATTERY)
        val timerFake = FakeActivityProvider("fake-timer", ActivityCategory.TIMER)

        registry.register(batteryFake)
        registry.register(timerFake)
        registry.startAll(scope)
        yield()

        assertTrue(batteryFake.started)
        assertTrue(timerFake.started)

        val batteryActivity = IslandActivity(
            id = "bat-1",
            category = ActivityCategory.BATTERY,
            title = "Charging 82%",
            priority = 10
        )
        batteryFake.emit(ProviderEvent.ActivityUpdated(batteryActivity))
        yield()

        assertEquals(IslandState.Compact(batteryActivity), stateManager.state.value)

        val timerActivity = IslandActivity(
            id = "timer-1",
            category = ActivityCategory.TIMER,
            title = "02:15",
            priority = 30
        )
        timerFake.emit(ProviderEvent.ActivityUpdated(timerActivity))
        yield()

        // Higher-priority timer takes precedence
        assertEquals(IslandState.Compact(timerActivity), stateManager.state.value)
        assertEquals(listOf(timerActivity, batteryActivity), registry.activeActivities.value)

        // Clearing timer falls back to battery
        timerFake.emit(ProviderEvent.ActivityCleared("timer-1"))
        yield()
        assertEquals(IslandState.Compact(batteryActivity), stateManager.state.value)

        // Battery becoming unavailable clears back to Idle
        batteryFake.emit(ProviderEvent.AvailabilityChanged(false, "disabled"))
        yield()
        assertEquals(IslandState.Idle, stateManager.state.value)

        registry.stopAll()
        assertTrue(batteryFake.stopped)
        assertTrue(timerFake.stopped)
        scope.cancel()
    }

    @Test
    fun eventsWhileIslandHiddenDoNotForceShow() = runBlocking {
        val stateManager = IslandStateManager(initialState = IslandState.Hidden)
        val registry = ActivityProviderRegistry(stateManager)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)

        val fake = FakeActivityProvider("fake-music", ActivityCategory.MUSIC, "android.permission.BIND_NOTIFICATION_LISTENER_SERVICE")
        registry.register(fake)
        registry.startAll(scope)
        yield()

        fake.emit(
            ProviderEvent.ActivityUpdated(
                IslandActivity("m-1", ActivityCategory.MUSIC, "Song", priority = 20)
            )
        )
        yield()

        assertEquals(IslandState.Hidden, stateManager.state.value)
        assertEquals(1, registry.activeActivities.value.size)

        registry.unregister("fake-music")
        assertTrue(fake.stopped)
        assertFalse(registry.providers.value.any { it.id == "fake-music" })
        scope.cancel()
    }
}
