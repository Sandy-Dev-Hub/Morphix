package com.morphix.app.overlay

import android.graphics.Bitmap
import android.os.SystemClock
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.morphix.app.island.ActivityCategory
import com.morphix.app.island.IslandActivity
import com.morphix.app.island.IslandGlyph
import com.morphix.app.island.IslandTone
import com.morphix.app.providers.MusicSessionState
import com.morphix.app.providers.TimerStopwatchEngine
import com.morphix.app.ui.theme.IslandAccent
import com.morphix.app.ui.theme.IslandThemeStyle
import com.morphix.app.ui.theme.MorphixColors
import kotlinx.coroutines.delay

internal fun IslandTone.color(
    accent: IslandAccent = IslandAccent.BLUE,
    theme: IslandThemeStyle = IslandThemeStyle.AMOLED
): Color = when (this) {
    IslandTone.ACCENT -> accent.colorFor(theme)
    IslandTone.POSITIVE -> if (theme.isLight) Color(0xFF047857) else MorphixColors.Positive
    IslandTone.WARNING -> if (theme.isLight) Color(0xFFB45309) else MorphixColors.Warning
    IslandTone.NEGATIVE -> if (theme.isLight) Color(0xFFBE123C) else MorphixColors.Negative
}

internal fun IslandActivity.displayGlyph(): IslandGlyph? = glyph ?: when (category) {
    ActivityCategory.MUSIC -> IslandGlyph.MUSIC
    ActivityCategory.BATTERY -> IslandGlyph.BATTERY
    ActivityCategory.NOTIFICATION -> IslandGlyph.BELL
    ActivityCategory.BLUETOOTH -> IslandGlyph.HEADPHONES
    ActivityCategory.TIMER -> IslandGlyph.TIMER
    ActivityCategory.NAVIGATION -> IslandGlyph.NAVIGATION
    ActivityCategory.CALL -> IslandGlyph.CALL
    ActivityCategory.PROGRESS -> IslandGlyph.DOWNLOAD
    ActivityCategory.ASSISTANT -> IslandGlyph.MIC
    else -> null
}

/** The activity's own image, else its glyph, else a plain dot. */
@Composable
internal fun IslandActivityIcon(
    icon: Bitmap?,
    glyph: IslandGlyph?,
    tint: Color,
    size: Dp,
    dotSize: Dp = 7.dp
) {
    when {
        icon != null -> Image(
            bitmap = remember(icon) { icon.asImageBitmap() },
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(size)
                .clip(RoundedCornerShape(size * 0.28f))
        )
        glyph != null -> Image(
            imageVector = glyph.imageVector,
            contentDescription = null,
            colorFilter = ColorFilter.tint(tint),
            modifier = Modifier.size(size)
        )
        else -> Box(
            modifier = Modifier
                .size(dotSize)
                .clip(CircleShape)
                .background(tint)
        )
    }
}

/** Elapsed time since [startedAtMs], ticking once a second and only while frames are drawn. */
@Composable
internal fun rememberElapsedLabel(startedAtMs: Long?): String? {
    if (startedAtMs == null) return null
    var now by remember(startedAtMs) { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(startedAtMs) {
        while (true) {
            delay(1_000L)
            withFrameNanos { }
            now = System.currentTimeMillis()
        }
    }
    return TimerStopwatchEngine.formatDuration(now - startedAtMs)
}

/** Live playback position. Ticks only while [isVisible] and the track is playing. */
@Composable
internal fun rememberMusicPosition(state: MusicSessionState?, isVisible: Boolean): Long {
    if (state == null) return 0L
    var now by remember(state) { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(state, isVisible) {
        while (isVisible && state.isPlaying) {
            now = SystemClock.elapsedRealtime()
            delay(500L)
            withFrameNanos { }
        }
    }
    return state.positionAt(now)
}

private val glyphCache = mutableMapOf<IslandGlyph, ImageVector>()

private val IslandGlyph.imageVector: ImageVector
    get() = glyphCache.getOrPut(this) {
        ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).addPath(pathData = addPathNodes(pathData), fill = SolidColor(Color.Black)).build()
    }

// Material Icons paths (Apache 2.0).
private val IslandGlyph.pathData: String
    get() = when (this) {
        IslandGlyph.BOLT -> "M7,2v11h3v9l7,-12h-4l4,-8z"
        IslandGlyph.BATTERY ->
            "M15.67,4H14V2h-4v2H8.33C7.6,4 7,4.6 7,5.33v15.33C7,21.4 7.6,22 8.33,22h7.33" +
                "c0.74,0 1.34,-0.6 1.34,-1.33V5.33C17,4.6 16.4,4 15.67,4z"
        IslandGlyph.BELL ->
            "M12,22c1.1,0 2,-0.9 2,-2h-4c0,1.1 0.89,2 2,2zM18,16v-5c0,-3.07 -1.64,-5.64 -4.5,-6.32V4" +
                "c0,-0.83 -0.67,-1.5 -1.5,-1.5s-1.5,0.67 -1.5,1.5v0.68C7.63,5.36 6,7.92 6,11v5l-2,2v1h16v-1z"
        IslandGlyph.BELL_OFF ->
            "M20,18.69L7.84,6.14 5.27,3.49 4,4.76l2.8,2.8v0.01c-0.52,0.99 -0.8,2.16 -0.8,3.42v5l-2,2v1" +
                "h13.73l2,2L21,19.72l-1,-1.03zM12,22c1.11,0 2,-0.89 2,-2h-4c0,1.11 0.89,2 2,2z" +
                "M18,14.68V11c0,-3.08 -1.64,-5.64 -4.5,-6.32V4c0,-0.83 -0.67,-1.5 -1.5,-1.5" +
                "s-1.5,0.67 -1.5,1.5v0.68c-0.51,0.12 -0.99,0.32 -1.45,0.56z"
        IslandGlyph.VIBRATE ->
            "M0,15h2V9H0v6zM3,17h2V7H3v10zM22,9v6h2V9h-2zM19,17h2V7h-2v10zM16.5,3h-9" +
                "C6.67,3 6,3.67 6,4.5v15c0,0.83 0.67,1.5 1.5,1.5h9c0.83,0 1.5,-0.67 1.5,-1.5v-15" +
                "c0,-0.83 -0.67,-1.5 -1.5,-1.5zM16,19H8V5h8v14z"
        IslandGlyph.HEADPHONES ->
            "M12,1c-4.97,0 -9,4.03 -9,9v7c0,1.66 1.34,3 3,3h3v-8H5v-2c0,-3.87 3.13,-7 7,-7s7,3.13 7,7v2" +
                "h-4v8h3c1.66,0 3,-1.34 3,-3v-7c0,-4.97 -4.03,-9 -9,-9z"
        IslandGlyph.TIMER ->
            "M15,1H9v2h6V1zM11,14h2V8h-2v6zM19.03,7.39l1.42,-1.42c-0.43,-0.51 -0.9,-0.99 -1.41,-1.41" +
                "l-1.42,1.42C16.07,4.74 14.12,4 12,4c-4.97,0 -9,4.03 -9,9s4.02,9 9,9 9,-4.03 9,-9" +
                "c0,-2.12 -0.74,-4.07 -1.97,-5.61zM12,20c-3.87,0 -7,-3.13 -7,-7s3.13,-7 7,-7 7,3.13 7,7" +
                " -3.13,7 -7,7z"
        IslandGlyph.CALL ->
            "M6.62,10.79c1.44,2.83 3.76,5.14 6.59,6.59l2.2,-2.2c0.27,-0.27 0.67,-0.36 1.02,-0.24" +
                " 1.12,0.37 2.33,0.57 3.57,0.57 0.55,0 1,0.45 1,1V20c0,0.55 -0.45,1 -1,1" +
                " -9.39,0 -17,-7.61 -17,-17 0,-0.55 0.45,-1 1,-1h3.5c0.55,0 1,0.45 1,1" +
                " 0,1.25 0.2,2.45 0.57,3.57 0.11,0.35 0.03,0.74 -0.25,1.02l-2.2,2.2z"
        IslandGlyph.NAVIGATION -> "M12,2L4.5,20.29l0.71,0.71L12,18l6.79,3 0.71,-0.71z"
        IslandGlyph.MIC ->
            "M12,14c1.66,0 3,-1.34 3,-3V5c0,-1.66 -1.34,-3 -3,-3S9,3.34 9,5v6c0,1.66 1.34,3 3,3z" +
                "M17,11c0,2.76 -2.24,5 -5,5s-5,-2.24 -5,-5H5c0,3.53 2.61,6.43 6,6.92V21h2v-3.08" +
                "c3.39,-0.49 6,-3.39 6,-6.92h-2z"
        IslandGlyph.DOWNLOAD -> "M19,9h-4V3H9v6H5l7,7 7,-7zM5,18v2h14v-2H5z"
        IslandGlyph.MUSIC ->
            "M12,3v10.55c-0.59,-0.34 -1.27,-0.55 -2,-0.55 -2.21,0 -4,1.79 -4,4s1.79,4 4,4 4,-1.79 4,-4V7" +
                "h4V3h-6z"
    }
