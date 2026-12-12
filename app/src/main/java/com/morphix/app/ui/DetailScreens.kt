package com.morphix.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.morphix.app.R
import com.morphix.app.overlay.AnimationSpeed
import com.morphix.app.overlay.IslandMotionConfig
import com.morphix.app.overlay.IslandOverlayController
import com.morphix.app.overlay.rememberSystemReducedMotion
import com.morphix.app.permissions.NotificationAccessHelper
import com.morphix.app.providers.TimerActivityProvider
import com.morphix.app.settings.AnimationPreset
import com.morphix.app.settings.IslandSettings
import com.morphix.app.ui.theme.AppPalette
import com.morphix.app.ui.theme.AppText
import java.util.Locale

private const val MORPHIX_URL = "https://github.com/Sandy-Dev-Hub/Morphix"

@Composable
internal fun DetailScreen(page: DetailPage, model: DashboardModel, onBack: () -> Unit) {
    when (page) {
        DetailPage.SERVICE -> DetailScaffold("Service", onBack) { ServicePage(model) }
        DetailPage.ANIMATION -> DetailScaffold("Animation", onBack) { AnimationPage(model) }
        DetailPage.TIMER -> DetailScaffold("Timer & Stopwatch", onBack) { TimerPage(model) }
        DetailPage.PERMISSIONS -> DetailScaffold("Permissions", onBack) { PermissionsPage(model) }
        DetailPage.DIAGNOSTICS -> DetailScaffold("Diagnostics", onBack) { DiagnosticsPage(model) }
        DetailPage.ABOUT -> DetailScaffold("About Morphix", onBack) { AboutPage(model) }
        DetailPage.APP_PICKER -> AppPickerPage(model, onBack)
    }
}

@Composable
private fun DetailHeader(title: String, onBack: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(start = 8.dp, end = 19.dp, top = 16.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SmallIconButton(R.drawable.ic_back, "Back", AppPalette.Cream, onBack)
        Text(
            text = title,
            style = AppText.Headline,
            color = AppPalette.Cream,
            modifier = Modifier
                .padding(start = 4.dp)
                .semantics { heading() }
        )
    }
}

@Composable
private fun DetailScaffold(title: String, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier = Modifier.fillMaxSize()) {
        DetailHeader(title, onBack)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(start = 19.dp, end = 19.dp, top = 8.dp, bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(13.dp),
            content = content
        )
    }
}

@Composable
private fun PaddedCard(content: @Composable ColumnScope.() -> Unit) {
    AppCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content
        )
    }
}

@Composable
private fun SwitchRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(text = title, style = AppText.CardTitle, color = AppPalette.Cream)
            Text(text = subtitle, style = AppText.CardBody, color = AppPalette.CreamMuted)
        }
        AppSwitch(checked = checked, label = title, onCheckedChange = onChange)
    }
}

@Composable
private fun StatusRow(title: String, status: String, color: Color = AppPalette.CreamMuted) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(text = title, style = AppText.Tile, color = AppPalette.Cream)
        Text(text = status, style = AppText.Tile, color = color)
    }
}

@Composable
private fun BodyText(text: String) {
    Text(text = text, style = AppText.CardBody, color = AppPalette.CreamMuted)
}

@Composable
private fun ServicePage(model: DashboardModel) {
    val settings = model.settings
    PaddedCard {
        SwitchRow(
            title = "Morphix Service",
            subtitle = if (model.isRunning) "The island is on" else "The island is off",
            checked = model.isRunning,
            onChange = model.setServiceEnabled
        )
        SwitchRow(
            title = "Show pill when idle",
            subtitle = "Keep the pill on screen when nothing is active",
            checked = settings.showIdlePill,
            onChange = { model.update(settings.copy(showIdlePill = it)) }
        )
    }
    PaddedCard {
        AppSlider(
            label = "Alert duration",
            value = settings.alertDurationMs.toFloat(),
            range = IslandSettings.MIN_ALERT_DURATION_MS.toFloat()..IslandSettings.MAX_ALERT_DURATION_MS.toFloat(),
            valueText = String.format(Locale.US, "%.1f s", settings.alertDurationMs / 1000f),
            step = 500f,
            onValueChange = { model.update(settings.copy(alertDurationMs = it.toInt())) }
        )
    }
    PaddedCard {
        Text(text = "Gestures", style = AppText.CardTitle, color = AppPalette.Cream)
        BodyText("Tap opens the app\nLong-press expands\nTap outside closes\nSwipe switches or dismisses")
    }
}

@Composable
private fun AnimationPage(model: DashboardModel) {
    val settings = model.settings
    val reducedMotion by rememberSystemReducedMotion()
    PaddedCard {
        Text(text = "Style", style = AppText.CardTitle, color = AppPalette.Cream)
        SegmentedChoice(
            options = AnimationPreset.entries.map { it.label },
            selectedIndex = settings.animationPreset.ordinal
        ) { index ->
            val preset = AnimationPreset.entries[index]
            val motion = IslandMotionConfig.fromPreset(preset)
            model.updateAppearance(
                settings.copy(
                    animationPreset = preset,
                    motionStiffness = motion.stiffness,
                    motionDamping = motion.dampingRatio
                )
            )
        }
        Text(text = "Speed", style = AppText.CardTitle, color = AppPalette.Cream)
        SegmentedChoice(
            options = AnimationSpeed.entries.map { it.label },
            selectedIndex = settings.animationSpeed.ordinal
        ) { index ->
            model.updateAppearance(settings.copy(animationSpeed = AnimationSpeed.entries[index]))
        }
        if (reducedMotion) {
            BodyText("Android's \"Remove animations\" setting is on, so the island changes without motion.")
        }
    }
    PaddedCard {
        AppSlider(
            label = "Stiffness",
            value = settings.motionStiffness,
            range = IslandMotionConfig.MIN_STIFFNESS..IslandMotionConfig.MAX_STIFFNESS,
            valueText = settings.motionStiffness.toInt().toString(),
            onValueChange = { model.update(settings.copy(motionStiffness = it)) }
        )
        AppSlider(
            label = "Damping",
            value = settings.motionDamping,
            range = IslandMotionConfig.MIN_DAMPING_RATIO..IslandMotionConfig.MAX_DAMPING_RATIO,
            valueText = String.format(Locale.US, "%.2f", settings.motionDamping),
            step = 0.05f,
            onValueChange = { model.update(settings.copy(motionDamping = it)) }
        )
    }
    PaddedCard {
        SwitchRow(
            title = "Haptic feedback",
            subtitle = "A light vibration on tap, long-press and swipe",
            checked = settings.hapticsEnabled,
            onChange = { model.update(settings.copy(hapticsEnabled = it)) }
        )
    }
}

@Composable
private fun TimerPage(model: DashboardModel) {
    val snapshot by TimerActivityProvider.snapshot.collectAsState()

    fun start(action: () -> Unit) {
        // Starting one means the user wants to see it.
        if (!model.settings.timerEnabled) model.update(model.settings.copy(timerEnabled = true))
        action()
    }

    PaddedCard {
        if (snapshot.isActive) {
            BodyText(snapshot.label)
            Text(text = snapshot.formattedTime, style = AppText.ScreenTitle, color = AppPalette.Peach)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (!snapshot.isFinished) {
                    Button(onClick = {
                        if (snapshot.isPaused) TimerActivityProvider.resume() else TimerActivityProvider.pause()
                    }) { Text(if (snapshot.isPaused) "Resume" else "Pause") }
                }
                OutlinedButton(onClick = { TimerActivityProvider.cancel() }) {
                    Text(if (snapshot.isFinished) "Dismiss" else "Cancel")
                }
            }
        } else {
            BodyText("Start a timer or stopwatch. It stays accurate with the screen off.")
        }
    }
    PaddedCard {
        Text(text = "Timer", style = AppText.CardTitle, color = AppPalette.Cream)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf(1, 5, 10).forEach { minutes ->
                OutlinedButton(
                    onClick = { start { TimerActivityProvider.startTimer(minutes * 60_000L, "${minutes}m Timer") } },
                    modifier = Modifier.weight(1f)
                ) { Text("$minutes min", maxLines = 1) }
            }
        }
        Button(
            onClick = { start { TimerActivityProvider.startStopwatch("Stopwatch") } },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Start stopwatch") }
    }
    if (!model.isRunning) BodyText("Morphix Service is off, so the timer will not show on the island.")
}

@Composable
private fun PermissionsPage(model: DashboardModel) {
    val context = LocalContext.current

    @Composable
    fun permission(title: String, subtitle: String, granted: Boolean, missing: String, onClick: () -> Unit) {
        AppCard(onClick = onClick) {
            CardRow(
                title = title,
                subtitle = subtitle,
                leading = {
                    AppIcon(
                        if (granted) R.drawable.ic_check else R.drawable.ic_lock,
                        if (granted) AppPalette.Green else AppPalette.Peach
                    )
                },
                trailing = {
                    Text(
                        text = if (granted) "Granted" else missing,
                        style = AppText.Badge,
                        color = if (granted) AppPalette.Green else AppPalette.Peach
                    )
                }
            )
        }
    }

    permission(
        title = "Display over other apps",
        subtitle = "Shows the island on screen",
        granted = model.hasOverlayPermission,
        missing = "Required",
        onClick = model.openPermissionScreen
    )
    permission(
        title = "Notification access",
        subtitle = "Music, alerts, calls and live activities",
        granted = model.hasNotificationAccess,
        missing = "Optional",
        onClick = {
            if (model.hasNotificationAccess) {
                NotificationAccessHelper.openNotificationListenerSettings(context)
            } else {
                model.requestNotificationAccess()
            }
        }
    )
    permission(
        title = "Status notification",
        subtitle = "A quick Stop button while Morphix runs",
        granted = model.hasNotificationPermission,
        missing = "Optional",
        onClick = { NotificationAccessHelper.openAppInfoSettings(context) }
    )
}

@Composable
private fun DiagnosticsPage(model: DashboardModel) {
    val cutout by IslandOverlayController.cutoutInfo.collectAsState()
    val taps by IslandOverlayController.tapCount.collectAsState()
    val longPresses by IslandOverlayController.longPressCount.collectAsState()
    val lastTap by IslandOverlayController.lastTapTime.collectAsState()
    val lastSwipe by IslandOverlayController.lastSwipeAction.collectAsState()

    PaddedCard {
        Text(text = "Service", style = AppText.CardTitle, color = AppPalette.Cream)
        StatusRow(
            "Overlay service",
            if (model.isRunning) "Running" else "Stopped",
            if (model.isRunning) AppPalette.Green else AppPalette.Peach
        )
        StatusRow(
            "Notification access",
            if (model.hasNotificationAccess) "Connected" else "Not granted",
            if (model.hasNotificationAccess) AppPalette.Green else AppPalette.Peach
        )
        StatusRow("Camera cutout", cutout?.type?.name?.lowercase()?.replaceFirstChar { it.uppercase() } ?: "Unknown")
    }
    PaddedCard {
        Text(text = "Island activity since launch", style = AppText.CardTitle, color = AppPalette.Cream)
        StatusRow("Taps", taps.toString())
        StatusRow("Long-presses", longPresses.toString())
        StatusRow("Last tap", lastTap ?: "None yet")
        StatusRow("Last swipe", lastSwipe ?: "None yet")
    }
}

@Composable
private fun AboutPage(model: DashboardModel) {
    val context = LocalContext.current
    PaddedCard {
        Text(text = "Morphix v${rememberVersionName()}", style = AppText.CardTitle, color = AppPalette.Cream)
        BodyText("Open source (MIT). No internet permission, no tracking, no ads and no Accessibility Service.")
        BodyText("Uses the Google Sans typeface (SIL Open Font License 1.1) and Material Icons (Apache 2.0).")
    }
    AppCard(onClick = { openWebPage(context, MORPHIX_URL) }) {
        CardRow(
            title = "View on GitHub",
            subtitle = "Source code and releases",
            leading = { AppIcon(R.drawable.ic_open, AppPalette.Icon) },
            trailing = { Chevron() }
        )
    }
    AppCard(onClick = model.replayOnboarding) {
        CardRow(
            title = "Replay introduction",
            subtitle = "See the welcome screen again",
            leading = { AppIcon(R.drawable.ic_refresh, AppPalette.Icon) },
            trailing = { Chevron() }
        )
    }
}

@Composable
private fun AppPickerPage(model: DashboardModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val settings = model.settings
    val apps by produceState<List<FilterApp>?>(initialValue = null) {
        value = AppCatalog.launchableApps(context)
    }
    Column(modifier = Modifier.fillMaxSize()) {
        DetailHeader("Add apps", onBack)
        Text(
            text = "Added apps appear in App Filters, where you can turn their alerts off.",
            style = AppText.CardBody,
            color = AppPalette.CreamMuted,
            modifier = Modifier.padding(horizontal = 23.dp)
        )
        Spacer(modifier = Modifier.height(12.dp))
        val loaded = apps
        if (loaded == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            return@Column
        }
        LazyColumn(modifier = Modifier.padding(horizontal = 19.dp)) {
            items(loaded, key = { it.packageName }) { app ->
                val listed = app.packageName in settings.listedNotificationPackages
                FilterAppRow(
                    app = app,
                    modifier = Modifier.clickable(
                        role = Role.Checkbox,
                        onClickLabel = if (listed) "Remove from list" else "Add to list"
                    ) {
                        val current = settings.listedNotificationPackages
                        model.update(
                            settings.copy(
                                listedNotificationPackages =
                                    if (listed) current - app.packageName else current + app.packageName
                            )
                        )
                    }
                ) {
                    AppIcon(
                        if (listed) R.drawable.ic_check else R.drawable.ic_add,
                        if (listed) MaterialTheme.colorScheme.primary else AppPalette.CreamMuted,
                        contentDescription = if (listed) "Added" else null
                    )
                }
            }
        }
    }
}
