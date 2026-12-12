package com.morphix.app.providers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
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

object RingerModeMapper {
    const val ACTIVITY_ID = "ringer-mode"

    fun map(mode: Int): IslandActivity? {
        val (title, badge, glyph) = when (mode) {
            AudioManager.RINGER_MODE_SILENT -> Triple("Silent mode on", "Silent", IslandGlyph.BELL_OFF)
            AudioManager.RINGER_MODE_VIBRATE -> Triple("Vibrate mode on", "Vibrate", IslandGlyph.VIBRATE)
            AudioManager.RINGER_MODE_NORMAL -> Triple("Ringer on", "Ring", IslandGlyph.BELL)
            else -> return null
        }
        return IslandActivity(
            id = ACTIVITY_ID,
            category = ActivityCategory.SYSTEM,
            title = title,
            subtitle = "Tap to open sound settings",
            compactBadge = badge,
            priority = IslandPriority.SYSTEM_ALERT,
            isTransient = true,
            glyph = glyph,
            tone = if (mode == AudioManager.RINGER_MODE_NORMAL) IslandTone.ACCENT else IslandTone.NEGATIVE
        )
    }
}

/** Briefly confirms changes between ring, vibrate and silent. */
class RingerModeProvider(context: Context) : ActivityProvider {

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(AudioManager::class.java)

    override val id: String = "ringer"
    override val category: ActivityCategory = ActivityCategory.SYSTEM
    override val requiredPermission: String? = null
    override val isAvailable: StateFlow<Boolean> = MutableStateFlow(true).asStateFlow()

    private val _events = MutableSharedFlow<ProviderEvent>(extraBufferCapacity = 8)
    override val events: Flow<ProviderEvent> = _events.asSharedFlow()

    private var receiver: BroadcastReceiver? = null
    private var lastMode: Int = AudioManager.RINGER_MODE_NORMAL

    override fun start() {
        if (receiver != null) return
        lastMode = audioManager.ringerMode
        val modeReceiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                // Sticky broadcast: the first delivery repeats the current mode, so compare.
                val mode = audioManager.ringerMode
                if (mode == lastMode) return
                lastMode = mode
                RingerModeMapper.map(mode)?.let { _events.tryEmit(ProviderEvent.ActivityUpdated(it)) }
            }
        }
        ContextCompat.registerReceiver(
            appContext,
            modeReceiver,
            IntentFilter(AudioManager.RINGER_MODE_CHANGED_ACTION),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        receiver = modeReceiver
    }

    override fun stop() {
        receiver?.let { runCatching { appContext.unregisterReceiver(it) } }
        receiver = null
    }
}
