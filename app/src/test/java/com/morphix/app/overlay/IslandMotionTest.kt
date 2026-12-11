package com.morphix.app.overlay

import com.morphix.app.settings.AnimationPreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class IslandMotionTest {

    private val compact = IslandGeometry(widthDp = 126f, heightDp = 34f, cornerRadiusDp = 17f)
    private val expanded = IslandGeometry(widthDp = 336f, heightDp = 148f, cornerRadiusDp = 28f)

    @Test
    fun motionConfigClampsExtremeValues() {
        val extreme = IslandMotionConfig(stiffness = 5000f, dampingRatio = 0.1f).clamped()
        assertEquals(IslandMotionConfig.MAX_STIFFNESS, extreme.stiffness)
        assertEquals(IslandMotionConfig.MIN_DAMPING_RATIO, extreme.dampingRatio)
    }

    @Test
    fun presetsProduceDistinctOrderedStiffness() {
        val snappy = IslandMotionConfig.fromPreset(AnimationPreset.SNAPPY)
        val balanced = IslandMotionConfig.fromPreset(AnimationPreset.BALANCED)
        val gentle = IslandMotionConfig.fromPreset(AnimationPreset.GENTLE)

        assertTrue(snappy.stiffness > balanced.stiffness)
        assertTrue(balanced.stiffness > gentle.stiffness)
    }

    @Test
    fun interpolateGeometryMatchesEndpointsAndMidpoint() {
        val atZero = interpolateIslandGeometry(compact, expanded, 0f)
        assertEquals(compact, atZero)

        val atOne = interpolateIslandGeometry(compact, expanded, 1f)
        assertEquals(expanded, atOne)

        val atHalf = interpolateIslandGeometry(compact, expanded, 0.5f)
        assertEquals(231f, atHalf.widthDp, 0.01f)
        assertEquals(91f, atHalf.heightDp, 0.01f)
        assertEquals(22.5f, atHalf.cornerRadiusDp, 0.01f)
    }

    @Test
    fun interpolateGeometryStaysSafeUnderSpringOvershoot() {
        val negativeOvershoot = interpolateIslandGeometry(compact, expanded, -0.5f)
        assertTrue(negativeOvershoot.widthDp >= 16f)
        assertTrue(negativeOvershoot.heightDp >= 16f)
        assertTrue(negativeOvershoot.cornerRadiusDp >= 2f)

        val positiveOvershoot = interpolateIslandGeometry(compact, expanded, 1.1f)
        assertTrue(positiveOvershoot.widthDp > expanded.widthDp)
        assertTrue(positiveOvershoot.cornerRadiusDp <= positiveOvershoot.heightDp / 2f)
    }

    @Test
    fun contentChoreographyPreventsOverlapAndStaysClamped() {
        val collapsed = calculateContentChoreography(0f)
        assertEquals(1f, collapsed.compactAlpha, 0.001f)
        assertEquals(1f, collapsed.compactScale, 0.001f)
        assertEquals(0f, collapsed.expandedAlpha, 0.001f)

        // Mid-handoff gap (0.36f): neither compact nor expanded is visible
        val handoff = calculateContentChoreography(0.36f)
        assertEquals(0f, handoff.compactAlpha, 0.001f)
        assertEquals(0f, handoff.expandedAlpha, 0.001f)

        val expandedState = calculateContentChoreography(1f)
        assertEquals(0f, expandedState.compactAlpha, 0.001f)
        assertEquals(1f, expandedState.expandedAlpha, 0.001f)
        assertEquals(1f, expandedState.expandedScale, 0.001f)

        // Overshoot stays clamped in 0f..1f
        val overshoot = calculateContentChoreography(1.15f)
        assertEquals(1f, overshoot.expandedAlpha, 0.001f)
        assertEquals(1f, overshoot.expandedScale, 0.001f)
    }

    @Test
    fun animationSpeedScalesStiffnessAndReducedMotionOverrides() {
        val base = IslandMotionConfig.fromPreset(AnimationPreset.BALANCED)
        val slow = base.withSpeed(AnimationSpeed.SLOW)
        val normal = base.withSpeed(AnimationSpeed.NORMAL)
        val fast = base.withSpeed(AnimationSpeed.FAST)

        assertTrue(slow.stiffness < normal.stiffness)
        assertTrue(fast.stiffness > normal.stiffness)
        assertEquals(false, normal.reducedMotion)

        val reduced = base.withSpeed(AnimationSpeed.FAST, reducedMotion = true)
        assertEquals(true, reduced.reducedMotion)
    }
}
