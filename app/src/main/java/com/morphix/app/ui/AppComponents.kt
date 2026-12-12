package com.morphix.app.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.morphix.app.R
import com.morphix.app.ui.theme.AppPalette
import com.morphix.app.ui.theme.AppText
import kotlin.math.roundToInt

internal val CardShape = RoundedCornerShape(18.dp)

/** Start of card text, so that rows with and without an icon well line up. */
private val CardIconSlot = 46.dp

@Composable
internal fun AppCard(
    modifier: Modifier = Modifier,
    color: Color = AppPalette.Card,
    border: Color? = null,
    onClick: (() -> Unit)? = null,
    onClickLabel: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(CardShape)
            .background(color)
            .then(if (border != null) Modifier.border(BorderStroke(1.dp, border), CardShape) else Modifier)
            .then(
                if (onClick != null) {
                    Modifier.clickable(onClickLabel = onClickLabel, role = Role.Button, onClick = onClick)
                } else {
                    Modifier
                }
            ),
        content = content
    )
}

@Composable
internal fun AppIcon(
    @DrawableRes icon: Int,
    tint: Color,
    size: Dp = 24.dp,
    contentDescription: String? = null
) {
    Icon(
        painter = painterResource(icon),
        contentDescription = contentDescription,
        tint = tint,
        modifier = Modifier.size(size)
    )
}

@Composable
internal fun IconWell(
    @DrawableRes icon: Int,
    tint: Color = AppPalette.Icon,
    size: Dp = 46.dp,
    background: Color = AppPalette.IconWell,
    iconSize: Dp = 24.dp
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(background),
        contentAlignment = Alignment.Center
    ) {
        AppIcon(icon, tint, iconSize)
    }
}

/** Icon, title and description, with a switch, chevron or badge at the end. */
@Composable
internal fun CardRow(
    title: String,
    subtitle: String?,
    modifier: Modifier = Modifier,
    minHeight: Dp = 74.dp,
    leading: @Composable () -> Unit,
    trailing: @Composable () -> Unit
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = minHeight)
            .padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(modifier = Modifier.width(CardIconSlot), contentAlignment = Alignment.Center) { leading() }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(text = title, style = AppText.CardTitle, color = AppPalette.Cream)
            if (subtitle != null) {
                Text(text = subtitle, style = AppText.CardBody, color = AppPalette.CreamMuted)
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        trailing()
    }
}

@Composable
internal fun Chevron(tint: Color = AppPalette.CreamMuted) {
    AppIcon(R.drawable.ic_chevron, tint, size = 24.dp)
}

/** [onCheckedChange] null shows the switch without making it interactive. */
@Composable
internal fun AppSwitch(
    checked: Boolean,
    label: String,
    enabled: Boolean = true,
    onCheckedChange: ((Boolean) -> Unit)?
) {
    val track by animateColorAsState(
        when {
            !enabled -> Color(0xFF2B2B2D)
            checked -> MaterialTheme.colorScheme.primary
            else -> AppPalette.SwitchOff
        },
        label = "switchTrack"
    )
    val thumb by animateColorAsState(
        when {
            !enabled -> Color(0xFF5C5A58)
            checked -> Color.White
            else -> AppPalette.SwitchOffThumb
        },
        label = "switchThumb"
    )
    val offset by animateDpAsState(if (checked) 21.dp else 3.dp, label = "switchOffset")
    Box(
        modifier = Modifier
            .then(
                if (onCheckedChange != null) {
                    Modifier
                        .minimumInteractiveComponentSize()
                        .toggleable(
                            value = checked,
                            enabled = enabled,
                            role = Role.Switch,
                            onValueChange = onCheckedChange
                        )
                        .semantics { contentDescription = label }
                } else {
                    Modifier
                }
            )
            .size(width = 46.dp, height = 27.dp)
            .clip(CircleShape)
            .background(track),
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            modifier = Modifier
                .offset(x = offset)
                .size(if (checked) 22.dp else 21.dp)
                .clip(CircleShape)
                .background(thumb)
        )
    }
}

@Composable
internal fun PeachBadge(text: String) {
    Text(
        text = text,
        style = AppText.Badge,
        color = AppPalette.OnPeach,
        maxLines = 1,
        modifier = Modifier
            .clip(CircleShape)
            .background(AppPalette.Peach)
            .padding(horizontal = 10.dp, vertical = 4.dp)
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AppSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    valueText: String,
    step: Float = 1f,
    onValueChange: (Float) -> Unit
) {
    val accent = MaterialTheme.colorScheme.primary
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(text = label, style = AppText.Tile, color = AppPalette.Cream)
            Text(text = valueText, style = AppText.Tile, color = AppPalette.Cream)
        }
        Slider(
            value = value.coerceIn(range),
            onValueChange = { onValueChange(((it / step).roundToInt() * step).coerceIn(range)) },
            valueRange = range,
            modifier = Modifier
                .height(36.dp)
                .semantics { contentDescription = label },
            thumb = {
                Box(
                    modifier = Modifier
                        .size(14.dp)
                        .clip(CircleShape)
                        .background(accent)
                )
            },
            track = { state ->
                val span = state.valueRange.endInclusive - state.valueRange.start
                val fraction = ((state.value - state.valueRange.start) / span).coerceIn(0f, 1f)
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                ) {
                    val radius = CornerRadius(size.height / 2f)
                    drawRoundRect(AppPalette.Track, cornerRadius = radius)
                    drawRoundRect(accent, size = Size(size.width * fraction, size.height), cornerRadius = radius)
                }
            }
        )
    }
}

/** One-of-many selector used on the detail pages. */
@Composable
internal fun SegmentedChoice(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(AppPalette.IconWell)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        options.forEachIndexed { index, option ->
            val selected = index == selectedIndex
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent)
                    .selectable(selected = selected, role = Role.RadioButton, onClick = { onSelect(index) }),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = option,
                    style = AppText.Tile,
                    color = if (selected) MaterialTheme.colorScheme.onPrimary else AppPalette.Cream,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
internal fun ScreenHeader(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = 4.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = AppText.ScreenTitle,
                color = AppPalette.Cream,
                modifier = Modifier.semantics { heading() }
            )
            Text(text = subtitle, style = AppText.ScreenSubtitle, color = AppPalette.CreamMuted)
        }
        trailing?.invoke()
    }
}

@Composable
internal fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = AppText.Section,
        color = AppPalette.Cream,
        modifier = modifier
            .padding(start = 4.dp)
            .semantics { heading() }
    )
}

@Composable
internal fun SmallIconButton(
    @DrawableRes icon: Int,
    label: String,
    tint: Color = AppPalette.Icon,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        AppIcon(icon, tint, contentDescription = label)
    }
}

/** Shown where a feature is on but Android has not granted Notification Access yet. */
@Composable
internal fun NotificationAccessCard(onClick: () -> Unit) {
    AppCard(border = AppPalette.PeachOutline, onClick = onClick) {
        CardRow(
            title = "Notification access needed",
            subtitle = "Tap to allow it in Android settings",
            leading = { AppIcon(R.drawable.ic_lock, AppPalette.Peach) },
            trailing = { Chevron() }
        )
    }
}
