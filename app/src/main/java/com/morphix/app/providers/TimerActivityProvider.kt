package com.morphix.app.providers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.content.ContextCompat
import com.morphix.app.island.ActivityCategory
import com.morphix.app.island.ActivityProvider
import com.morphix.app.island.IslandActivity
import com.morphix.app.island.IslandPriority
import com.morphix.app.island.IslandTone
import com.morphix.app.island.ProviderEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Own timer and stopwatch provider backed by [SystemClock.elapsedRealtime].
 * Pauses display ticks when screen turns off and recomputes exact time on SCREEN_ON.
 */
object TimerActivityProvider : ActivityProvider {

    const val ACTIVITY_ID = "morphix-timer"

    override val id: String = "timer"
    override val category: ActivityCategory = ActivityCategory.TIMER
    override val requiredPermission: String? = null

    private val engine = TimerStopwatchEngine { SystemClock.elapsedRealtime() }

    private val _isAvailable = MutableStateFlow(true)
    override val isAvailable: StateFlow<Boolean> = _isAvailable.asStateFlow()

    private val _events = MutableSharedFlow<ProviderEvent>(
        replay = 1,
        extraBufferCapacity = 16
    )
    override val events: Flow<ProviderEvent> = _events.asSharedFlow()

    private val _snapshot = MutableStateFlow(engine.snapshot())
    val snapshot: StateFlow<TimerSnapshot> = _snapshot.asStateFlow()

    private var appContext: Context? = null
    private var screenReceiver: BroadcastReceiver? = null
    private var tickerScope: CoroutineScope? = null
    private var tickerJob: Job? = null
    private var isScreenInteractive: Boolean = true
    private var runCount: Int = 0

    fun attachContext(context: Context) {
        appContext = context.applicationContext
    }

    override fun start() {
        val ctx = appContext ?: return
        if (tickerScope == null) {
            tickerScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        }
        val pm = ctx.getSystemService(Context.POWER_SERVICE) as? PowerManager
        isScreenInteractive = pm?.isInteractive ?: true

        if (screenReceiver == null) {
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_SCREEN_OFF)
            }
            val receiver = object : BroadcastReceiver() {
                override fun onReceive(context: Context?, intent: Intent?) {
                    when (intent?.action) {
                        Intent.ACTION_SCREEN_OFF -> {
                            isScreenInteractive = false
                            stopTicker()
                        }
                        Intent.ACTION_SCREEN_ON -> {
                            isScreenInteractive = true
                            publishSnapshot()
                            ensureTickerIfNeeded()
                        }
                    }
                }
            }
            ContextCompat.registerReceiver(
                ctx,
                receiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            screenReceiver = receiver
        }

        publishSnapshot()
        ensureTickerIfNeeded()
    }

    override fun stop() {
        stopTicker()
        val ctx = appContext
        val receiver = screenReceiver
        if (ctx != null && receiver != null) {
            runCatching { ctx.unregisterReceiver(receiver) }
        }
        screenReceiver = null
        tickerScope = null
    }

    fun startTimer(durationMs: Long, label: String = "Timer") {
        engine.startTimer(durationMs, label)
        runCount++
        publishSnapshot()
        ensureTickerIfNeeded()
    }

    fun startStopwatch(label: String = "Stopwatch") {
        engine.startStopwatch(label)
        runCount++
        publishSnapshot()
        ensureTickerIfNeeded()
    }

    fun pause() {
        engine.pause()
        stopTicker()
        publishSnapshot()
    }

    fun resume() {
        engine.resume()
        publishSnapshot()
        ensureTickerIfNeeded()
    }

    fun cancel() {
        engine.cancel()
        stopTicker()
        publishSnapshot()
    }

    private fun ensureTickerIfNeeded() {
        val current = engine.snapshot()
        if (!current.isActive || !current.isRunning || !isScreenInteractive) {
            stopTicker()
            return
        }
        if (tickerJob?.isActive == true) return
        val scope = tickerScope ?: return
        tickerJob = scope.launch {
            while (isActive && isScreenInteractive) {
                delay(500L)
                val snap = publishSnapshot()
                if (!snap.isActive || !snap.isRunning) {
                    break
                }
            }
        }
    }

    private fun stopTicker() {
        tickerJob?.cancel()
        tickerJob = null
    }

    private fun publishSnapshot(): TimerSnapshot {
        val snap = engine.snapshot()
        _snapshot.value = snap
        if (!snap.isActive) {
            _events.tryEmit(ProviderEvent.ActivityCleared(ACTIVITY_ID))
        } else {
            val statusText = when {
                snap.isFinished -> "Time's up"
                snap.isPaused -> "Paused"
                snap.mode == ClockMode.TIMER -> "Counting down"
                else -> "Running"
            }
            val title = "${snap.label} · ${snap.formattedTime}"
            _events.tryEmit(
                ProviderEvent.ActivityUpdated(
                    IslandActivity(
                        id = ACTIVITY_ID,
                        category = ActivityCategory.TIMER,
                        title = title,
                        subtitle = statusText,
                        compactBadge = snap.formattedTime,
                        priority = if (snap.isFinished) {
                            IslandPriority.TIMER_FINISHED
                        } else {
                            IslandPriority.TIMER
                        },
                        // A timer swiped away while running must still come back when it finishes.
                        sessionKey = "$runCount-${snap.isFinished}",
                        tone = if (snap.isFinished) IslandTone.NEGATIVE else IslandTone.WARNING
                    )
                )
            )
        }
        return snap
    }
}
