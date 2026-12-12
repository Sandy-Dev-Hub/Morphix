package com.morphix.app.overlay

import android.graphics.Bitmap
import android.view.WindowManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.morphix.app.island.ActivityCategory
import com.morphix.app.island.IslandAction
import com.morphix.app.island.IslandGlyph
import com.morphix.app.ui.theme.IslandAccent
import com.morphix.app.ui.theme.IslandThemeStyle
import com.morphix.app.ui.theme.MorphixColors
import kotlinx.coroutines.launch

/**
 * Shared island composable used by both the real WindowManager overlay and in-app previews.
 * Content fade and scale are driven directly by [morphProgress] so they stay synchronized with the shape.
 */
@Composable
fun MorphixIslandPill(
    width: Dp,
    height: Dp,
    cornerRadius: Dp,
    morphProgress: Float,
    isWhitePill: Boolean,
    islandTheme: IslandThemeStyle = if (isWhitePill) IslandThemeStyle.FROST else IslandThemeStyle.AMOLED,
    islandAccent: IslandAccent = IslandAccent.BLUE,
    hapticsEnabled: Boolean = true,
    title: String = "Morphix",
    subtitle: String = "Island active · Tap to collapse",
    compactBadge: String? = null,
    accentColor: Color = MorphixColors.Accent,
    activeCategory: ActivityCategory? = null,
    isTimerPaused: Boolean = false,
    isTimerFinished: Boolean = false,
    glyph: IslandGlyph? = null,
    activityIcon: Bitmap? = null,
    startedAtMs: Long? = null,
    activityProgress: Float? = null,
    actions: List<IslandAction> = emptyList(),
    isMusicPlaying: Boolean = false,
    musicPositionMs: Long = 0L,
    musicDurationMs: Long = 0L,
    showActions: Boolean = false,
    onTap: () -> Unit = {},
    onLongPress: () -> Unit = {},
    onSwipe: (totalDxPx: Float, totalDyPx: Float, thresholdPx: Float) -> Unit = { _, _, _ -> },
    onOpenApp: () -> Unit = {},
    onCollapse: () -> Unit = {},
    onStop: () -> Unit = {},
    onTimerPauseResume: () -> Unit = {},
    onTimerCancel: () -> Unit = {},
    onMusicPrevious: () -> Unit = {},
    onMusicPlayPause: () -> Unit = {},
    onMusicNext: () -> Unit = {},
    onNotificationOpen: () -> Unit = {},
    onNotificationDismiss: () -> Unit = {},
    onAction: (IslandAction) -> Unit = {}
) {
    val containerColor = islandTheme.containerColor
    val contentColor = islandTheme.contentColor
    val secondaryColor = islandTheme.secondaryColor
    val borderColor = islandTheme.borderColor
    val actionSurfaceColor = islandTheme.actionSurfaceColor
    val resolvedAccentColor = islandAccent.colorFor(islandTheme)
    val choreography = calculateContentChoreography(morphProgress)
    val badge = rememberElapsedLabel(startedAtMs) ?: compactBadge

    val density = LocalDensity.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val maxDragPx = with(density) { 14.dp.toPx() }
    val swipeThresholdPx = with(density) { IslandGestureRules.DEFAULT_THRESHOLD_DP.dp.toPx() }
    val dragOffsetX = remember { Animatable(0f) }
    var totalDx by remember { mutableFloatStateOf(0f) }
    var totalDy by remember { mutableFloatStateOf(0f) }

    val allowHorizontalDrag = morphProgress > 0.15f
    val shape = RoundedCornerShape(cornerRadius)
    Surface(
        modifier = Modifier
            .width(width)
            .height(height)
            .graphicsLayer {
                if (allowHorizontalDrag) {
                    translationX = dragOffsetX.value
                }
            }
            .clip(shape)
            .pointerInput(onTap, onLongPress, hapticsEnabled) {
                detectTapGestures(
                    onTap = {
                        IslandHaptics.perform(view, hapticsEnabled, IslandHapticEvent.TAP)
                        onTap()
                    },
                    onLongPress = {
                        IslandHaptics.perform(view, hapticsEnabled, IslandHapticEvent.LONG_PRESS)
                        onLongPress()
                    }
                )
            }
            .pointerInput(onSwipe, maxDragPx, swipeThresholdPx, allowHorizontalDrag) {
                detectDragGestures(
                    onDragStart = {
                        totalDx = 0f
                        totalDy = 0f
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        totalDx += dragAmount.x
                        totalDy += dragAmount.y
                        if (allowHorizontalDrag) {
                            scope.launch {
                                dragOffsetX.snapTo((totalDx * 0.18f).coerceIn(-maxDragPx, maxDragPx))
                            }
                        }
                    },
                    onDragEnd = {
                        val finalDx = totalDx
                        val finalDy = totalDy
                        onSwipe(finalDx, finalDy, swipeThresholdPx)
                        scope.launch {
                            dragOffsetX.animateTo(0f, spring(stiffness = Spring.StiffnessMedium))
                        }
                    },
                    onDragCancel = {
                        scope.launch {
                            dragOffsetX.animateTo(0f, spring(stiffness = Spring.StiffnessMedium))
                        }
                    }
                )
            },
        shape = shape,
        color = containerColor,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clipToBounds()
        ) {
            if (choreography.compactAlpha > 0.01f) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 12.dp)
                        .graphicsLayer {
                            alpha = choreography.compactAlpha
                            scaleX = choreography.compactScale
                            scaleY = choreography.compactScale
                        },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    if (activeCategory == ActivityCategory.CALL && startedAtMs != null) {
                        IslandActivityIcon(
                            icon = activityIcon,
                            glyph = glyph,
                            tint = accentColor,
                            size = 18.dp
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (!badge.isNullOrBlank()) {
                                Text(
                                    text = badge,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = accentColor,
                                    maxLines = 1
                                )
                            }
                            MusicEqualizerWaveform(
                                isPlaying = true,
                                barColor = accentColor,
                                barHeight = 14.dp
                            )
                        }
                    } else {
                        IslandActivityIcon(
                            icon = activityIcon,
                            glyph = glyph,
                            tint = accentColor,
                            size = 18.dp
                        )
                        if (activeCategory == ActivityCategory.MUSIC) {
                            MusicEqualizerWaveform(
                                isPlaying = isMusicPlaying,
                                barColor = accentColor,
                                barHeight = 14.dp
                            )
                        } else if (!badge.isNullOrBlank()) {
                            Text(
                                text = badge,
                                style = MaterialTheme.typography.labelSmall,
                                color = contentColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.End,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(start = 8.dp)
                            )
                        }
                    }
                }
            }

            val isCallBanner = activeCategory == ActivityCategory.CALL && !showActions && actions.size >= 2
            if (choreography.expandedAlpha > 0.01f && isCallBanner) {
                val declineAction = actions.firstOrNull {
                    val l = it.label.lowercase()
                    l.contains("decline") || l.contains("reject") || l.contains("end") || l.contains("hang")
                } ?: actions.first()
                val answerAction = actions.firstOrNull {
                    val l = it.label.lowercase()
                    l.contains("answer") || l.contains("accept")
                } ?: actions.last()
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp)
                        .graphicsLayer {
                            alpha = choreography.expandedAlpha
                            scaleX = choreography.expandedScale
                            scaleY = choreography.expandedScale
                        },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(actionSurfaceColor),
                        contentAlignment = Alignment.Center
                    ) {
                        IslandActivityIcon(
                            icon = activityIcon,
                            glyph = glyph,
                            tint = accentColor,
                            size = if (activityIcon != null) 44.dp else 22.dp
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        if (subtitle.isNotBlank()) {
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = secondaryColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium,
                            color = contentColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        CallCircleButton(
                            isAnswer = false,
                            label = declineAction.label,
                            backgroundColor = Color(0xFFEF4444),
                            onClick = { onAction(declineAction) }
                        )
                        CallCircleButton(
                            isAnswer = true,
                            label = answerAction.label,
                            backgroundColor = Color(0xFF22C55E),
                            onClick = { onAction(answerAction) }
                        )
                    }
                }
            } else if (choreography.expandedAlpha > 0.01f) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 20.dp, vertical = 16.dp)
                        .graphicsLayer {
                            alpha = choreography.expandedAlpha
                            scaleX = choreography.expandedScale
                            scaleY = choreography.expandedScale
                        },
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            IslandActivityIcon(
                                icon = activityIcon,
                                glyph = glyph,
                                tint = accentColor,
                                size = if (activityIcon != null) 44.dp else 26.dp,
                                dotSize = 10.dp
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = contentColor,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (activeCategory == ActivityCategory.MUSIC && !showActions) {
                                    Text(
                                        text = subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = secondaryColor,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                        if (activeCategory == ActivityCategory.MUSIC) {
                            Spacer(modifier = Modifier.width(8.dp))
                            MusicEqualizerWaveform(
                                isPlaying = isMusicPlaying,
                                barColor = accentColor,
                                barHeight = 20.dp
                            )
                        } else if (startedAtMs != null && badge != null) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = badge,
                                style = MaterialTheme.typography.titleMedium,
                                color = accentColor,
                                maxLines = 1
                            )
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (showActions) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                IslandActionChip(
                                    label = "Open App",
                                    backgroundColor = actionSurfaceColor,
                                    contentColor = contentColor,
                                    onClick = onOpenApp,
                                    modifier = Modifier.weight(1f)
                                )
                                IslandActionChip(
                                    label = "Collapse",
                                    backgroundColor = actionSurfaceColor,
                                    contentColor = contentColor,
                                    onClick = onCollapse,
                                    modifier = Modifier.weight(1f)
                                )
                                IslandActionChip(
                                    label = "Stop",
                                    backgroundColor = MorphixColors.Negative.copy(alpha = 0.2f),
                                    contentColor = MorphixColors.Negative,
                                    onClick = onStop,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        } else if (activeCategory == ActivityCategory.TIMER) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (!isTimerFinished) {
                                    IslandActionChip(
                                        label = if (isTimerPaused) "Resume" else "Pause",
                                        backgroundColor = actionSurfaceColor,
                                        contentColor = contentColor,
                                        onClick = onTimerPauseResume,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                IslandActionChip(
                                    label = if (isTimerFinished) "Dismiss" else "Cancel",
                                    backgroundColor = MorphixColors.Negative.copy(alpha = 0.2f),
                                    contentColor = MorphixColors.Negative,
                                    onClick = onTimerCancel,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        } else if (activeCategory == ActivityCategory.MUSIC) {
                            if (musicDurationMs > 0L) {
                                IslandProgressBar(
                                    fraction = musicPositionMs.toFloat() / musicDurationMs.toFloat(),
                                    color = contentColor
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                MediaTransportIconButton(
                                    type = MediaIconType.PREVIOUS,
                                    tint = contentColor,
                                    onClick = onMusicPrevious
                                )
                                MediaTransportIconButton(
                                    type = if (isMusicPlaying) MediaIconType.PAUSE else MediaIconType.PLAY,
                                    tint = contentColor,
                                    onClick = onMusicPlayPause
                                )
                                MediaTransportIconButton(
                                    type = MediaIconType.NEXT,
                                    tint = contentColor,
                                    onClick = onMusicNext
                                )
                            }
                        } else if (activeCategory == ActivityCategory.NOTIFICATION) {
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = secondaryColor,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                IslandActionChip(
                                    label = "Open",
                                    backgroundColor = resolvedAccentColor.copy(alpha = 0.22f),
                                    contentColor = resolvedAccentColor,
                                    onClick = onNotificationOpen,
                                    modifier = Modifier.weight(1f)
                                )
                                IslandActionChip(
                                    label = "Dismiss",
                                    backgroundColor = actionSurfaceColor,
                                    contentColor = contentColor,
                                    onClick = onNotificationDismiss,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        } else if (activeCategory != null) {
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = secondaryColor,
                                maxLines = if (actions.isEmpty()) 3 else 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (activityProgress != null) {
                                Spacer(modifier = Modifier.height(4.dp))
                                IslandProgressBar(fraction = activityProgress, color = accentColor)
                            }
                            if (actions.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    actions.forEach { action ->
                                        IslandActionChip(
                                            label = action.label,
                                            backgroundColor = action.tone.color().copy(alpha = 0.22f),
                                            contentColor = action.tone.color(),
                                            onClick = { onAction(action) },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                        } else {
                            Text(
                                text = "Beyond the Notch",
                                style = MaterialTheme.typography.bodyMedium,
                                color = contentColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = secondaryColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

private val WAVE_DURATIONS_MS = intArrayOf(380, 520, 340, 470, 410)
private val WAVE_MIN_FRACTIONS = floatArrayOf(0.28f, 0.35f, 0.25f, 0.32f, 0.28f)
private val WAVE_MAX_FRACTIONS = floatArrayOf(0.72f, 1.0f, 0.85f, 0.95f, 0.68f)

@Composable
private fun MusicEqualizerWaveform(
    isPlaying: Boolean,
    barColor: Color,
    barHeight: Dp
) {
    val reducedMotion by rememberSystemReducedMotion()
    val animate = isPlaying && !reducedMotion
    val animatedBars = if (animate) {
        val transition = rememberInfiniteTransition(label = "musicWave")
        WAVE_DURATIONS_MS.indices.map { idx ->
            transition.animateFloat(
                initialValue = WAVE_MIN_FRACTIONS[idx],
                targetValue = WAVE_MAX_FRACTIONS[idx],
                animationSpec = infiniteRepeatable(
                    animation = tween(
                        durationMillis = WAVE_DURATIONS_MS[idx],
                        easing = FastOutSlowInEasing
                    ),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "waveBar$idx"
            )
        }
    } else {
        null
    }

    Row(
        modifier = Modifier.height(barHeight),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        WAVE_DURATIONS_MS.indices.forEach { idx ->
            val staticFraction = if (isPlaying) WAVE_MAX_FRACTIONS[idx] * 0.7f else 0.25f
            Box(
                modifier = Modifier
                    .width(2.5.dp)
                    .height(barHeight)
                    .graphicsLayer {
                        scaleY = animatedBars?.get(idx)?.value ?: staticFraction
                    }
                    .clip(RoundedCornerShape(50))
                    .background(barColor)
            )
        }
    }
}

@Composable
private fun IslandProgressBar(fraction: Float, color: Color) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(4.dp)
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.2f))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(fraction.coerceIn(0f, 1f))
                .height(4.dp)
                .clip(RoundedCornerShape(50))
                .background(color)
        )
    }
}

private enum class MediaIconType {
    PREVIOUS,
    PLAY,
    PAUSE,
    NEXT
}

@Composable
private fun MediaTransportIconButton(
    type: MediaIconType,
    tint: Color,
    onClick: () -> Unit
) {
    val actionLabel = when (type) {
        MediaIconType.PREVIOUS -> "Previous track"
        MediaIconType.PLAY -> "Play"
        MediaIconType.PAUSE -> "Pause"
        MediaIconType.NEXT -> "Next track"
    }
    Box(
        modifier = Modifier
            .size(width = 56.dp, height = 48.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClickLabel = actionLabel, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(24.dp)) {
            val w = size.width
            val h = size.height
            when (type) {
                MediaIconType.PREVIOUS -> {
                    // Two left-pointing triangles
                    val path1 = Path().apply {
                        moveTo(w * 0.50f, h * 0.15f)
                        lineTo(w * 0.08f, h * 0.50f)
                        lineTo(w * 0.50f, h * 0.85f)
                        close()
                    }
                    val path2 = Path().apply {
                        moveTo(w * 0.92f, h * 0.15f)
                        lineTo(w * 0.50f, h * 0.50f)
                        lineTo(w * 0.92f, h * 0.85f)
                        close()
                    }
                    drawPath(path1, tint)
                    drawPath(path2, tint)
                }

                MediaIconType.NEXT -> {
                    // Two right-pointing triangles
                    val path1 = Path().apply {
                        moveTo(w * 0.08f, h * 0.15f)
                        lineTo(w * 0.50f, h * 0.50f)
                        lineTo(w * 0.08f, h * 0.85f)
                        close()
                    }
                    val path2 = Path().apply {
                        moveTo(w * 0.50f, h * 0.15f)
                        lineTo(w * 0.92f, h * 0.50f)
                        lineTo(w * 0.50f, h * 0.85f)
                        close()
                    }
                    drawPath(path1, tint)
                    drawPath(path2, tint)
                }

                MediaIconType.PLAY -> {
                    val path = Path().apply {
                        moveTo(w * 0.24f, h * 0.12f)
                        lineTo(w * 0.86f, h * 0.50f)
                        lineTo(w * 0.24f, h * 0.88f)
                        close()
                    }
                    drawPath(path, tint)
                }

                MediaIconType.PAUSE -> {
                    val barW = w * 0.22f
                    val barH = h * 0.76f
                    val topY = h * 0.12f
                    drawRoundRect(
                        color = tint,
                        topLeft = androidx.compose.ui.geometry.Offset(w * 0.20f, topY),
                        size = androidx.compose.ui.geometry.Size(barW, barH),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(4f, 4f)
                    )
                    drawRoundRect(
                        color = tint,
                        topLeft = androidx.compose.ui.geometry.Offset(w * 0.58f, topY),
                        size = androidx.compose.ui.geometry.Size(barW, barH),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(4f, 4f)
                    )
                }
            }
        }
    }
}

@Composable
private fun IslandActionChip(
    label: String,
    backgroundColor: Color,
    contentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .heightIn(min = 36.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClickLabel = label, role = Role.Button, onClick = onClick),
        shape = RoundedCornerShape(10.dp),
        color = backgroundColor
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun CallCircleButton(
    isAnswer: Boolean,
    label: String,
    backgroundColor: Color,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(backgroundColor)
            .clickable(onClickLabel = label, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Canvas(
            modifier = Modifier
                .size(20.dp)
                .graphicsLayer {
                    if (!isAnswer) rotationZ = 135f
                }
        ) {
            val w = size.width
            val h = size.height
            val phone = Path().apply {
                moveTo(w * 0.27f, h * 0.45f)
                cubicTo(w * 0.35f, h * 0.62f, w * 0.48f, h * 0.72f, w * 0.64f, h * 0.78f)
                lineTo(w * 0.75f, h * 0.67f)
                cubicTo(w * 0.78f, h * 0.64f, w * 0.82f, h * 0.63f, w * 0.86f, h * 0.65f)
                lineTo(w * 0.94f, h * 0.68f)
                cubicTo(w * 0.98f, h * 0.70f, w * 1.00f, h * 0.74f, w * 1.00f, h * 0.79f)
                lineTo(w * 1.00f, h * 0.91f)
                cubicTo(w * 1.00f, h * 0.96f, w * 0.96f, h * 1.00f, w * 0.91f, h * 1.00f)
                cubicTo(w * 0.41f, h * 0.97f, w * 0.03f, h * 0.59f, w * 0.00f, h * 0.09f)
                cubicTo(w * 0.00f, h * 0.04f, w * 0.04f, h * 0.00f, w * 0.09f, h * 0.00f)
                lineTo(w * 0.21f, h * 0.00f)
                cubicTo(w * 0.26f, h * 0.00f, w * 0.30f, h * 0.03f, w * 0.32f, h * 0.08f)
                lineTo(w * 0.35f, h * 0.19f)
                cubicTo(w * 0.36f, h * 0.23f, w * 0.35f, h * 0.27f, w * 0.32f, h * 0.30f)
                close()
            }
            drawPath(phone, Color.White)
        }
    }
}
