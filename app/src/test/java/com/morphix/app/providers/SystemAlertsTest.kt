package com.morphix.app.providers

import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.BatteryManager
import com.morphix.app.island.IslandGlyph
import com.morphix.app.island.ProviderEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SystemAlertsTest {

    @Test
    fun batteryReportsOnlyPhaseChanges() {
        val detector = BatteryTransitionDetector()
        assertFalse("first reading is a baseline", detector.onPhase(BatteryPhase.CHARGING))
        assertFalse(detector.onPhase(BatteryPhase.CHARGING))
        assertTrue(detector.onPhase(BatteryPhase.CHARGED))
        assertFalse("top-up burst", detector.onPhase(BatteryPhase.CHARGING))
        assertFalse(detector.onPhase(BatteryPhase.CHARGED))
        assertTrue(detector.onPhase(BatteryPhase.NORMAL))
        assertTrue(detector.onPhase(BatteryPhase.CHARGING))
    }

    @Test
    fun lowBatteryIsReportedOnceOnCrossing() {
        val detector = BatteryTransitionDetector()
        fun phase(percent: Int) = BatteryStatusMapper.phaseOf(
            percent, 100, BatteryManager.BATTERY_STATUS_DISCHARGING, 0
        )!!
        assertFalse(detector.onPhase(phase(16)))
        assertTrue(detector.onPhase(phase(15)))
        assertFalse(detector.onPhase(phase(14)))
    }

    @Test
    fun batteryActivitiesAreTransient() {
        val event = BatteryStatusMapper.map(
            50, 100, BatteryManager.BATTERY_STATUS_CHARGING, BatteryManager.BATTERY_PLUGGED_USB
        ) as ProviderEvent.ActivityUpdated
        assertTrue(event.activity.isTransient)
    }

    @Test
    fun ringerModesMapToTransientAlerts() {
        val silent = RingerModeMapper.map(AudioManager.RINGER_MODE_SILENT)!!
        assertEquals("Silent", silent.compactBadge)
        assertEquals(IslandGlyph.BELL_OFF, silent.glyph)
        assertTrue(silent.isTransient)
        assertNull(RingerModeMapper.map(99))
    }

    @Test
    fun headphonesUseDeviceNameOnlyWhenWireless() {
        val buds = AudioDeviceMapper.map(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, "My Buds")!!
        assertEquals("My Buds", buds.title)
        assertTrue(buds.isTransient)
        val wired = AudioDeviceMapper.map(AudioDeviceInfo.TYPE_WIRED_HEADPHONES, "SM-A146B")!!
        assertEquals("Headphones", wired.title)
        assertNull(AudioDeviceMapper.map(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER, "Phone"))
        assertFalse(AudioDeviceMapper.isHeadphones(AudioDeviceInfo.TYPE_BLUETOOTH_SCO))
    }

    @Test
    fun musicPositionAdvancesOnlyWhilePlaying() {
        val playing = MusicSessionState(
            packageName = "p", title = "t", artist = "a", artwork = null, isPlaying = true,
            positionMs = 10_000, durationMs = 12_000, positionUpdatedAtMs = 1_000
        )
        assertEquals(11_000, playing.positionAt(2_000))
        assertEquals("never past the end", 12_000, playing.positionAt(60_000))
        assertEquals(10_000, playing.copy(isPlaying = false).positionAt(60_000))
    }

    @Test
    fun pausedMusicEventuallyExpires() {
        val linger = MusicSessionSelector.PAUSED_LINGER_MS
        assertTrue(MusicSessionSelector.remainingPausedLingerMs(1_000, 1_000) > 0)
        assertTrue(MusicSessionSelector.remainingPausedLingerMs(1_000, 1_000 + linger) <= 0)
    }

    @Test
    fun notificationAlertsSkipSilentProgressAndQuietUpdates() {
        fun process(silent: Boolean = false, progress: Boolean = false, quiet: Boolean = false) =
            NotificationFilter.shouldProcess(
                packageName = "com.example.chat",
                ownPackageName = "com.morphix.app",
                isOngoing = false,
                isGroupSummary = false,
                hasMediaSession = false,
                blockedPackages = emptySet(),
                isSilent = silent,
                isProgress = progress,
                isQuietUpdate = quiet
            )
        assertTrue(process())
        assertFalse(process(silent = true))
        assertFalse(process(progress = true))
        assertFalse(process(quiet = true))
    }
}
