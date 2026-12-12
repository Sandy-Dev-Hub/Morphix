package com.morphix.app.overlay

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CutoutPositionerTest {

    private val screenW = 1080
    private val screenH = 2400
    private val density = 3.0f // xxhdpi (126dp = 378px, 34dp = 102px)
    private val compactW = (126 * density).toInt()
    private val compactH = (34 * density).toInt()
    private val expandedW = (352 * density).toInt()
    private val expandedH = (168 * density).toInt()

    @Test
    fun classifiesCenterPunchHoleAndCentersIsland() {
        val centerPunch = CutoutRect(left = 495, top = 24, right = 585, bottom = 114)
        val info = CutoutPositioner.classifyCutout(
            boundingRects = listOf(centerPunch),
            screenWidthPx = screenW,
            screenHeightPx = screenH,
            isLandscape = false
        )
        assertEquals(CutoutType.CENTER, info.type)

        val pos = CutoutPositioner.calculateOverlayPosition(
            cutoutInfo = info,
            screenWidthPx = screenW,
            screenHeightPx = screenH,
            density = density,
            isLandscape = false,
            windowWidthPx = compactW,
            windowHeightPx = compactH
        )
        // centerX = 540 -> x = 540 - 378/2 = 351
        assertEquals(351, pos.xPx)
        // top=24, h=90, windowH=102 -> 24 + (90-102)/2 = 18
        assertEquals(18, pos.yPx)
    }

    @Test
    fun classifiesLeftPunchHoleAndClampsExpandedWindowInsideScreen() {
        val leftPunch = CutoutRect(left = 36, top = 24, right = 126, bottom = 114)
        val info = CutoutPositioner.classifyCutout(
            boundingRects = listOf(leftPunch),
            screenWidthPx = screenW,
            screenHeightPx = screenH,
            isLandscape = false
        )
        assertEquals(CutoutType.LEFT, info.type)

        val compactPos = CutoutPositioner.calculateOverlayPosition(
            cutoutInfo = info,
            screenWidthPx = screenW,
            screenHeightPx = screenH,
            density = density,
            isLandscape = false,
            windowWidthPx = compactW,
            windowHeightPx = compactH
        )
        assertTrue(compactPos.xPx >= (8 * density).toInt())

        val expandedPos = CutoutPositioner.calculateOverlayPosition(
            cutoutInfo = info,
            screenWidthPx = screenW,
            screenHeightPx = screenH,
            density = density,
            isLandscape = false,
            windowWidthPx = expandedW,
            windowHeightPx = expandedH
        )
        assertTrue(expandedPos.xPx >= 0)
        assertTrue(expandedPos.xPx + expandedW <= screenW)
    }

    @Test
    fun classifiesRightPunchHoleAndClampsExpandedWindowInsideScreen() {
        val rightPunch = CutoutRect(left = 954, top = 24, right = 1044, bottom = 114)
        val info = CutoutPositioner.classifyCutout(
            boundingRects = listOf(rightPunch),
            screenWidthPx = screenW,
            screenHeightPx = screenH,
            isLandscape = false
        )
        assertEquals(CutoutType.RIGHT, info.type)

        val compactPos = CutoutPositioner.calculateOverlayPosition(
            cutoutInfo = info,
            screenWidthPx = screenW,
            screenHeightPx = screenH,
            density = density,
            isLandscape = false,
            windowWidthPx = compactW,
            windowHeightPx = compactH
        )
        assertTrue(compactPos.xPx + compactW <= screenW)

        val expandedPos = CutoutPositioner.calculateOverlayPosition(
            cutoutInfo = info,
            screenWidthPx = screenW,
            screenHeightPx = screenH,
            density = density,
            isLandscape = false,
            windowWidthPx = expandedW,
            windowHeightPx = expandedH
        )
        assertTrue(expandedPos.xPx >= 0)
        assertTrue(expandedPos.xPx + expandedW <= screenW)
    }

    @Test
    fun classifiesTopNotchAndCentersHorizontally() {
        val wideNotch = CutoutRect(left = 360, top = 0, right = 720, bottom = 90)
        val info = CutoutPositioner.classifyCutout(
            boundingRects = listOf(wideNotch),
            screenWidthPx = screenW,
            screenHeightPx = screenH,
            isLandscape = false
        )
        assertEquals(CutoutType.NOTCH, info.type)

        val pos = CutoutPositioner.calculateOverlayPosition(
            cutoutInfo = info,
            screenWidthPx = screenW,
            screenHeightPx = screenH,
            density = density,
            isLandscape = false,
            windowWidthPx = compactW,
            windowHeightPx = compactH
        )
        assertEquals((screenW - compactW) / 2, pos.xPx)
        // Clamped to at least 4dp (12px) so it isn't clipped at y=0
        assertTrue(pos.yPx >= (4 * density).toInt())
    }

    @Test
    fun classifiesNoCutoutAndRespectsDensity() {
        val info = CutoutPositioner.classifyCutout(
            boundingRects = emptyList(),
            screenWidthPx = screenW,
            screenHeightPx = screenH,
            isLandscape = false
        )
        assertEquals(CutoutType.NONE, info.type)

        val posLowDensity = CutoutPositioner.calculateOverlayPosition(
            cutoutInfo = info,
            screenWidthPx = 720,
            screenHeightPx = 1600,
            density = 2.0f,
            isLandscape = false,
            windowWidthPx = 252,
            windowHeightPx = 68,
            statusBarHeightPx = 0
        )
        assertEquals((720 - 252) / 2, posLowDensity.xPx)
        assertEquals(16, posLowDensity.yPx) // 8dp * 2.0
    }

    @Test
    fun landscapeIgnoresSideCutoutAndCentersAtTop() {
        val landscapeW = 2400
        val landscapeH = 1080
        // Side-edge cutout on left vertical bezel in landscape
        val sideCutout = CutoutRect(left = 0, top = 495, right = 90, bottom = 585)

        val info = CutoutPositioner.classifyCutout(
            boundingRects = listOf(sideCutout),
            screenWidthPx = landscapeW,
            screenHeightPx = landscapeH,
            isLandscape = true
        )
        assertEquals(CutoutType.NONE, info.type)

        val pos = CutoutPositioner.calculateOverlayPosition(
            cutoutInfo = info,
            screenWidthPx = landscapeW,
            screenHeightPx = landscapeH,
            density = density,
            isLandscape = true,
            windowWidthPx = compactW,
            windowHeightPx = compactH
        )
        assertEquals((landscapeW - compactW) / 2, pos.xPx)
        assertEquals((8 * density).toInt(), pos.yPx)
    }

    @Test
    fun windowMovesBelowPrivacyIndicatorOnlyWhenItWouldCoverIt() {
        val indicator = CutoutRect(left = 1000, top = 20, right = 1060, bottom = 80)
        fun place(visibleWidth: Int) = CutoutPositioner.avoidPrivacyIndicator(
            position = OverlayPosition(xPx = 40, yPx = 10),
            windowWidthPx = 1000,
            visibleWidthPx = visibleWidth,
            visibleHeightPx = 400,
            indicator = indicator,
            gapPx = 6
        )
        assertEquals(OverlayPosition(40, 86), place(visibleWidth = 1000))
        assertEquals(OverlayPosition(40, 10), place(visibleWidth = 300))
    }
}
