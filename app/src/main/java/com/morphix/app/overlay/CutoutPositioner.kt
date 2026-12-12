package com.morphix.app.overlay

import kotlin.math.roundToInt

enum class CutoutType {
    CENTER,
    LEFT,
    RIGHT,
    NOTCH,
    NONE
}

data class CutoutRect(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int
) {
    val width: Int get() = (right - left).coerceAtLeast(0)
    val height: Int get() = (bottom - top).coerceAtLeast(0)
    val centerX: Int get() = (left + right) / 2
    val centerY: Int get() = (top + bottom) / 2
}

data class CutoutInfo(
    val type: CutoutType,
    val boundsPx: CutoutRect?
)

data class OverlayPosition(
    val xPx: Int,
    val yPx: Int
)

/**
 * Pure-Kotlin display cutout classifier and overlay positioner.
 * Computes top-left (xPx, yPx) coordinates for Gravity.TOP | Gravity.START.
 */
object CutoutPositioner {

    private const val HORIZONTAL_MARGIN_DP = 8f
    private const val DEFAULT_TOP_MARGIN_DP = 8f
    private const val MIN_TOP_MARGIN_DP = 4f

    fun classifyCutout(
        boundingRects: List<CutoutRect>,
        screenWidthPx: Int,
        screenHeightPx: Int,
        isLandscape: Boolean
    ): CutoutInfo {
        if (boundingRects.isEmpty() || screenWidthPx <= 0 || screenHeightPx <= 0) {
            return CutoutInfo(CutoutType.NONE, null)
        }

        // Only cutouts near the top edge affect top-anchored island placement.
        // In landscape, side-edge cutouts (left/right vertical edges) leave the top edge clear.
        val topThreshold = (screenHeightPx * 0.22f).roundToInt()
        val topCandidates = boundingRects.filter { rect ->
            rect.width > 0 &&
                rect.height > 0 &&
                rect.top <= topThreshold &&
                !(isLandscape && (rect.left == 0 || rect.right == screenWidthPx) && rect.height > rect.width)
        }

        val primary = topCandidates.minByOrNull { it.top }
            ?: return CutoutInfo(CutoutType.NONE, null)

        val centerRatio = primary.centerX.toFloat() / screenWidthPx.toFloat()
        val isTopEdgeNotch = primary.top <= 4 ||
            primary.width >= screenWidthPx * 0.18f ||
            (primary.top == 0 && primary.width > primary.height * 1.4f)

        val type = when {
            centerRatio < 0.38f -> CutoutType.LEFT
            centerRatio > 0.62f -> CutoutType.RIGHT
            isTopEdgeNotch -> CutoutType.NOTCH
            else -> CutoutType.CENTER
        }

        return CutoutInfo(type = type, boundsPx = primary)
    }

    fun calculateOverlayPosition(
        cutoutInfo: CutoutInfo,
        screenWidthPx: Int,
        screenHeightPx: Int,
        density: Float,
        isLandscape: Boolean,
        windowWidthPx: Int,
        windowHeightPx: Int,
        statusBarHeightPx: Int = 0,
        offsetXPx: Int = 0,
        offsetYPx: Int = 0
    ): OverlayPosition {
        val safeDensity = density.coerceAtLeast(1f)
        val marginX = (HORIZONTAL_MARGIN_DP * safeDensity).roundToInt()
        val minY = (MIN_TOP_MARGIN_DP * safeDensity).roundToInt()
        val defaultY = (DEFAULT_TOP_MARGIN_DP * safeDensity).roundToInt()

        val maxX = (screenWidthPx - windowWidthPx - marginX).coerceAtLeast(0)
        val minX = if (screenWidthPx - windowWidthPx >= marginX * 2) marginX else 0
        val centeredX = ((screenWidthPx - windowWidthPx) / 2).coerceIn(0, (screenWidthPx - windowWidthPx).coerceAtLeast(0))

        if (isLandscape) {
            val landscapeY = if (cutoutInfo.type != CutoutType.NONE && cutoutInfo.boundsPx != null) {
                (cutoutInfo.boundsPx.top + (cutoutInfo.boundsPx.height - windowHeightPx) / 2)
                    .coerceAtLeast(minY)
            } else {
                defaultY
            }
            return OverlayPosition(
                xPx = (centeredX + offsetXPx).coerceIn(0, (screenWidthPx - windowWidthPx).coerceAtLeast(0)),
                yPx = (landscapeY + offsetYPx).coerceIn(minY, (screenHeightPx - windowHeightPx).coerceAtLeast(minY))
            )
        }

        val bounds = cutoutInfo.boundsPx
        val rawX = when (cutoutInfo.type) {
            CutoutType.LEFT,
            CutoutType.RIGHT,
            CutoutType.CENTER -> {
                if (bounds != null) {
                    bounds.centerX - windowWidthPx / 2
                } else {
                    centeredX
                }
            }
            CutoutType.NOTCH,
            CutoutType.NONE -> centeredX
        }

        val clampedX = if (cutoutInfo.type == CutoutType.LEFT || cutoutInfo.type == CutoutType.RIGHT) {
            (rawX + offsetXPx).coerceIn(minX, maxX.coerceAtLeast(minX))
        } else {
            (rawX + offsetXPx).coerceIn(0, (screenWidthPx - windowWidthPx).coerceAtLeast(0))
        }

        val rawY = when (cutoutInfo.type) {
            CutoutType.CENTER,
            CutoutType.LEFT,
            CutoutType.RIGHT -> {
                if (bounds != null) {
                    bounds.top + (bounds.height - windowHeightPx) / 2
                } else {
                    defaultY
                }
            }
            CutoutType.NOTCH -> {
                if (bounds != null) {
                    // Place just below U/V/teardrop notches so the camera never covers pill content.
                    bounds.bottom + (4 * safeDensity).roundToInt()
                } else {
                    defaultY
                }
            }
            CutoutType.NONE -> {
                if (statusBarHeightPx > windowHeightPx) {
                    (statusBarHeightPx - windowHeightPx) / 2
                } else {
                    defaultY
                }
            }
        }

        val clampedY = (rawY + offsetYPx).coerceIn(
            minY,
            (screenHeightPx - windowHeightPx).coerceAtLeast(minY)
        )

        return OverlayPosition(xPx = clampedX, yPx = clampedY)
    }

    /**
     * Moves a window below the system's camera/microphone indicator if it would cover it.
     * [visibleWidthPx] is the drawn width, centred in the window.
     */
    fun avoidPrivacyIndicator(
        position: OverlayPosition,
        windowWidthPx: Int,
        visibleWidthPx: Int,
        visibleHeightPx: Int,
        indicator: CutoutRect?,
        gapPx: Int
    ): OverlayPosition {
        if (indicator == null || indicator.width <= 0 || indicator.height <= 0) return position
        val left = position.xPx + (windowWidthPx - visibleWidthPx) / 2
        val overlaps = left < indicator.right &&
            left + visibleWidthPx > indicator.left &&
            position.yPx < indicator.bottom &&
            position.yPx + visibleHeightPx > indicator.top
        return if (overlaps) position.copy(yPx = indicator.bottom + gapPx) else position
    }
}
