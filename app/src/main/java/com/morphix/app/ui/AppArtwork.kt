package com.morphix.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.morphix.app.R
import com.morphix.app.settings.IslandSettings
import com.morphix.app.ui.theme.AppPalette

/** The ribbon "M" of the Morphix mark. */
@Composable
internal fun MorphixMark(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = Stroke(width = w * 0.2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        fun leg(x0: Float, x1: Float, down: Boolean) = Path().apply {
            val top = h * 0.17f
            val bottom = h * 0.83f
            val (from, to) = if (down) top to bottom else bottom to top
            moveTo(w * x0, from)
            cubicTo(w * (x0 + (x1 - x0) * 0.45f), from, w * (x0 + (x1 - x0) * 0.55f), to, w * x1, to)
        }
        val blue = Color(0xFF8FB0E6)
        val deepBlue = Color(0xFF4F6C9C)
        val cream = Color(0xFFFBDDC6)
        // Back strokes first, so the outer legs read as folding over the valley.
        drawPath(leg(0.32f, 0.5f, true), Brush.verticalGradient(listOf(cream, deepBlue)), style = stroke)
        drawPath(leg(0.5f, 0.68f, false), Brush.verticalGradient(listOf(cream, blue)), style = stroke)
        drawPath(leg(0.12f, 0.32f, false), Brush.verticalGradient(listOf(cream, blue)), style = stroke)
        drawPath(leg(0.68f, 0.88f, true), Brush.verticalGradient(listOf(blue, cream)), style = stroke)
    }
}

private fun DrawScope.hill(brush: Brush, points: List<Offset>) {
    val w = size.width
    val h = size.height
    val path = Path().apply {
        moveTo(points.first().x * w, points.first().y * h)
        points.zipWithNext { a, b ->
            val middle = (a.x + b.x) / 2f * w
            cubicTo(middle, a.y * h, middle, b.y * h, b.x * w, b.y * h)
        }
        lineTo(points.last().x * w, h)
        lineTo(points.first().x * w, h)
        close()
    }
    drawPath(path, brush)
}

/** Blue ridges with a warm edge, top right of Home and Settings. */
@Composable
internal fun HeaderWaves(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        drawCircle(
            brush = Brush.radialGradient(
                listOf(Color(0xFF8A6244).copy(alpha = 0.42f), Color.Transparent),
                center = Offset(w * 0.62f, h * 0.34f),
                radius = w * 0.42f
            ),
            center = Offset(w * 0.62f, h * 0.34f),
            radius = w * 0.42f
        )
        val back = listOf(Offset(0f, 0.42f), Offset(0.36f, 0.5f), Offset(0.74f, 0.2f), Offset(1f, 0.32f))
        hill(Brush.verticalGradient(listOf(AppPalette.Background, AppPalette.Background)), back)
        hill(
            Brush.linearGradient(
                0f to Color.Transparent,
                0.35f to Color(0xFF22344F).copy(alpha = 0.7f),
                0.75f to Color(0xFF3F5C86),
                1f to Color(0xFF2B4163),
                start = Offset(0f, h * 0.5f),
                end = Offset(w, h * 0.2f)
            ),
            back
        )
        hill(
            Brush.verticalGradient(
                0.3f to Color(0xFF1C293D),
                0.85f to AppPalette.Background
            ),
            listOf(Offset(0f, 1f), Offset(0.3f, 0.86f), Offset(0.8f, 0.36f), Offset(1f, 0.34f))
        )
    }
}

/** Low blue ridge behind the bottom of Activities. */
@Composable
internal fun FooterWaves(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        hill(
            Brush.verticalGradient(listOf(Color(0xFF1C2838), Color(0xFF182130))),
            listOf(Offset(0f, 0.72f), Offset(0.45f, 0.08f), Offset(0.78f, 0.5f), Offset(1f, 0.1f))
        )
        hill(
            Brush.horizontalGradient(
                0f to Color(0xFF2A3C58),
                0.6f to Color(0xFF1B2637),
                1f to Color(0xFF171F2B)
            ),
            listOf(Offset(0f, 0.7f), Offset(0.14f, 0.74f), Offset(0.45f, 0.14f), Offset(0.78f, 0.56f), Offset(1f, 0.3f))
        )
    }
}

private fun DrawScope.wallpaper() {
    val w = size.width
    val h = size.height
    drawRect(
        Brush.verticalGradient(
            0f to Color(0xFF123C6C),
            0.45f to Color(0xFF2A5A92),
            1f to Color(0xFF5F7DA9)
        )
    )
    drawRect(
        Brush.radialGradient(
            listOf(Color(0xFFC99A8B).copy(alpha = 0.75f), Color.Transparent),
            center = Offset(0f, h * 0.58f),
            radius = w * 0.42f
        )
    )
    drawRect(
        Brush.radialGradient(
            listOf(Color(0xFF0D3564), Color.Transparent),
            center = Offset(w * 0.62f, h * 0.18f),
            radius = w * 0.5f
        )
    )
    val ridge = listOf(Offset(0f, 0.68f), Offset(0.42f, 0.9f), Offset(0.82f, 0.4f), Offset(1f, 0.26f))
    hill(
        Brush.linearGradient(
            0f to Color(0xFF16263C),
            0.42f to Color(0xFF3D4457),
            0.68f to Color(0xFFB08D83),
            0.86f to Color(0xFFC4B4B4),
            1f to Color(0xFFBFD9EE),
            start = Offset(0f, h),
            end = Offset(w, h * 0.3f)
        ),
        ridge
    )
    hill(
        Brush.verticalGradient(0.68f to Color(0xFF15233A), 1f to Color(0xFF101722)),
        listOf(Offset(0f, 0.68f), Offset(0.4f, 0.9f), Offset(0.62f, 1f))
    )
    drawRect(Brush.verticalGradient(0.62f to Color.Transparent, 1f to Color(0xCC17181B)))
}

/** Top half of a phone, with the island in the user's own size, corner radius and theme. */
@Composable
internal fun PhonePreview(settings: IslandSettings, modifier: Modifier = Modifier, height: Dp = 188.dp) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clipToBounds(),
        contentAlignment = Alignment.TopCenter
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val corner = 48.dp.toPx()
            val edge = 3.dp.toPx()
            val bezel = 10.dp.toPx()
            val below = corner * 2
            drawRoundRect(
                Color.Black,
                size = Size(size.width, size.height + below),
                cornerRadius = CornerRadius(corner)
            )
            drawRoundRect(
                Brush.horizontalGradient(
                    listOf(Color(0xFF8DB4DC), Color(0xFF5F86AC), Color(0xFF8DB4DC))
                ),
                topLeft = Offset(edge / 2, edge / 2),
                size = Size(size.width - edge, size.height + below),
                cornerRadius = CornerRadius(corner),
                style = Stroke(edge)
            )
            val screen = Path().apply {
                addRoundRect(
                    RoundRect(
                        Rect(bezel, bezel, size.width - bezel, size.height + below),
                        CornerRadius(corner - bezel)
                    )
                )
            }
            clipPath(screen) { wallpaper() }
        }

        val theme = settings.islandTheme
        val shape = RoundedCornerShape(settings.cornerRadiusDp.coerceAtMost(settings.heightDp / 2f).dp)
        val ink = if (theme.isLight) Color(0xFF8A5A37) else Color(0xFFE2B897)
        Row(
            modifier = Modifier
                .padding(top = 21.dp)
                .width(settings.widthDp.dp)
                .height(settings.heightDp.dp)
                .clip(shape)
                .background(theme.containerColor)
                .border(1.dp, if (theme.isLight) theme.borderColor else Color.Transparent, shape)
                .padding(horizontal = 11.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            AppIcon(R.drawable.ic_headphones, ink, size = 18.dp)
            Waveform(ink, listOf(0.2f, 0.45f, 0.75f, 1f, 0.5f, 0.8f, 0.35f, 0.2f), Modifier.size(23.dp, 16.dp))
            Waveform(ink, listOf(0.15f, 0.35f, 0.6f, 0.85f, 1f, 0.5f, 0.3f), Modifier.size(20.dp, 14.dp))
        }
    }
}

@Composable
private fun Waveform(color: Color, levels: List<Float>, modifier: Modifier) {
    Canvas(modifier = modifier) {
        val bar = 1.6.dp.toPx()
        val step = (size.width - bar) / (levels.size - 1)
        levels.forEachIndexed { index, level ->
            val barHeight = size.height * level
            drawRoundRect(
                color,
                topLeft = Offset(index * step, (size.height - barHeight) / 2f),
                size = Size(bar, barHeight),
                cornerRadius = CornerRadius(bar / 2f)
            )
        }
    }
}
