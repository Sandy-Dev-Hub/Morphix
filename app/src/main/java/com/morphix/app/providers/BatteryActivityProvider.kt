package com.morphix.app.providers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import androidx.core.content.ContextCompat
import com.morphix.app.island.ActivityCategory
import com.morphix.app.island.ActivityProvider
import com.morphix.app.island.IslandActivity
import com.morphix.app.island.IslandGlyph
import com.morphix.app.island.IslandPriority
import com.morphix.app.island.IslandTone
import com.morphix.app.island.ProviderEvent
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.roundToInt

/**
 * Pure-Kotlin mapper from Android BatteryManager fields to [ProviderEvent].
 */
object BatteryStatusMapper {

    const val ACTIVITY_ID = "battery-status"
    const val LOW_BATTERY_THRESHOLD = 15

    fun map(
        level: Int,
        scale: Int,
        status: Int,
        plugged: Int
    ): ProviderEvent {
        if (level < 0 || scale <= 0) {
            return ProviderEvent.ActivityCleared(ACTIVITY_ID)
        }
        val percent = ((level * 100f) / scale).roundToInt().coerceIn(0, 100)
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL ||
            plugged > 0

        return when {
            isCharging -> {
                val title = if (percent >= 100 || status == BatteryManager.BATTERY_STATUS_FULL) {
                    "Charged · $percent%"
                } else {
                    "Charging · $percent%"
                }
                val source = when (plugged) {
                    BatteryManager.BATTERY_PLUGGED_AC -> "AC Charger"
                    BatteryManager.BATTERY_PLUGGED_USB -> "USB Power"
                    BatteryManager.BATTERY_PLUGGED_WIRELESS -> "Wireless Charging"
                    else -> "Power Connected"
                }
                ProviderEvent.ActivityUpdated(
                    IslandActivity(
                        id = ACTIVITY_ID,
                        category = ActivityCategory.BATTERY,
                        title = title,
                        subtitle = source,
                        compactBadge = "$percent%",
                        priority = IslandPriority.SYSTEM_ALERT,
                        isTransient = true,
                        glyph = IslandGlyph.BOLT,
                        tone = IslandTone.POSITIVE
                    )
                )
            }

            percent <= LOW_BATTERY_THRESHOLD -> {
                ProviderEvent.ActivityUpdated(
                    IslandActivity(
                        id = ACTIVITY_ID,
                        category = ActivityCategory.BATTERY,
                        title = "Low Battery · $percent%",
                        subtitle = "Connect charger soon",
                        compactBadge = "$percent%",
                        priority = IslandPriority.LOW_BATTERY,
                        isTransient = true,
                        glyph = IslandGlyph.BATTERY,
                        tone = IslandTone.NEGATIVE
                    )
                )
            }

            else -> ProviderEvent.ActivityCleared(ACTIVITY_ID)
        }
    }

    fun phaseOf(level: Int, scale: Int, status: Int, plugged: Int): BatteryPhase? {
        if (level < 0 || scale <= 0) return null
        val percent = ((level * 100f) / scale).roundToInt().coerceIn(0, 100)
        val full = status == BatteryManager.BATTERY_STATUS_FULL
        val charging = plugged > 0 || full || status == BatteryManager.BATTERY_STATUS_CHARGING
        return when {
            charging && (full || percent >= 100) -> BatteryPhase.CHARGED
            charging -> BatteryPhase.CHARGING
            percent <= LOW_BATTERY_THRESHOLD -> BatteryPhase.LOW
            else -> BatteryPhase.NORMAL
        }
    }
}

enum class BatteryPhase { NORMAL, LOW, CHARGING, CHARGED }

/**
 * Turns the continuous battery broadcast into one signal per phase change, so charging is
 * confirmed when power is connected rather than shown for as long as the cable is in.
 */
class BatteryTransitionDetector {
    private var last: BatteryPhase? = null

    /** Returns true when [phase] is a change to report. The first reading is only a baseline. */
    fun onPhase(phase: BatteryPhase): Boolean {
        val previous = last
        // Chargers top a full battery up in short bursts; that is not a new connection.
        if (previous == BatteryPhase.CHARGED && phase == BatteryPhase.CHARGING) return false
        last = phase
        return previous != null && previous != phase
    }

    fun reset() {
        last = null
    }
}

/**
 * Broadcast-driven battery and charging provider (no polling).
 */
class BatteryActivityProvider(
    context: Context
) : ActivityProvider {

    private val appContext = context.applicationContext

    override val id: String = "battery"
    override val category: ActivityCategory = ActivityCategory.BATTERY
    override val requiredPermission: String? = null

    private val _isAvailable = MutableStateFlow(true)
    override val isAvailable: StateFlow<Boolean> = _isAvailable.asStateFlow()

    private val _events = MutableSharedFlow<ProviderEvent>(
        replay = 1,
        extraBufferCapacity = 8
    )
    override val events: Flow<ProviderEvent> = _events.asSharedFlow()

    private var receiver: BroadcastReceiver? = null
    private val transitions = BatteryTransitionDetector()

    override fun start() {
        if (receiver != null) return
        transitions.reset()
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
        }
        val batteryReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                when (intent?.action) {
                    Intent.ACTION_BATTERY_CHANGED -> emitFromBatteryIntent(intent)
                    Intent.ACTION_POWER_CONNECTED,
                    Intent.ACTION_POWER_DISCONNECTED -> {
                        val sticky = appContext.registerReceiver(
                            null,
                            IntentFilter(Intent.ACTION_BATTERY_CHANGED)
                        )
                        if (sticky != null) {
                            emitFromBatteryIntent(sticky)
                        }
                    }
                }
            }
        }
        val sticky = ContextCompat.registerReceiver(
            appContext,
            batteryReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        receiver = batteryReceiver
        if (sticky != null) {
            emitFromBatteryIntent(sticky)
        }
    }

    override fun stop() {
        val current = receiver ?: return
        runCatching { appContext.unregisterReceiver(current) }
        receiver = null
    }

    private fun emitFromBatteryIntent(intent: Intent) {
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
        val phase = BatteryStatusMapper.phaseOf(level, scale, status, plugged) ?: return
        if (transitions.onPhase(phase)) {
            _events.tryEmit(BatteryStatusMapper.map(level, scale, status, plugged))
        }
    }
}
