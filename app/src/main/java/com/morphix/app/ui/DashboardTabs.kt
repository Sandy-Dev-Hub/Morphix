package com.morphix.app.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.morphix.app.R
import com.morphix.app.overlay.IslandOverlayController
import com.morphix.app.providers.NotificationActivityProvider
import com.morphix.app.settings.IslandSettings
import com.morphix.app.ui.theme.AppPalette
import com.morphix.app.ui.theme.AppText
import com.morphix.app.ui.theme.IslandAccent
import com.morphix.app.ui.theme.IslandThemeStyle
import kotlin.math.roundToInt

/** Scrolling page body shared by the tabs. [backdrop] stays put behind the content. */
@Composable
internal fun TabScaffold(
    spacing: Int,
    backdrop: @Composable BoxScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit
) {
    Box(modifier = Modifier.fillMaxSize()) {
        backdrop()
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .statusBarsPadding()
                .padding(start = 19.dp, end = 19.dp, top = 26.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(spacing.dp),
            content = content
        )
    }
}

// ---------------------------------------------------------------------------------------- Home

@Composable
internal fun HomeTab(model: DashboardModel) {
    val context = LocalContext.current
    val version = rememberVersionName()
    TabScaffold(
        spacing = 0,
        backdrop = {
            HeaderWaves(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(top = 62.dp)
                    .size(width = 190.dp, height = 96.dp)
            )
        }
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MorphixMark(
                    modifier = Modifier
                        .padding(top = 4.dp)
                        .size(width = 48.dp, height = 28.dp)
                )
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(text = "Morphix", style = AppText.ScreenTitle, color = AppPalette.Cream)
                    Text(
                        text = "Beyond the Notch",
                        style = AppText.ScreenSubtitle,
                        color = AppPalette.CreamMuted
                    )
                }
            }
            Text(
                text = "v$version",
                style = AppText.Badge,
                color = AppPalette.Icon,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color(0xFF413E3C))
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            )
        }
        Spacer(modifier = Modifier.height(40.dp))
        Text(
            text = "Your Android,\nwith a Dynamic Island.",
            style = AppText.Headline,
            color = AppPalette.Cream,
            modifier = Modifier.padding(start = 4.dp)
        )
        Spacer(modifier = Modifier.height(30.dp))
        PhonePreview(settings = model.settings, modifier = Modifier.padding(horizontal = 12.dp))

        AppCard {
            CardRow(
                title = "Morphix Service",
                subtitle = "Enable the island experience",
                leading = {
                    IconWell(
                        icon = R.drawable.ic_power,
                        tint = if (model.isRunning) MaterialTheme.colorScheme.onPrimary else AppPalette.CreamMuted,
                        background = if (model.isRunning) {
                            lerp(MaterialTheme.colorScheme.primary, Color.White, 0.2f)
                        } else {
                            AppPalette.SwitchOff
                        }
                    )
                },
                trailing = {
                    AppSwitch(
                        checked = model.isRunning,
                        label = "Morphix Service",
                        onCheckedChange = model.setServiceEnabled
                    )
                }
            )
        }
        Spacer(modifier = Modifier.height(26.dp))
        SectionTitle("Quick Actions")
        Spacer(modifier = Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            QuickAction(R.drawable.ic_palette, "Customize\nLook & Feel", Modifier.weight(1f)) {
                model.openTab(DashboardTab.STUDIO)
            }
            QuickAction(R.drawable.ic_activities, "Live\nActivities", Modifier.weight(1f)) {
                model.openTab(DashboardTab.ACTIVITIES)
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            QuickAction(R.drawable.ic_bell, "Notifications\n& Filters", Modifier.weight(1f)) {
                model.openTab(DashboardTab.ALERTS)
            }
            AppCard(
                modifier = Modifier.weight(1f),
                onClick = { openSpideyProject(context) },
                onClickLabel = "Read about SPIDEY on GitHub"
            ) {
                TileRow(R.drawable.ic_rocket) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(text = "SPIDEY", style = AppText.Tile, color = AppPalette.Icon)
                        PeachBadge("Coming soon")
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickAction(
    @DrawableRes icon: Int,
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    AppCard(modifier = modifier, onClick = onClick) {
        TileRow(icon) {
            Text(
                text = label,
                style = AppText.Tile,
                color = AppPalette.Cream,
                modifier = Modifier.weight(1f)
            )
            AppIcon(R.drawable.ic_chevron, AppPalette.CreamMuted, size = 20.dp)
        }
    }
}

@Composable
private fun TileRow(
    @DrawableRes icon: Int,
    content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 76.dp)
            .padding(start = 10.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconWell(icon = icon, tint = AppPalette.PeachIcon, size = 40.dp, iconSize = 22.dp)
        Spacer(modifier = Modifier.width(8.dp))
        content()
    }
}

// -------------------------------------------------------------------------------------- Studio

@Composable
internal fun StudioTab(model: DashboardModel) {
    val settings = model.settings
    var showPosition by rememberSaveable { mutableStateOf(false) }
    TabScaffold(spacing = 0) {
        ScreenHeader(title = "Studio", subtitle = "Design your island, your way.") {
            SmallIconButton(
                icon = R.drawable.ic_brush,
                label = "Preview the island",
                tint = lerp(MaterialTheme.colorScheme.primary, Color.White, 0.4f),
                onClick = { IslandOverlayController.previewPlacement() }
            )
        }
        Spacer(modifier = Modifier.height(34.dp))

        SectionTitle("Theme")
        Spacer(modifier = Modifier.height(4.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            IslandThemeStyle.entries.forEach { theme ->
                ThemeChoice(
                    theme = theme,
                    selected = settings.islandTheme == theme,
                    onSelect = {
                        model.updateAppearance(
                            settings.copy(
                                islandTheme = theme,
                                isWhitePill = theme == IslandThemeStyle.FROST
                            )
                        )
                    }
                )
            }
        }
        Spacer(modifier = Modifier.height(30.dp))

        SectionTitle("Accent Color")
        Spacer(modifier = Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            IslandAccent.entries.forEach { accent ->
                AccentChoice(
                    accent = accent,
                    selected = settings.accentColor == accent,
                    onSelect = { model.updateAppearance(settings.copy(accentColor = accent)) }
                )
            }
        }
        Spacer(modifier = Modifier.height(20.dp))

        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionTitle("Island Size & Position", modifier = Modifier.weight(1f))
            SmallIconButton(
                icon = R.drawable.ic_tune,
                label = if (showPosition) "Hide position controls" else "Show position controls",
                tint = if (showPosition) MaterialTheme.colorScheme.primary else AppPalette.Icon,
                onClick = { showPosition = !showPosition }
            )
        }
        AppCard {
            Column(
                modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = 14.dp, bottom = 6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                DpSlider("Width", settings.widthDp, IslandSettings.MIN_WIDTH_DP..IslandSettings.MAX_WIDTH_DP) {
                    model.updateAppearance(settings.copy(widthDp = it))
                }
                DpSlider("Height", settings.heightDp, IslandSettings.MIN_HEIGHT_DP..IslandSettings.MAX_HEIGHT_DP) {
                    model.updateAppearance(settings.copy(heightDp = it))
                }
                DpSlider(
                    "Corner Radius",
                    settings.cornerRadiusDp,
                    IslandSettings.MIN_CORNER_RADIUS_DP..IslandSettings.MAX_CORNER_RADIUS_DP
                ) {
                    model.updateAppearance(settings.copy(cornerRadiusDp = it))
                }
                AnimatedVisibility(visible = showPosition) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        DpSlider(
                            "Left / Right",
                            settings.offsetXdp,
                            IslandSettings.MIN_OFFSET_X_DP..IslandSettings.MAX_OFFSET_X_DP
                        ) {
                            model.updateAppearance(settings.copy(offsetXdp = it))
                        }
                        DpSlider(
                            "Up / Down",
                            settings.offsetYdp,
                            IslandSettings.MIN_OFFSET_Y_DP..IslandSettings.MAX_OFFSET_Y_DP
                        ) {
                            model.updateAppearance(settings.copy(offsetYdp = it))
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(22.dp))

        AppCard(onClick = { model.openPage(DetailPage.ANIMATION) }) {
            CardRow(
                title = "Animation",
                subtitle = "Island entry & exit style",
                leading = { IconWell(R.drawable.ic_wave, tint = AppPalette.PeachIcon) },
                trailing = { Chevron() }
            )
        }
    }
}

@Composable
private fun DpSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit
) {
    AppSlider(
        label = label,
        value = value,
        range = range,
        valueText = "${value.roundToInt()} dp",
        onValueChange = onChange
    )
}

@Composable
private fun ThemeChoice(theme: IslandThemeStyle, selected: Boolean, onSelect: () -> Unit) {
    val accent = MaterialTheme.colorScheme.primary
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier = Modifier.selectable(
            selected = selected,
            role = Role.RadioButton,
            interactionSource = null,
            indication = null,
            onClick = onSelect
        ),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(modifier = Modifier.padding(top = 8.dp, end = 8.dp)) {
            Box(
                modifier = Modifier
                    .size(width = 88.dp, height = 64.dp)
                    .clip(shape)
                    .background(theme.containerColor)
                    .drawBehind {
                        val glow = if (theme.isLight) Color(0xFF6E6259) else Color.White
                        drawRect(
                            Brush.radialGradient(
                                listOf(glow.copy(alpha = if (theme.isLight) 0.5f else 0.2f), Color.Transparent),
                                center = Offset(size.width / 2f, size.height * 0.95f),
                                radius = size.width * 0.3f
                            )
                        )
                    }
                    .border(
                        width = if (selected) 2.dp else 1.dp,
                        color = if (selected) lerp(accent, Color.White, 0.6f) else theme.borderColor.copy(alpha = 0.4f),
                        shape = shape
                    )
            )
            if (selected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 8.dp, y = (-6).dp)
                        .size(25.dp)
                        .clip(CircleShape)
                        .background(accent),
                    contentAlignment = Alignment.Center
                ) {
                    AppIcon(R.drawable.ic_check, MaterialTheme.colorScheme.onPrimary, size = 16.dp)
                }
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = theme.label,
            style = AppText.Tile,
            color = if (selected) AppPalette.Cream else AppPalette.CreamMuted,
            modifier = Modifier.padding(end = 8.dp)
        )
    }
}

@Composable
private fun AccentChoice(accent: IslandAccent, selected: Boolean, onSelect: () -> Unit) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .semantics { contentDescription = "${accent.label} accent" }
            .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(accent.darkSurfaceColor),
            contentAlignment = Alignment.Center
        ) {
            if (selected) AppIcon(R.drawable.ic_check, accent.onAccentColor, size = 20.dp)
        }
    }
}

// ---------------------------------------------------------------------------------- Activities

@Composable
internal fun ActivitiesTab(model: DashboardModel) {
    val context = LocalContext.current
    val settings = model.settings
    TabScaffold(
        spacing = 13,
        backdrop = {
            FooterWaves(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(58.dp)
            )
        }
    ) {
        ScreenHeader(
            title = "Activities",
            subtitle = "Manage what shows on your island.",
            modifier = Modifier.padding(bottom = 14.dp)
        )
        if (!model.hasNotificationAccess && (settings.musicEnabled || settings.liveActivitiesEnabled)) {
            NotificationAccessCard(onClick = model.requestNotificationAccess)
        }
        ActivityCard(
            icon = R.drawable.ic_music,
            title = "Music Controls",
            subtitle = "Show current media with controls",
            checked = settings.musicEnabled,
            onCheckedChange = { enable ->
                model.update(settings.copy(musicEnabled = enable))
                if (enable && !model.hasNotificationAccess) model.requestNotificationAccess()
            }
        )
        ActivityCard(
            icon = R.drawable.ic_timer,
            title = "Timer & Stopwatch",
            subtitle = "Quick access in the island",
            checked = settings.timerEnabled,
            onCheckedChange = { model.update(settings.copy(timerEnabled = it)) },
            onClick = { model.openPage(DetailPage.TIMER) }
        )
        ActivityCard(
            icon = R.drawable.ic_bolt,
            title = "System Alerts",
            subtitle = "Charging, battery, silent & more",
            checked = settings.systemAlertsEnabled,
            onCheckedChange = { model.update(settings.copy(systemAlertsEnabled = it)) }
        )
        ActivityCard(
            icon = R.drawable.ic_layers,
            title = "Live Activities",
            subtitle = "Ongoing tasks at a glance",
            checked = settings.liveActivitiesEnabled,
            onCheckedChange = { enable ->
                model.update(settings.copy(liveActivitiesEnabled = enable))
                if (enable && !model.hasNotificationAccess) model.requestNotificationAccess()
            }
        )
        Spacer(modifier = Modifier.height(4.dp))
        SpideyCard(onClick = { openSpideyProject(context) })
        Spacer(modifier = Modifier.height(44.dp))
    }
}

@Composable
private fun ActivityCard(
    @DrawableRes icon: Int,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    onClick: (() -> Unit)? = null
) {
    AppCard(onClick = onClick) {
        CardRow(
            title = title,
            subtitle = subtitle,
            leading = { AppIcon(icon, AppPalette.Icon, size = 26.dp) },
            trailing = { AppSwitch(checked = checked, label = title, onCheckedChange = onCheckedChange) }
        )
    }
}

/** Upcoming feature: the switch is only an illustration, and the whole card opens the project page. */
@Composable
private fun SpideyCard(onClick: () -> Unit) {
    AppCard(
        border = AppPalette.PeachOutline,
        onClick = onClick,
        onClickLabel = "Read about SPIDEY on GitHub"
    ) {
        Row(modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 14.dp, bottom = 16.dp)) {
            IconWell(R.drawable.ic_sparkle)
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "SPIDEY Assistant",
                        style = AppText.CardTitle,
                        color = AppPalette.Cream,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    PeachBadge("In Development")
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Voice assistant for quick actions",
                    style = AppText.CardBody,
                    color = AppPalette.CreamMuted
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AppIcon(R.drawable.ic_lock, AppPalette.PeachIcon, size = 15.dp)
                    Text(
                        text = "Coming soon",
                        style = AppText.CardBody,
                        color = AppPalette.PeachIcon,
                        modifier = Modifier
                            .padding(start = 5.dp)
                            .weight(1f)
                    )
                    AppSwitch(checked = false, label = "SPIDEY", enabled = false, onCheckedChange = null)
                }
            }
        }
    }
}

// -------------------------------------------------------------------------------------- Alerts

@Composable
internal fun AlertsTab(model: DashboardModel) {
    val context = LocalContext.current
    val settings = model.settings
    val seenApps by NotificationActivityProvider.seenApps.collectAsState()
    var apps by remember { mutableStateOf<List<FilterApp>>(emptyList()) }
    LaunchedEffect(
        seenApps,
        settings.listedNotificationPackages,
        settings.blockedNotificationPackages
    ) {
        apps = AppCatalog.filterList(
            context = context,
            chosen = settings.listedNotificationPackages + settings.blockedNotificationPackages,
            seen = seenApps.map { it.packageName }
        )
    }

    TabScaffold(spacing = 0) {
        ScreenHeader(title = "Notifications", subtitle = "Control which app alerts appear.")
        Spacer(modifier = Modifier.height(34.dp))
        if (settings.notificationsEnabled && !model.hasNotificationAccess) {
            NotificationAccessCard(onClick = model.requestNotificationAccess)
            Spacer(modifier = Modifier.height(13.dp))
        }
        AppCard {
            CardRow(
                title = "Privacy Mode",
                subtitle = "Hide message content on island",
                minHeight = 80.dp,
                leading = { IconWell(R.drawable.ic_shield) },
                trailing = {
                    AppSwitch(
                        checked = settings.privacyModeEnabled,
                        label = "Privacy Mode",
                        onCheckedChange = { model.update(settings.copy(privacyModeEnabled = it)) }
                    )
                }
            )
        }
        Spacer(modifier = Modifier.height(24.dp))
        Row(
            modifier = Modifier.padding(end = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                SectionTitle("App Filters")
                Text(
                    text = if (settings.notificationsEnabled) {
                        "Choose which apps can show alerts."
                    } else {
                        "Turn on to show app alerts."
                    },
                    style = AppText.CardBody,
                    color = AppPalette.CreamMuted,
                    modifier = Modifier.padding(start = 4.dp)
                )
            }
            AppSwitch(
                checked = settings.notificationsEnabled,
                label = "Show app alerts",
                onCheckedChange = { enable ->
                    model.update(settings.copy(notificationsEnabled = enable))
                    if (enable && !model.hasNotificationAccess) model.requestNotificationAccess()
                }
            )
        }
        Spacer(modifier = Modifier.height(12.dp))
        if (apps.isNotEmpty()) {
            AppCard(modifier = Modifier.alpha(if (settings.notificationsEnabled) 1f else 0.5f)) {
                apps.forEach { app ->
                    val allowed = app.packageName !in settings.blockedNotificationPackages
                    FilterAppRow(app) {
                        AppSwitch(
                            checked = allowed,
                            label = "Alerts from ${app.label}",
                            enabled = settings.notificationsEnabled,
                            onCheckedChange = { allow ->
                                val blocked = settings.blockedNotificationPackages
                                model.update(
                                    settings.copy(
                                        blockedNotificationPackages =
                                            if (allow) blocked - app.packageName else blocked + app.packageName,
                                        // Keep it listed after it is allowed again.
                                        listedNotificationPackages =
                                            settings.listedNotificationPackages + app.packageName
                                    )
                                )
                            }
                        )
                    }
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
        }
        AppCard(onClick = { model.openPage(DetailPage.APP_PICKER) }) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 54.dp)
                    .padding(start = 16.dp, end = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(modifier = Modifier.width(37.dp), contentAlignment = Alignment.Center) {
                    AppIcon(R.drawable.ic_add, AppPalette.Icon)
                }
                Text(
                    text = "Add More Apps",
                    style = AppText.CardTitle,
                    color = AppPalette.Cream,
                    modifier = Modifier
                        .padding(start = 14.dp)
                        .weight(1f)
                )
                Chevron()
            }
        }
    }
}

// ------------------------------------------------------------------------------------ Settings

@Composable
internal fun SettingsTab(model: DashboardModel) {
    val version = rememberVersionName()
    TabScaffold(
        spacing = 18,
        backdrop = {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .fillMaxWidth(0.4f)
                    .fillMaxHeight(0.36f)
                    .background(
                        Brush.radialGradient(
                            listOf(Color(0xFF223450), Color.Transparent),
                            center = Offset(Float.POSITIVE_INFINITY, 300f),
                            radius = 420f
                        )
                    )
            )
        }
    ) {
        ScreenHeader(
            title = "Settings",
            subtitle = "Manage permissions, status and more.",
            modifier = Modifier.padding(bottom = 16.dp)
        )
        AppCard(
            modifier = Modifier.padding(bottom = 6.dp),
            color = if (model.isRunning) AppPalette.GreenCard else AppPalette.Card,
            border = if (model.isRunning) AppPalette.GreenOutline else null,
            onClick = { model.openPage(DetailPage.SERVICE) }
        ) {
            CardRow(
                title = if (model.isRunning) "Service Running" else "Service Stopped",
                subtitle = if (model.isRunning) "Morphix is active and working" else "Tap to turn the island on",
                minHeight = 82.dp,
                leading = {
                    IconWell(
                        icon = if (model.isRunning) R.drawable.ic_check else R.drawable.ic_power,
                        tint = if (model.isRunning) Color(0xFF14210F) else AppPalette.CreamMuted,
                        size = 32.dp,
                        iconSize = 20.dp,
                        background = if (model.isRunning) AppPalette.Green else AppPalette.SwitchOff
                    )
                },
                trailing = { Chevron(if (model.isRunning) AppPalette.Green else AppPalette.CreamMuted) }
            )
        }
        SettingsCard(R.drawable.ic_shield, "Permissions", "Required access to run properly") {
            model.openPage(DetailPage.PERMISSIONS)
        }
        SettingsCard(R.drawable.ic_pulse, "Diagnostics", "Check service status & logs") {
            model.openPage(DetailPage.DIAGNOSTICS)
        }
        SettingsCard(R.drawable.ic_refresh, "Reset Preferences", "Restore default settings", model.requestReset)
        SettingsCard(R.drawable.ic_info, "About Morphix", "v$version") {
            model.openPage(DetailPage.ABOUT)
        }
    }
}

@Composable
private fun SettingsCard(
    @DrawableRes icon: Int,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    AppCard(onClick = onClick) {
        CardRow(
            title = title,
            subtitle = subtitle,
            minHeight = 82.dp,
            leading = { AppIcon(icon, AppPalette.Icon, size = 27.dp) },
            trailing = { Chevron() }
        )
    }
}
