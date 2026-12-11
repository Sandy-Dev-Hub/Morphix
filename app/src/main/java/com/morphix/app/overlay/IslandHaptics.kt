package com.morphix.app.overlay

import android.content.Context
import android.media.AudioAttributes
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.HapticFeedbackConstants
import android.view.View

enum class IslandHapticEvent {
    TAP,
    LONG_PRESS,
    SWIPE
}

/**
 * Tactile feedback helper that respects the user's haptics toggle.
 * Uses VibrationAttributes.USAGE_TOUCH (API 33+) / AudioAttributes.USAGE_ASSISTANCE_SONIFICATION
 * so touch haptics work reliably from the overlay service on Android 13–15.
 */
object IslandHaptics {

    fun constantFor(event: IslandHapticEvent): Int = when (event) {
        IslandHapticEvent.TAP -> HapticFeedbackConstants.CLOCK_TICK
        IslandHapticEvent.LONG_PRESS -> HapticFeedbackConstants.LONG_PRESS
        IslandHapticEvent.SWIPE -> HapticFeedbackConstants.CONTEXT_CLICK
    }

    fun durationMsFor(event: IslandHapticEvent): Long = when (event) {
        IslandHapticEvent.TAP -> 28L
        IslandHapticEvent.LONG_PRESS -> 48L
        IslandHapticEvent.SWIPE -> 32L
    }

    fun perform(
        view: View?,
        enabled: Boolean,
        event: IslandHapticEvent
    ): Boolean {
        if (!enabled || view == null) return false
        val vibrated = vibrateContext(view.context, event)
        if (!vibrated) {
            return view.performHapticFeedback(
                constantFor(event),
                HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING
            )
        }
        return true
    }

    private fun vibrateContext(context: Context, event: IslandHapticEvent): Boolean {
        return runCatching {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            } ?: return false

            if (!vibrator.hasVibrator()) return false
            val effect = VibrationEffect.createOneShot(
                durationMsFor(event),
                VibrationEffect.DEFAULT_AMPLITUDE
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val attrs = VibrationAttributes.Builder()
                    .setUsage(VibrationAttributes.USAGE_TOUCH)
                    .build()
                vibrator.vibrate(effect, attrs)
            } else {
                @Suppress("DEPRECATION")
                val audioAttrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
                @Suppress("DEPRECATION")
                vibrator.vibrate(effect, audioAttrs)
            }
            true
        }.getOrDefault(false)
    }
}
