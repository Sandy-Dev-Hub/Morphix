package com.morphix.app.providers

import android.os.BatteryManager
import com.morphix.app.island.ActivityCategory
import com.morphix.app.island.ProviderEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BatteryStatusMapperTest {

    @Test
    fun chargingMapsToBatteryActivityWithPercentageAndSource() {
        val event = BatteryStatusMapper.map(
            level = 78,
            scale = 100,
            status = BatteryManager.BATTERY_STATUS_CHARGING,
            plugged = BatteryManager.BATTERY_PLUGGED_AC
        )

        assertTrue(event is ProviderEvent.ActivityUpdated)
        val activity = (event as ProviderEvent.ActivityUpdated).activity
        assertEquals(ActivityCategory.BATTERY, activity.category)
        assertEquals("Charging · 78%", activity.title)
        assertEquals("AC Charger", activity.subtitle)
        assertEquals("78%", activity.compactBadge)
    }

    @Test
    fun fullBatteryMapsToCharged() {
        val event = BatteryStatusMapper.map(
            level = 100,
            scale = 100,
            status = BatteryManager.BATTERY_STATUS_FULL,
            plugged = BatteryManager.BATTERY_PLUGGED_USB
        )

        assertTrue(event is ProviderEvent.ActivityUpdated)
        val activity = (event as ProviderEvent.ActivityUpdated).activity
        assertEquals("Charged · 100%", activity.title)
        assertEquals("USB Power", activity.subtitle)
    }

    @Test
    fun unpluggedAboveThresholdClearsActivity() {
        val event = BatteryStatusMapper.map(
            level = 64,
            scale = 100,
            status = BatteryManager.BATTERY_STATUS_DISCHARGING,
            plugged = 0
        )

        assertEquals(ProviderEvent.ActivityCleared(BatteryStatusMapper.ACTIVITY_ID), event)
    }

    @Test
    fun lowBatteryUnpluggedMapsToLowBatteryAlert() {
        val event = BatteryStatusMapper.map(
            level = 12,
            scale = 100,
            status = BatteryManager.BATTERY_STATUS_DISCHARGING,
            plugged = 0
        )

        assertTrue(event is ProviderEvent.ActivityUpdated)
        val activity = (event as ProviderEvent.ActivityUpdated).activity
        assertEquals("Low Battery · 12%", activity.title)
        assertEquals("12%", activity.compactBadge)
    }
}
