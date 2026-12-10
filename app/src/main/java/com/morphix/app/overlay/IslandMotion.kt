package com.morphix.app.overlay

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.morphix.app.settings.AnimationPreset

/**
 * Reusable spring motion configuration for Morphix island transitions.
 */
@Stable
data class IslandMotionConfig(
    val stiffness: Float = DEFAULT_STIFFNESS,
    val dampingRatio: Float = DEFAULT_DAMPING_RATIO
) {
    fun clamped(): IslandMotionConfig = copy(
        stiffness = stiffness.coerceIn(MIN_STIFFNESS, MAX_STIFFNESS),
        dampingRatio = dampingRatio.coerceIn(MIN_DAMPING_RATIO, MAX_DAMPING_RATIO)
    )

    fun <T> springSpec(visibilityThreshold: T? = null): SpringSpec<T> {
        val safe = clamped()
        return spring(
            dampingRatio = safe.dampingRatio,
            stiffness = safe.stiffness,
            visibilityThreshold = visibilityThreshold
        )
    }

    companion object {
        const val MIN_STIFFNESS = 150f
        const val MAX_STIFFNESS = 1200f
        const val MIN_DAMPING_RATIO = 0.50f
        const val MAX_DAMPING_RATIO = 1.00f

        const val DEFAULT_STIFFNESS = Spring.StiffnessMediumLow // 400f
        const val DEFAULT_DAMPING_RATIO = Spring.DampingRatioMediumBouncy // 0.5f -> clamped/balanced 0.65f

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

/**
 * Shared interruptible morph progress driver (0f = compact, 1f = expanded).
 * Uses Animatable so mid-flight interruptions preserve velocity without jumping.
 */
@Composable
fun rememberIslandMorphProgress(
    targetExpanded: Boolean,
    motionConfig: IslandMotionConfig
): Animatable<Float, *> {
    val progress = remember { Animatable(if (targetExpanded) 1f else 0f) }

    LaunchedEffect(targetExpanded, motionConfig) {
        val target = if (targetExpanded) 1f else 0f
        progress.animateTo(
            targetValue = target,
            animationSpec = motionConfig.springSpec(visibilityThreshold = 0.001f)
        )
    }

    return progress
}

fun IslandGeometry.widthAsDp(): Dp = widthDp.dp
fun IslandGeometry.heightAsDp(): Dp = heightDp.dp
fun IslandGeometry.cornerAsDp(): Dp = cornerRadiusDp.dp
