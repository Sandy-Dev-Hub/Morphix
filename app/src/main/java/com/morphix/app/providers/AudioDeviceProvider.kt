package com.morphix.app.providers

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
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

object AudioDeviceMapper {
    const val ACTIVITY_ID = "audio-device"

    private val wireless = setOf(
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
        AudioDeviceInfo.TYPE_HEARING_AID,
        26 // TYPE_BLE_HEADSET, API 31
    )
    private val wired = setOf(
        AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
        AudioDeviceInfo.TYPE_WIRED_HEADSET,
        AudioDeviceInfo.TYPE_USB_HEADSET
    )

    /** Bluetooth call audio (SCO) is left out: it is a second entry for the same headset. */
    fun isHeadphones(type: Int): Boolean = type in wireless || type in wired

    fun map(type: Int, productName: String?): IslandActivity? {
        if (!isHeadphones(type)) return null
        val isWireless = type in wireless
        // For wired outputs Android reports the phone's own model name, which would mislead.
        val name = productName?.trim()?.takeIf { isWireless && it.isNotEmpty() } ?: "Headphones"
        return IslandActivity(
            id = ACTIVITY_ID,
            category = ActivityCategory.BLUETOOTH,
            title = name,
            subtitle = if (isWireless) "Connected · Bluetooth" else "Connected · Wired",
            compactBadge = "On",
            priority = IslandPriority.SYSTEM_ALERT,
            isTransient = true,
            glyph = IslandGlyph.HEADPHONES,
            tone = IslandTone.POSITIVE
        )
    }
}

/**
 * Briefly confirms a headphone connection. Uses [AudioManager] routing callbacks, which need no
 * Bluetooth permission. Headset battery level has no public API, so it is not shown.
 */
class AudioDeviceProvider(context: Context) : ActivityProvider {

    private val audioManager =
        context.applicationContext.getSystemService(AudioManager::class.java)

    override val id: String = "audio-device"
    override val category: ActivityCategory = ActivityCategory.BLUETOOTH
    override val requiredPermission: String? = null
    override val isAvailable: StateFlow<Boolean> = MutableStateFlow(true).asStateFlow()

    private val _events = MutableSharedFlow<ProviderEvent>(extraBufferCapacity = 8)
    override val events: Flow<ProviderEvent> = _events.asSharedFlow()

    private val connected = mutableSetOf<Int>()
    private var callback: AudioDeviceCallback? = null

    override fun start() {
        if (callback != null) return
        // Registering replays every connected device, so record the current ones first.
        connected.clear()
        audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            .filter { AudioDeviceMapper.isHeadphones(it.type) }
            .mapTo(connected) { it.id }

        val deviceCallback = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(added: Array<out AudioDeviceInfo>) {
                added.filter { it.isSink && AudioDeviceMapper.isHeadphones(it.type) }
                    .filter { connected.add(it.id) }
                    .firstNotNullOfOrNull { AudioDeviceMapper.map(it.type, it.productName?.toString()) }
                    ?.let { _events.tryEmit(ProviderEvent.ActivityUpdated(it)) }
            }

            override fun onAudioDevicesRemoved(removed: Array<out AudioDeviceInfo>) {
                val wasConnected = removed.count { connected.remove(it.id) } > 0
                if (wasConnected && connected.isEmpty()) {
                    _events.tryEmit(ProviderEvent.ActivityCleared(AudioDeviceMapper.ACTIVITY_ID))
                }
            }
        }
        audioManager.registerAudioDeviceCallback(deviceCallback, Handler(Looper.getMainLooper()))
        callback = deviceCallback
    }

    override fun stop() {
        callback?.let { audioManager.unregisterAudioDeviceCallback(it) }
        callback = null
    }
}
