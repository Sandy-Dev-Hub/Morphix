package com.morphix.app.overlay

import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.morphix.app.settings.AnimationPreset

enum class AnimationSpeed(val label: String, val stiffnessMultiplier: Float) {
    SLOW("0.7x", 0.55f),
    NORMAL("1.0x", 1.0f),
    FAST("1.5x", 2.0f)
}

/**
 * Reusable spring motion configuration for Morphix island transitions.
 */
@Stable
data class IslandMotionConfig(
    val stiffness: Float = DEFAULT_STIFFNESS,
    val dampingRatio: Float = DEFAULT_DAMPING_RATIO,
    val reducedMotion: Boolean = false
) {
    fun clamped(): IslandMotionConfig = copy(
        stiffness = stiffness.coerceIn(MIN_STIFFNESS, MAX_STIFFNESS),
        dampingRatio = dampingRatio.coerceIn(MIN_DAMPING_RATIO, MAX_DAMPING_RATIO)
    )

    fun withSpeed(speed: AnimationSpeed, reducedMotion: Boolean = this.reducedMotion): IslandMotionConfig {
        if (reducedMotion) {
            return copy(reducedMotion = true)
        }
        val scaledStiffness = (stiffness * speed.stiffnessMultiplier)
            .coerceIn(MIN_EFFECTIVE_STIFFNESS, MAX_EFFECTIVE_STIFFNESS)
        return copy(stiffness = scaledStiffness, reducedMotion = false)
    }

    fun <T> springSpec(visibilityThreshold: T? = null): SpringSpec<T> {
        return spring(
            dampingRatio = dampingRatio.coerceIn(MIN_DAMPING_RATIO, MAX_DAMPING_RATIO),
            stiffness = stiffness.coerceIn(MIN_EFFECTIVE_STIFFNESS, MAX_EFFECTIVE_STIFFNESS),
            visibilityThreshold = visibilityThreshold
        )
    }

    companion object {
        const val MIN_STIFFNESS = 150f
        const val MAX_STIFFNESS = 1200f
        const val MIN_EFFECTIVE_STIFFNESS = 80f
        const val MAX_EFFECTIVE_STIFFNESS = 2400f
        const val MIN_DAMPING_RATIO = 0.50f
        const val MAX_DAMPING_RATIO = 1.00f

        const val DEFAULT_STIFFNESS = Spring.StiffnessMediumLow // 400f
        const val DEFAULT_DAMPING_RATIO = Spring.DampingRatioMediumBouncy

        fun fromPreset(preset: AnimationPreset): IslandMotionConfig = when (preset) {
            AnimationPreset.SNAPPY -> IslandMotionConfig(
                stiffness = 750f,
                dampingRatio = 0.88f
            )
            AnimationPreset.BALANCED -> IslandMotionConfig(
                stiffness = 420f,
                dampingRatio = 0.68f
            )
            AnimationPreset.GENTLE -> IslandMotionConfig(
                stiffness = 240f,
                dampingRatio = 0.78f
            )
        }
    }
}

data class IslandGeometry(
    val widthDp: Float,
    val heightDp: Float,
    val cornerRadiusDp: Float
)

data class IslandContentChoreography(
    val compactAlpha: Float,
    val compactScale: Float,
    val expandedAlpha: Float,
    val expandedScale: Float
)

/**
 * Coordinates compact and expanded content fade/scale directly with [progress] (0f..1f)
 * so compact and expanded content never overlap or clip during morphing.
 */
fun calculateContentChoreography(progress: Float): IslandContentChoreography {
    val compactAlpha = ((0.35f - progress) / 0.35f).coerceIn(0f, 1f)
    val compactScale = (0.88f + 0.12f * compactAlpha).coerceIn(0.88f, 1f)
    val expandedAlpha = ((progress - 0.38f) / 0.62f).coerceIn(0f, 1f)
    val expandedScale = (0.90f + 0.10f * expandedAlpha).coerceIn(0.90f, 1f)
    return IslandContentChoreography(
        compactAlpha = compactAlpha,
        compactScale = compactScale,
        expandedAlpha = expandedAlpha,
        expandedScale = expandedScale
    )
}

/**
 * Computes interpolated island size and corner radius from a single morph progress (0f..1f),
 * keeping width, height, and corner radius synchronized and safely positive during spring overshoot.
 */
fun interpolateIslandGeometry(
    compact: IslandGeometry,
    expanded: IslandGeometry,
    progress: Float
): IslandGeometry {
    val w = (compact.widthDp + (expanded.widthDp - compact.widthDp) * progress).coerceAtLeast(16f)
    val h = (compact.heightDp + (expanded.heightDp - compact.heightDp) * progress).coerceAtLeast(16f)
    val maxCorner = h / 2f
    val r = (compact.cornerRadiusDp + (expanded.cornerRadiusDp - compact.cornerRadiusDp) * progress)
        .coerceIn(2f, maxCorner.coerceAtLeast(2f))
    return IslandGeometry(widthDp = w, heightDp = h, cornerRadiusDp = r)
}

fun isSystemReducedMotion(context: Context): Boolean {
    return runCatching {
        val scale = Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f
        )
        scale == 0f
    }.getOrDefault(false)
}

@Composable
fun rememberSystemReducedMotion(): State<Boolean> {
    val context = LocalContext.current
    val reducedState = remember(context) {
        mutableStateOf(isSystemReducedMotion(context))
    }

    DisposableEffect(context) {
        val uri = Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE)
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                reducedState.value = isSystemReducedMotion(context)
            }
        }
        runCatching {
            context.contentResolver.registerContentObserver(uri, false, observer)
        }
        onDispose {
            runCatching {
                context.contentResolver.unregisterContentObserver(observer)
            }
        }
    }

    return reducedState
}

/**
 * Shared interruptible morph progress driver (0f = compact, 1f = expanded).
 * Uses Animatable so mid-flight interruptions preserve velocity without jumping,
 * and snaps immediately when [IslandMotionConfig.reducedMotion] is enabled.
 */
@Composable
fun rememberIslandMorphProgress(
    targetExpanded: Boolean,
    motionConfig: IslandMotionConfig
): Animatable<Float, *> {
    val progress = remember { Animatable(if (targetExpanded) 1f else 0f) }

    LaunchedEffect(targetExpanded, motionConfig) {
        val target = if (targetExpanded) 1f else 0f
        if (motionConfig.reducedMotion) {
            progress.animateTo(targetValue = target, animationSpec = snap())
        } else {
            progress.animateTo(
                targetValue = target,
                animationSpec = motionConfig.springSpec(visibilityThreshold = 0.001f)
            )
        }
    }

    return progress
}

fun IslandGeometry.widthAsDp(): Dp = widthDp.dp
fun IslandGeometry.heightAsDp(): Dp = heightDp.dp
fun IslandGeometry.cornerAsDp(): Dp = cornerRadiusDp.dp
