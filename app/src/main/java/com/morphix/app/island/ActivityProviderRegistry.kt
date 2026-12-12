package com.morphix.app.island

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Manages registered [ActivityProvider]s and decides which of their activities the island shows.
 *
 * - Transient alerts expire after [transientDurationMs] and the previous activity returns.
 * - Ongoing activities stay until their provider clears them.
 * - The user can cycle between ongoing activities, or dismiss one until its session changes.
 */
class ActivityProviderRegistry(
    private val stateManager: IslandStateManager
) {
    private class Entry(
        val providerId: String,
        val activity: IslandActivity,
        val sequence: Long
    ) {
        var expiry: Job? = null
    }

    private val lock = Any()
    private val registered = LinkedHashMap<String, ActivityProvider>()
    private val entries = LinkedHashMap<String, Entry>()
    private val dismissedSessions = HashMap<String, String>()
    private val collectorJobs = LinkedHashMap<String, Job>()
    private var nextSequence: Long = 0L

    private val _providers = MutableStateFlow<List<ActivityProvider>>(emptyList())
    val providers: StateFlow<List<ActivityProvider>> = _providers.asStateFlow()

    private val _activeActivities = MutableStateFlow<List<IslandActivity>>(emptyList())
    val activeActivities: StateFlow<List<IslandActivity>> = _activeActivities.asStateFlow()

    private val _secondaryActivity = MutableStateFlow<IslandActivity?>(null)

    /** The next ongoing activity, shown as a minimal bubble beside the island. */
    val secondaryActivity: StateFlow<IslandActivity?> = _secondaryActivity.asStateFlow()

    @Volatile
    var transientDurationMs: Long = DEFAULT_TRANSIENT_DURATION_MS

    private var activeScope: CoroutineScope? = null
    private var pinnedId: String? = null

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
            val provider = registered.remove(providerId) ?: return
            _providers.value = registered.values.toList()
            removeAllOfLocked(providerId)
            syncStateLocked()
            provider
        }
        removed.stop()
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
            entries.values.forEach { it.expiry?.cancel() }
            entries.clear()
            dismissedSessions.clear()
            pinnedId = null
            _activeActivities.value = emptyList()
            _secondaryActivity.value = null
            if (stateManager.state.value !is IslandState.Hidden) {
                stateManager.clearActivity()
            }
            registered.values.toList()
        }
        toStop.forEach { it.stop() }
    }

    /** Shows a one-off alert that does not come from a provider. */
    fun presentAlert(activity: IslandActivity) {
        synchronized(lock) {
            putLocked(APP_PROVIDER_ID, activity.copy(isTransient = true))
            syncStateLocked()
        }
    }

    /** Re-evaluates what to show, e.g. after the user collapses the island. */
    fun refresh() {
        synchronized(lock) {
            if (entries.isNotEmpty()) syncStateLocked()
        }
    }

    /** Moves focus to the next ([delta] > 0) or previous ongoing activity and keeps it there. */
    fun cycle(delta: Int) {
        synchronized(lock) {
            val ongoing = orderedLocked().filterNot { it.isTransient }
            if (ongoing.isEmpty()) return
            val currentId = stateManager.state.value.activityOrNull?.id
            val index = ongoing.indexOfFirst { it.id == currentId }.coerceAtLeast(0)
            focusLocked(ongoing[(index + delta).mod(ongoing.size)])
        }
    }

    fun focus(activityId: String) {
        synchronized(lock) {
            entries[activityId]?.let { focusLocked(it.activity) }
        }
    }

    /** Hides an activity. Ongoing ones stay hidden until their session changes or ends. */
    fun dismiss(activityId: String) {
        synchronized(lock) {
            val entry = removeLocked(activityId) ?: return
            if (!entry.activity.isTransient) {
                dismissedSessions[activityId] = entry.activity.sessionKey
            }
            syncStateLocked()
        }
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
                    val activity = event.activity
                    if (dismissedSessions[activity.id] == activity.sessionKey) return
                    dismissedSessions.remove(activity.id)
                    putLocked(providerId, activity)
                    syncStateLocked()
                }
                is ProviderEvent.ActivityCleared -> {
                    val id = event.activityId
                    if (id == null) {
                        removeAllOfLocked(providerId)
                    } else {
                        dismissedSessions.remove(id)
                        removeLocked(id) ?: return
                    }
                    syncStateLocked()
                }
                is ProviderEvent.AvailabilityChanged -> {
                    if (!event.available) {
                        removeAllOfLocked(providerId)
                        syncStateLocked()
                    }
                }
            }
        }
    }

    private fun putLocked(providerId: String, activity: IslandActivity) {
        val entry = Entry(providerId, activity, ++nextSequence)
        entries.put(activity.id, entry)?.expiry?.cancel()
        if (activity.isTransient) {
            entry.expiry = activeScope?.launch { expireWhenIdle(entry) }
        }
    }

    private suspend fun expireWhenIdle(entry: Entry) {
        val id = entry.activity.id
        delay(transientDurationMs)
        // Never pull a card away while the user has it open.
        stateManager.state.first { !(it is IslandState.Expanded && it.activity.id == id) }
        synchronized(lock) {
            if (entries[id] === entry) {
                entries.remove(id)
                syncStateLocked()
            }
        }
    }

    private fun removeLocked(activityId: String): Entry? {
        if (pinnedId == activityId) pinnedId = null
        return entries.remove(activityId)?.also { it.expiry?.cancel() }
    }

    private fun removeAllOfLocked(providerId: String) {
        entries.filterValues { it.providerId == providerId }.keys.forEach { id ->
            dismissedSessions.remove(id)
            removeLocked(id)
        }
    }

    private fun orderedLocked(): List<IslandActivity> =
        PriorityEngine.order(
            activities = entries.values.map { it.activity },
            sequenceById = entries.mapValues { it.value.sequence }
        )

    private fun focusLocked(activity: IslandActivity) {
        pinnedId = activity.id
        stateManager.presentActivity(activity)
        val resolution = PriorityEngine.resolve(
            activities = entries.values.map { it.activity },
            currentState = stateManager.state.value,
            pinnedId = pinnedId,
            sequenceById = entries.mapValues { it.value.sequence }
        )
        publishLocked(resolution)
    }

    private fun syncStateLocked() {
        val resolution = PriorityEngine.resolve(
            activities = entries.values.map { it.activity },
            currentState = stateManager.state.value,
            pinnedId = pinnedId,
            sequenceById = entries.mapValues { it.value.sequence }
        )
        publishLocked(resolution)
        if (stateManager.state.value is IslandState.Hidden) return

        val target = resolution.primary
        if (target != null) {
            stateManager.presentActivity(target)
        } else {
            stateManager.clearActivity()
        }
    }

    private fun publishLocked(resolution: PriorityResolution) {
        _activeActivities.value = resolution.ordered
        _secondaryActivity.value = resolution.secondary
    }

    companion object {
        const val DEFAULT_TRANSIENT_DURATION_MS = 2_500L
        private const val APP_PROVIDER_ID = "morphix-app"
    }
}
