package com.morphix.app.providers

import java.util.Locale

enum class ClockMode {
    TIMER,
    STOPWATCH
}

data class TimerSnapshot(
    val mode: ClockMode,
    val label: String,
    val displayMs: Long,
    val isActive: Boolean,
    val isRunning: Boolean,
    val isPaused: Boolean,
    val isFinished: Boolean
) {
    val formattedTime: String
        get() = TimerStopwatchEngine.formatDuration(displayMs)
}

/**
 * Monotonic-clock timer and stopwatch engine.
 * Uses [clockMs] (SystemClock.elapsedRealtime in production) so elapsed/remaining time
 * stays accurate across screen-off and deep sleep without background polling.
 */
class TimerStopwatchEngine(
    private val clockMs: () -> Long
) {
    private val lock = Any()

    private var mode: ClockMode = ClockMode.TIMER
    private var label: String = "Timer"
    private var isActive: Boolean = false
    private var isRunning: Boolean = false

    // Timer fields
    private var endAtMs: Long = 0L
    private var pausedRemainingMs: Long = 0L

    // Stopwatch fields
    private var startedAtMs: Long = 0L
    private var accumulatedMs: Long = 0L

    fun startTimer(durationMs: Long, label: String = "Timer"): TimerSnapshot = synchronized(lock) {
        val safeDuration = durationMs.coerceAtLeast(1000L)
        val now = clockMs()
        this.mode = ClockMode.TIMER
        this.label = label
        this.isActive = true
        this.isRunning = true
        this.endAtMs = now + safeDuration
        this.pausedRemainingMs = safeDuration
        snapshotLocked(now)
    }

    fun startStopwatch(label: String = "Stopwatch"): TimerSnapshot = synchronized(lock) {
        val now = clockMs()
        this.mode = ClockMode.STOPWATCH
        this.label = label
        this.isActive = true
        this.isRunning = true
        this.startedAtMs = now
        this.accumulatedMs = 0L
        snapshotLocked(now)
    }

    fun pause(): TimerSnapshot? = synchronized(lock) {
        if (!isActive || !isRunning) return null
        val now = clockMs()
        if (mode == ClockMode.TIMER) {
            pausedRemainingMs = (endAtMs - now).coerceAtLeast(0L)
        } else {
            accumulatedMs += (now - startedAtMs).coerceAtLeast(0L)
        }
        isRunning = false
        snapshotLocked(now)
    }

    fun resume(): TimerSnapshot? = synchronized(lock) {
        if (!isActive || isRunning) return null
        val now = clockMs()
        if (mode == ClockMode.TIMER) {
            if (pausedRemainingMs <= 0L) return snapshotLocked(now)
            endAtMs = now + pausedRemainingMs
        } else {
            startedAtMs = now
        }
        isRunning = true
        snapshotLocked(now)
    }

    fun cancel(): TimerSnapshot = synchronized(lock) {
        isActive = false
        isRunning = false
        pausedRemainingMs = 0L
        accumulatedMs = 0L
        endAtMs = 0L
        startedAtMs = 0L
        snapshotLocked(clockMs())
    }

    fun snapshot(nowMs: Long = clockMs()): TimerSnapshot = synchronized(lock) {
        snapshotLocked(nowMs)
    }

    private fun snapshotLocked(nowMs: Long): TimerSnapshot {
        if (!isActive) {
            return TimerSnapshot(
                mode = mode,
                label = label,
                displayMs = 0L,
                isActive = false,
                isRunning = false,
                isPaused = false,
                isFinished = false
            )
        }

        return if (mode == ClockMode.TIMER) {
            val remaining = if (isRunning) {
                (endAtMs - nowMs).coerceAtLeast(0L)
            } else {
                pausedRemainingMs.coerceAtLeast(0L)
            }
            val finished = remaining == 0L
            if (finished) {
                isRunning = false
                pausedRemainingMs = 0L
            }
            TimerSnapshot(
                mode = ClockMode.TIMER,
                label = label,
                displayMs = remaining,
                isActive = true,
                isRunning = isRunning && !finished,
                isPaused = !isRunning && !finished,
                isFinished = finished
            )
        } else {
            val elapsed = if (isRunning) {
                accumulatedMs + (nowMs - startedAtMs).coerceAtLeast(0L)
            } else {
                accumulatedMs
            }
            TimerSnapshot(
                mode = ClockMode.STOPWATCH,
                label = label,
                displayMs = elapsed,
                isActive = true,
                isRunning = isRunning,
                isPaused = !isRunning,
                isFinished = false
            )
        }
    }

    companion object {
        fun formatDuration(ms: Long): String {
            val totalSeconds = (ms.coerceAtLeast(0L) + 999L) / 1000L
            val hours = totalSeconds / 3600L
            val minutes = (totalSeconds % 3600L) / 60L
            val seconds = totalSeconds % 60L
            return if (hours > 0) {
                String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
            } else {
                String.format(Locale.US, "%02d:%02d", minutes, seconds)
            }
        }
    }
}
