package com.morphix.app.island

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Manages registered [ActivityProvider]s and pipelines their [ProviderEvent]s
 * into [IslandStateManager].
 */
class ActivityProviderRegistry(
    private val stateManager: IslandStateManager
) {
    private val lock = Any()
    private val registered = LinkedHashMap<String, ActivityProvider>()
    private val activeByProvider = LinkedHashMap<String, IslandActivity>()
    private val collectorJobs = LinkedHashMap<String, Job>()

    private val _providers = MutableStateFlow<List<ActivityProvider>>(emptyList())
    val providers: StateFlow<List<ActivityProvider>> = _providers.asStateFlow()

    private val _activeActivities = MutableStateFlow<List<IslandActivity>>(emptyList())
    val activeActivities: StateFlow<List<IslandActivity>> = _activeActivities.asStateFlow()

    private var activeScope: CoroutineScope? = null

    fun register(provider: ActivityProvider) {
        synchronized(lock) {
            registered[provider.id] = provider
            _providers.value = registered.values.toList()
        }
        activeScope?.let { scope ->
            startProvider(provider, scope)
        }
    }

    fun unregister(providerId: String) {
        val removed = synchronized(lock) {
            collectorJobs.remove(providerId)?.cancel()
            activeByProvider.remove(providerId)
            val provider = registered.remove(providerId)
            _providers.value = registered.values.toList()
            syncStateLocked()
            provider
        }
        removed?.stop()
    }

    fun startAll(scope: CoroutineScope) {
        val toStart = synchronized(lock) {
            activeScope = scope
            registered.values.toList()
        }
        toStart.forEach { provider ->
            startProvider(provider, scope)
        }
    }

    fun stopAll() {
        val toStop = synchronized(lock) {
            activeScope = null
            collectorJobs.values.forEach { it.cancel() }
            collectorJobs.clear()
            activeByProvider.clear()
            _activeActivities.value = emptyList()
            if (stateManager.state.value !is IslandState.Hidden) {
                stateManager.clearActivity()
            }
            registered.values.toList()
        }
        toStop.forEach { it.stop() }
    }

    private fun startProvider(provider: ActivityProvider, scope: CoroutineScope) {
        synchronized(lock) {
            if (collectorJobs.containsKey(provider.id)) return
            val job = scope.launch {
                provider.events.collect { event ->
                    handleEvent(provider.id, event)
                }
            }
            collectorJobs[provider.id] = job
        }
        provider.start()
    }

    private fun handleEvent(providerId: String, event: ProviderEvent) {
        synchronized(lock) {
            when (event) {
                is ProviderEvent.ActivityUpdated -> {
                    activeByProvider[providerId] = event.activity
                    syncStateLocked()
                }
                is ProviderEvent.ActivityCleared -> {
                    val current = activeByProvider[providerId]
                    if (event.activityId == null || current?.id == event.activityId) {
                        activeByProvider.remove(providerId)
                        syncStateLocked()
                    }
                }
                is ProviderEvent.AvailabilityChanged -> {
                    if (!event.available) {
                        activeByProvider.remove(providerId)
                        syncStateLocked()
                    }
                }
            }
        }
    }

    private fun syncStateLocked() {
        val ordered = activeByProvider.values.sortedByDescending { it.priority }
        _activeActivities.value = ordered
        val top = ordered.firstOrNull()
        if (stateManager.state.value is IslandState.Hidden) return

        if (top != null) {
            stateManager.presentActivity(top)
        } else {
            stateManager.clearActivity()
        }
    }
}
