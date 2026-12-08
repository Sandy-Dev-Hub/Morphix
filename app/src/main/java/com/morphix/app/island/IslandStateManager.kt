package com.morphix.app.island

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

sealed class TransitionResult {
    data object Allowed : TransitionResult()
    data class Blocked(val reason: String) : TransitionResult()
}

/**
 * Single source of truth for the island's lifecycle and visual state.
 */
class IslandStateManager(
    initialState: IslandState = IslandState.Hidden
) {
    private val lock = Any()
    private val _state = MutableStateFlow(initialState)
    val state: StateFlow<IslandState> = _state.asStateFlow()

    fun transitionTo(target: IslandState): TransitionResult = synchronized(lock) {
        val current = _state.value
        val result = validateTransition(current, target)
        if (result is TransitionResult.Allowed) {
            _state.value = target
        }
        result
    }

    fun show(): TransitionResult = transitionTo(IslandState.Idle)

    fun hide(): TransitionResult = transitionTo(IslandState.Hidden)

    fun presentActivity(activity: IslandActivity): TransitionResult = synchronized(lock) {
        when (val current = _state.value) {
            is IslandState.Expanded -> transitionTo(IslandState.Expanded(activity))
            else -> transitionTo(IslandState.Compact(activity))
        }
    }

    fun clearActivity(): TransitionResult = transitionTo(IslandState.Idle)

    fun expand(): TransitionResult = synchronized(lock) {
        when (val current = _state.value) {
            is IslandState.Compact -> transitionTo(IslandState.Expanded(current.activity))
            is IslandState.Expanded -> TransitionResult.Allowed
            else -> TransitionResult.Blocked("Cannot expand from $current without an active Compact activity")
        }
    }

    fun collapse(): TransitionResult = synchronized(lock) {
        when (val current = _state.value) {
            is IslandState.Expanded -> transitionTo(IslandState.Compact(current.activity))
            is IslandState.Compact -> TransitionResult.Allowed
            else -> TransitionResult.Blocked("Cannot collapse from $current")
        }
    }

    fun beginTransition(target: IslandState): TransitionResult = synchronized(lock) {
        val current = _state.value
        if (target is IslandState.Transitioning) {
            return TransitionResult.Blocked("Cannot nest Transitioning states")
        }
        val underlying = validateTransition(current, target)
        if (underlying is TransitionResult.Blocked) {
            return underlying
        }
        _state.value = IslandState.Transitioning(from = current, to = target)
        TransitionResult.Allowed
    }

    fun completeTransition(): TransitionResult = synchronized(lock) {
        val current = _state.value
        if (current !is IslandState.Transitioning) {
            return TransitionResult.Blocked("Not currently in Transitioning state (current=$current)")
        }
        _state.value = current.to
        TransitionResult.Allowed
    }

    companion object {
        fun validateTransition(from: IslandState, to: IslandState): TransitionResult {
            if (from == to) return TransitionResult.Allowed
            if (to is IslandState.Hidden) return TransitionResult.Allowed

            return when (from) {
                IslandState.Hidden -> when (to) {
                    IslandState.Idle -> TransitionResult.Allowed
                    is IslandState.Transitioning -> validateTransition(from, to.to)
                    is IslandState.Compact,
                    is IslandState.Expanded -> TransitionResult.Blocked(
                        "Cannot show activity ($to) while island is Hidden; transition to Idle first"
                    )
                    IslandState.Hidden -> TransitionResult.Allowed
                }

                IslandState.Idle -> when (to) {
                    IslandState.Idle,
                    is IslandState.Compact -> TransitionResult.Allowed
                    is IslandState.Expanded -> TransitionResult.Blocked(
                        "Cannot transition directly from Idle to Expanded without an active Compact state"
                    )
                    is IslandState.Transitioning -> validateTransition(from, to.to)
                    IslandState.Hidden -> TransitionResult.Allowed
                }

                is IslandState.Compact -> when (to) {
                    IslandState.Idle,
                    is IslandState.Compact,
                    is IslandState.Expanded -> TransitionResult.Allowed
                    is IslandState.Transitioning -> validateTransition(from, to.to)
                    IslandState.Hidden -> TransitionResult.Allowed
                }

                is IslandState.Expanded -> when (to) {
                    IslandState.Idle,
                    is IslandState.Compact,
                    is IslandState.Expanded -> TransitionResult.Allowed
                    is IslandState.Transitioning -> validateTransition(from, to.to)
                    IslandState.Hidden -> TransitionResult.Allowed
                }

                is IslandState.Transitioning -> when (to) {
                    from.to -> TransitionResult.Allowed
                    else -> TransitionResult.Blocked(
                        "Cannot transition to $to while transitioning from ${from.from} to ${from.to}"
                    )
                }
            }
        }
    }
}
