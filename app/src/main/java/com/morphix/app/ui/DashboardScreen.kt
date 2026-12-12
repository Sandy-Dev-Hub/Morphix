package com.morphix.app.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.morphix.app.overlay.AnimationSpeed
import com.morphix.app.overlay.IslandGeometry
import com.morphix.app.overlay.IslandGestureRules
import com.morphix.app.overlay.IslandMotionConfig
import com.morphix.app.overlay.IslandOverlayController
import com.morphix.app.overlay.IslandSwipeOutcome
import com.morphix.app.overlay.MorphixIslandPill
import com.morphix.app.overlay.MorphixOverlayService
import com.morphix.app.overlay.cornerAsDp
import com.morphix.app.overlay.heightAsDp
import com.morphix.app.overlay.interpolateIslandGeometry
import com.morphix.app.overlay.rememberIslandMorphProgress
import com.morphix.app.overlay.rememberSystemReducedMotion
import com.morphix.app.overlay.widthAsDp
import com.morphix.app.permissions.NotificationAccessHelper
import com.morphix.app.permissions.OverlayPermissionHelper
import com.morphix.app.permissions.rememberNotificationAccessState
import com.morphix.app.permissions.rememberOverlayPermissionState
import com.morphix.app.providers.LiveNotificationProvider
import com.morphix.app.providers.MusicActivityProvider
import com.morphix.app.providers.NotificationActivityProvider
import com.morphix.app.providers.SpideyActivityProvider
import com.morphix.app.providers.TimerActivityProvider
import com.morphix.app.settings.AnimationPreset
import com.morphix.app.settings.IslandSettings
import com.morphix.app.settings.IslandSettingsRepository
import com.morphix.app.ui.theme.IslandAccent
import com.morphix.app.ui.theme.IslandThemeStyle
import com.morphix.app.ui.theme.MorphixColors
import com.morphix.app.ui.theme.MorphixThemeTokens
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun DashboardScreen(
    onOpenPermissionScreen: () -> Unit = {},
    onReplayOnboarding: () -> Unit = {}
) {
    val context = LocalContext.current
    val spacing = MorphixThemeTokens.spacing
    val scope = rememberCoroutineScope()
    val settingsRepo = remember(context) { IslandSettingsRepository(context) }

    val hasOverlayPermission by rememberOverlayPermissionState()
    val hasNotificationAccess by rememberNotificationAccessState()
    val isServiceRunning by MorphixOverlayService.isRunning.collectAsState()
    val isShowing by IslandOverlayController.isShowing.collectAsState()
    val cutoutInfo by IslandOverlayController.cutoutInfo.collectAsState()
    val tapCount by IslandOverlayController.tapCount.collectAsState()
    val longPressCount by IslandOverlayController.longPressCount.collectAsState()
    val lastTapTime by IslandOverlayController.lastTapTime.collectAsState()
    val lastSwipeAction by IslandOverlayController.lastSwipeAction.collectAsState()
    val timerSnapshot by TimerActivityProvider.snapshot.collectAsState()
    val musicState by MusicActivityProvider.mediaState.collectAsState()
    val seenNotificationApps by NotificationActivityProvider.seenApps.collectAsState()
    val savedSettings by settingsRepo.settings.collectAsState(initial = IslandSettings.DEFAULT)

    var showNotificationAccessDialog by remember { mutableStateOf(false) }

    var previewExpanded by remember { mutableStateOf(false) }
    var previewShowActions by remember { mutableStateOf(false) }
    val systemReducedMotion by rememberSystemReducedMotion()

    LaunchedEffect(savedSettings, hasNotificationAccess) {
        IslandOverlayController.applySettings(context, savedSettings)
        if (savedSettings.musicEnabled && hasNotificationAccess) {
            MusicActivityProvider.attachContext(context)
            MusicActivityProvider.setEnabled(true)
        } else if (!hasNotificationAccess) {
            MusicActivityProvider.stop()
        }
        NotificationActivityProvider.attachContext(context)
        NotificationActivityProvider.updateConfig(
            enabled = savedSettings.notificationsEnabled,
            blocked = savedSettings.blockedNotificationPackages
        )
        LiveNotificationProvider.attachContext(context)
        LiveNotificationProvider.updateConfig(
            enabled = savedSettings.liveActivitiesEnabled,
            blocked = savedSettings.blockedNotificationPackages
        )
        if (hasNotificationAccess) {
            NotificationActivityProvider.onAccessConnected()
            NotificationActivityProvider.start()
        } else {
            NotificationActivityProvider.onAccessRevoked()
            LiveNotificationProvider.onAccessRevoked()
        }
    }

    fun updateSettings(newSettings: IslandSettings) {
        val safe = newSettings.clamped()
        IslandOverlayController.applySettings(context, safe)
        scope.launch { settingsRepo.save(safe) }
    }

    /** For size, position and colour changes: shows the island briefly, since it may be hidden. */
    fun updateAppearance(newSettings: IslandSettings) {
        updateSettings(newSettings)
        IslandOverlayController.previewPlacement()
    }

    var hasNotificationPermission by remember {
        mutableStateOf(isNotificationPermissionGranted(context))
    }
    var showNotificationRationale by remember { mutableStateOf(false) }
    var askedNotificationThisSession by remember { mutableStateOf(false) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasNotificationPermission = isNotificationPermissionGranted(context)
                if (!OverlayPermissionHelper.isGranted(context) && MorphixOverlayService.isRunning.value) {
                    MorphixOverlayService.stop(context)
                    scope.launch { settingsRepo.setIslandEnabled(false) }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotificationPermission = granted || isNotificationPermissionGranted(context)
        askedNotificationThisSession = true
        scope.launch { settingsRepo.setIslandEnabled(true) }
        MorphixOverlayService.start(context)
    }

    fun toggleIslandService(enable: Boolean) {
        if (!enable) {
            scope.launch { settingsRepo.setIslandEnabled(false) }
            MorphixOverlayService.stop(context)
            return
        }
        if (!hasOverlayPermission) {
            scope.launch { settingsRepo.setIslandEnabled(false) }
            onOpenPermissionScreen()
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !hasNotificationPermission &&
            !askedNotificationThisSession
        ) {
            showNotificationRationale = true
        } else {
            scope.launch { settingsRepo.setIslandEnabled(true) }
            MorphixOverlayService.start(context)
        }
    }

    if (showNotificationAccessDialog) {
        AlertDialog(
            onDismissRequest = { showNotificationAccessDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            title = {
                Text(
                    text = "Notification Access",
                    color = MaterialTheme.colorScheme.onSurface
                )
            },
            text = {
                Text(
                    text = "Android requires Notification Access so Morphix can read media sessions, notifications, calls and other ongoing activities. Morphix never logs or uploads any of this content.\n\nSideloaded APK note: if Morphix is greyed out in Notification Access, open App Info -> tap ⋮ (top right) -> Allow restricted settings first.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showNotificationAccessDialog = false
                        NotificationAccessHelper.openNotificationListenerSettings(context)
                    }
                ) {
                    Text("Notification Access")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showNotificationAccessDialog = false
                        NotificationAccessHelper.openAppInfoSettings(context)
                    }
                ) {
                    Text("App Info")
                }
            }
        )
    }

    if (showNotificationRationale) {
        AlertDialog(
            onDismissRequest = { showNotificationRationale = false },
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            title = {
                Text(
                    text = "Optional Service Notification",
                    color = MaterialTheme.colorScheme.onSurface
                )
            },
            text = {
                Text(
                    text = "Morphix runs a lightweight foreground service to keep the island visible. Allowing notifications lets Android show its status notification with a quick Stop button. If you deny this, the island still works normally.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showNotificationRationale = false
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            MorphixOverlayService.start(context)
                        }
                    }
                ) {
                    Text("Continue")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showNotificationRationale = false
                        askedNotificationThisSession = true
                        scope.launch { settingsRepo.setIslandEnabled(true) }
                        MorphixOverlayService.start(context)
                    }
                ) {
                    Text("Skip")
                }
            }
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(spacing.lg),
            verticalArrangement = Arrangement.spacedBy(spacing.md)
        ) {
            // 1. Branding header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(spacing.xxs)) {
                    Text(
                        text = "Morphix",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Beyond the Notch",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StatusBadge(
                    label = if (isServiceRunning && isShowing) "Active" else "Off",
                    isPositive = isServiceRunning && isShowing
                )
            }

            // 2. Live Preview (matches real island)
            DashboardSectionCard(title = "Live Preview") {
                val compactCorner = savedSettings.cornerRadiusDp.coerceAtMost(savedSettings.heightDp / 2f)
                val previewProgress = rememberIslandMorphProgress(
                    targetExpanded = previewExpanded,
                    motionConfig = savedSettings.motionConfig(reducedMotion = systemReducedMotion)
                )
                val previewGeo = interpolateIslandGeometry(
                    compact = IslandGeometry(savedSettings.widthDp, savedSettings.heightDp, compactCorner),
                    expanded = IslandGeometry(280f, 120f, 28f),
                    progress = previewProgress.value
                )

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(if (previewExpanded) 144.dp else 80.dp)
                        .clip(MaterialTheme.shapes.small)
                        .background(Color(0xFF070709))
                        .padding(top = 12.dp),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Box(
                        modifier = Modifier.offset(
                            x = (savedSettings.offsetXdp * 0.5f).dp,
                            y = (savedSettings.offsetYdp * 0.25f).coerceAtLeast(0f).dp
                        )
                    ) {
                        MorphixIslandPill(
                            width = previewGeo.widthAsDp(),
                            height = previewGeo.heightAsDp(),
                            cornerRadius = previewGeo.cornerAsDp(),
                            morphProgress = previewProgress.value,
                            isWhitePill = savedSettings.isWhitePill,
                            islandTheme = savedSettings.islandTheme,
                            islandAccent = savedSettings.accentColor,
                            accentColor = savedSettings.accentColor.colorFor(savedSettings.islandTheme),
                            hapticsEnabled = savedSettings.hapticsEnabled,
                            title = "Morphix",
                            subtitle = "Preview · Tap or long-press",
                            showActions = previewShowActions,
                            onTap = {
                                previewExpanded = !previewExpanded
                                if (!previewExpanded) previewShowActions = false
                            },
                            onLongPress = {
                                previewExpanded = true
                                previewShowActions = true
                            },
                            onSwipe = { dx, dy, threshold ->
                                val outcome = IslandGestureRules.evaluateSwipe(
                                    totalDragXPx = dx,
                                    totalDragYPx = dy,
                                    thresholdPx = threshold,
                                    isExpanded = previewExpanded,
                                    activityCount = 1
                                )
                                when (outcome) {
                                    IslandSwipeOutcome.Expand -> previewExpanded = true
                                    IslandSwipeOutcome.Collapse,
                                    IslandSwipeOutcome.Dismiss -> {
                                        previewExpanded = false
                                        previewShowActions = false
                                    }
                                    else -> Unit
                                }
                            },
                            onCollapse = {
                                previewExpanded = false
                                previewShowActions = false
                            }
                        )
                    }
                }
                Text(
                    text = "Tap the preview above to test ${savedSettings.animationPreset.label.lowercase()} spring motion.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // 3. Master Enable Switch
            DashboardSectionCard(title = "Island Service") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "Enable Morphix Island",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (isServiceRunning) {
                                if (savedSettings.showIdlePill) {
                                    "On"
                                } else {
                                    "On — hidden until something is happening"
                                }
                            } else {
                                "Off — toggle on to display the overlay"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = isServiceRunning,
                        onCheckedChange = { toggleIslandService(it) }
                    )
                }
            }

            // Island behaviour
            DashboardSectionCard(title = "Behaviour") {
                SettingSwitch(
                    title = "Show pill when idle",
                    description = "Keep a black pill on screen when nothing is active",
                    checked = savedSettings.showIdlePill,
                    onCheckedChange = { updateSettings(savedSettings.copy(showIdlePill = it)) }
                )
                SettingSwitch(
                    title = "System alerts",
                    description = "Charging, low battery, silent mode and headphones",
                    checked = savedSettings.systemAlertsEnabled,
                    onCheckedChange = { updateSettings(savedSettings.copy(systemAlertsEnabled = it)) }
                )
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Alert duration",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = String.format(
                                java.util.Locale.US,
                                "%.1f s",
                                savedSettings.alertDurationMs / 1000f
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Slider(
                        value = savedSettings.alertDurationMs.toFloat(),
                        onValueChange = {
                            val rounded = (it / 500f).roundToInt() * 500
                            updateSettings(savedSettings.copy(alertDurationMs = rounded))
                        },
                        valueRange = IslandSettings.MIN_ALERT_DURATION_MS.toFloat()..
                            IslandSettings.MAX_ALERT_DURATION_MS.toFloat()
                    )
                }
                Text(
                    text = "Tap opens the app · Long-press expands · Tap outside collapses · Swipe switches or dismisses",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // 4. Permission Status
            DashboardSectionCard(title = "Permissions") {
                PermissionRow(
                    title = "Display over other apps",
                    status = if (hasOverlayPermission) "Granted" else "Required",
                    isPositive = hasOverlayPermission
                )
                PermissionRow(
                    title = "Service notification",
                    status = if (hasNotificationPermission) "Granted" else "Optional",
                    isPositive = hasNotificationPermission
                )
                PermissionRow(
                    title = "Notification access",
                    status = if (hasNotificationAccess) "Granted" else "Optional",
                    isPositive = hasNotificationAccess
                )
                Spacer(modifier = Modifier.height(spacing.xxs))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                ) {
                    if (!hasOverlayPermission) {
                        Button(
                            onClick = { OverlayPermissionHelper.openSettings(context) },
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Grant Overlay")
                        }
                    }
                    OutlinedButton(
                        onClick = onOpenPermissionScreen,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Permission Details")
                    }
                }
            }

            // 5. Customization & Camera Alignment
            DashboardSectionCard(
                title = "Customization & Camera Alignment",
                trailingAction = {
                    TextButton(onClick = {
                        updateSettings(
                            IslandSettings.DEFAULT.copy(
                                hasCompletedOnboarding = savedSettings.hasCompletedOnboarding,
                                isIslandEnabled = savedSettings.isIslandEnabled
                            )
                        )
                    }) {
                        Text("Reset")
                    }
                }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Detected cutout",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = cutoutInfo?.type?.name ?: "Start island to detect",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                Text(
                    text = "Island theme",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing.sm)
                ) {
                    IslandThemeStyle.entries.forEach { theme ->
                        val selected = savedSettings.islandTheme == theme
                        val onSelect = {
                            updateAppearance(
                                savedSettings.copy(
                                    islandTheme = theme,
                                    isWhitePill = theme == IslandThemeStyle.FROST
                                )
                            )
                        }
                        if (selected) {
                            Button(
                                onClick = onSelect,
                                shape = MaterialTheme.shapes.small,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(theme.label, maxLines = 1)
                            }
                        } else {
                            OutlinedButton(
                                onClick = onSelect,
                                shape = MaterialTheme.shapes.small,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(theme.label, maxLines = 1)
                            }
                        }
                    }
                }

                Text(
                    text = "Accent colour · ${savedSettings.accentColor.label}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IslandAccent.entries.forEach { accent ->
                        val selected = savedSettings.accentColor == accent
                        val swatchColor = accent.darkSurfaceColor
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .semantics {
                                    contentDescription = "Accent colour ${accent.label}"
                                    role = Role.RadioButton
                                    this.selected = selected
                                }
                                .clickable {
                                    updateAppearance(savedSettings.copy(accentColor = accent))
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(swatchColor)
                                    .then(
                                        if (selected) {
                                            Modifier.border(2.5.dp, Color.White, CircleShape)
                                        } else {
                                            Modifier.border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                                        }
                                    )
                            )
                        }
                    }
                }

                SettingSlider(
                    label = "X Offset",
                    value = savedSettings.offsetXdp,
                    valueRange = IslandSettings.MIN_OFFSET_X_DP..IslandSettings.MAX_OFFSET_X_DP,
                    unit = "dp",
                    onValueChange = { updateAppearance(savedSettings.copy(offsetXdp = it)) }
                )
                SettingSlider(
                    label = "Y Offset",
                    value = savedSettings.offsetYdp,
                    valueRange = IslandSettings.MIN_OFFSET_Y_DP..IslandSettings.MAX_OFFSET_Y_DP,
                    unit = "dp",
                    onValueChange = { updateAppearance(savedSettings.copy(offsetYdp = it)) }
                )
                SettingSlider(
                    label = "Width",
                    value = savedSettings.widthDp,
                    valueRange = IslandSettings.MIN_WIDTH_DP..IslandSettings.MAX_WIDTH_DP,
                    unit = "dp",
                    onValueChange = { updateAppearance(savedSettings.copy(widthDp = it)) }
                )
                SettingSlider(
                    label = "Height",
                    value = savedSettings.heightDp,
                    valueRange = IslandSettings.MIN_HEIGHT_DP..IslandSettings.MAX_HEIGHT_DP,
                    unit = "dp",
                    onValueChange = { updateAppearance(savedSettings.copy(heightDp = it)) }
                )
                SettingSlider(
                    label = "Corner Radius",
                    value = savedSettings.cornerRadiusDp,
                    valueRange = IslandSettings.MIN_CORNER_RADIUS_DP..IslandSettings.MAX_CORNER_RADIUS_DP,
                    unit = "dp",
                    onValueChange = { updateAppearance(savedSettings.copy(cornerRadiusDp = it)) }
                )
            }

            // 6. Animation Settings
            DashboardSectionCard(title = "Animation Settings") {
                Text(
                    text = "Spring preset",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                ) {
                    AnimationPreset.entries.forEach { preset ->
                        val selected = savedSettings.animationPreset == preset
                        val applyPreset = {
                            val presetMotion = IslandMotionConfig.fromPreset(preset)
                            updateSettings(
                                savedSettings.copy(
                                    animationPreset = preset,
                                    motionStiffness = presetMotion.stiffness,
                                    motionDamping = presetMotion.dampingRatio
                                )
                            )
                        }
                        if (selected) {
                            Button(
                                onClick = applyPreset,
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(preset.label)
                            }
                        } else {
                            OutlinedButton(
                                onClick = applyPreset,
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(preset.label)
                            }
                        }
                    }
                }
                Text(
                    text = "Animation speed",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                ) {
                    AnimationSpeed.entries.forEach { speed ->
                        val selected = savedSettings.animationSpeed == speed
                        val applySpeed = {
                            updateSettings(savedSettings.copy(animationSpeed = speed))
                        }
                        if (selected) {
                            Button(
                                onClick = applySpeed,
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(speed.label)
                            }
                        } else {
                            OutlinedButton(
                                onClick = applySpeed,
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(speed.label)
                            }
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "System \"Remove animations\"",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = if (systemReducedMotion) "Active (reduced motion)" else "Off",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (systemReducedMotion) MorphixColors.Warning else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                SettingSlider(
                    label = "Stiffness",
                    value = savedSettings.motionStiffness,
                    valueRange = IslandMotionConfig.MIN_STIFFNESS..IslandMotionConfig.MAX_STIFFNESS,
                    unit = "",
                    onValueChange = { updateSettings(savedSettings.copy(motionStiffness = it)) }
                )
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Damping",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = String.format(java.util.Locale.US, "%.2f", savedSettings.motionDamping),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Slider(
                        value = savedSettings.motionDamping,
                        onValueChange = {
                            val rounded = (it * 20f).roundToInt() / 20f
                            updateSettings(savedSettings.copy(motionDamping = rounded))
                        },
                        valueRange = IslandMotionConfig.MIN_DAMPING_RATIO..IslandMotionConfig.MAX_DAMPING_RATIO
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Haptic feedback",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Subtle vibration on tap, long press, and swipe",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = savedSettings.hapticsEnabled,
                        onCheckedChange = {
                            updateSettings(savedSettings.copy(hapticsEnabled = it))
                        }
                    )
                }
            }

            // 7. Timer & Stopwatch
            DashboardSectionCard(title = "Timer & Stopwatch") {
                if (timerSnapshot.isActive) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = timerSnapshot.label,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = timerSnapshot.formattedTime,
                                style = MaterialTheme.typography.headlineMedium,
                                color = if (timerSnapshot.isFinished) {
                                    MorphixColors.Negative
                                } else {
                                    MorphixColors.Warning
                                }
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(spacing.xs)) {
                            if (!timerSnapshot.isFinished) {
                                Button(
                                    onClick = {
                                        if (timerSnapshot.isPaused) {
                                            TimerActivityProvider.resume()
                                        } else {
                                            TimerActivityProvider.pause()
                                        }
                                    },
                                    shape = MaterialTheme.shapes.small
                                ) {
                                    Text(if (timerSnapshot.isPaused) "Resume" else "Pause")
                                }
                            }
                            OutlinedButton(
                                onClick = { TimerActivityProvider.cancel() },
                                shape = MaterialTheme.shapes.small
                            ) {
                                Text(if (timerSnapshot.isFinished) "Dismiss" else "Cancel")
                            }
                        }
                    }
                } else {
                    Text(
                        text = "Start a countdown timer or stopwatch on the island (stays accurate with screen off).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(spacing.xs)
                ) {
                    val compactButtonPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp)
                    OutlinedButton(
                        onClick = { TimerActivityProvider.startTimer(60_000L, "1m Timer") },
                        shape = MaterialTheme.shapes.small,
                        contentPadding = compactButtonPadding,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("1m", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { TimerActivityProvider.startTimer(5 * 60_000L, "5m Timer") },
                        shape = MaterialTheme.shapes.small,
                        contentPadding = compactButtonPadding,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("5m", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { TimerActivityProvider.startTimer(10 * 60_000L, "10m Timer") },
                        shape = MaterialTheme.shapes.small,
                        contentPadding = compactButtonPadding,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("10m", maxLines = 1)
                    }
                    Button(
                        onClick = { TimerActivityProvider.startStopwatch("Stopwatch") },
                        shape = MaterialTheme.shapes.small,
                        contentPadding = compactButtonPadding,
                        modifier = Modifier.weight(1.4f)
                    ) {
                        Text("Stopwatch", maxLines = 1)
                    }
                }
            }

            // 8. Music Controls
            DashboardSectionCard(title = "Music Controls") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "Show active media in island",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = when {
                                !savedSettings.musicEnabled -> "Off — enable to link Spotify, YouTube Music, VLC, etc."
                                !hasNotificationAccess -> "Notification access needed"
                                musicState != null -> "${musicState?.title} · ${musicState?.artist}"
                                else -> "Listening for active media sessions"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = savedSettings.musicEnabled,
                        onCheckedChange = { enable ->
                            if (enable && !hasNotificationAccess) {
                                updateSettings(savedSettings.copy(musicEnabled = true))
                                showNotificationAccessDialog = true
                            } else {
                                updateSettings(savedSettings.copy(musicEnabled = enable))
                            }
                        }
                    )
                }
                if (savedSettings.musicEnabled && !hasNotificationAccess) {
                    OutlinedButton(
                        onClick = { showNotificationAccessDialog = true },
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Grant Notification Access")
                    }
                }
            }

            // Live activities
            DashboardSectionCard(title = "Live Activities") {
                SettingSwitch(
                    title = "Show ongoing activities",
                    description = when {
                        !savedSettings.liveActivitiesEnabled ->
                            "Off — enable for calls, navigation, downloads, rides and workouts"
                        !hasNotificationAccess -> "Notification access needed"
                        else -> "Shown for as long as the app keeps its ongoing notification"
                    },
                    checked = savedSettings.liveActivitiesEnabled,
                    onCheckedChange = { enable ->
                        updateSettings(savedSettings.copy(liveActivitiesEnabled = enable))
                        if (enable && !hasNotificationAccess) showNotificationAccessDialog = true
                    }
                )
            }

            // 9. Notifications
            DashboardSectionCard(title = "Notifications") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "Show notifications in island",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = when {
                                !savedSettings.notificationsEnabled -> "Off — enable to display incoming alerts"
                                !hasNotificationAccess -> "Notification access needed"
                                else -> "New notifications appear briefly; tap to open"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = savedSettings.notificationsEnabled,
                        onCheckedChange = { enable ->
                            if (enable && !hasNotificationAccess) {
                                updateSettings(savedSettings.copy(notificationsEnabled = true))
                                showNotificationAccessDialog = true
                            } else {
                                updateSettings(savedSettings.copy(notificationsEnabled = enable))
                            }
                        }
                    )
                }
                if (savedSettings.notificationsEnabled && !hasNotificationAccess) {
                    OutlinedButton(
                        onClick = { showNotificationAccessDialog = true },
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Grant Notification Access")
                    }
                }
                SettingSwitch(
                    title = "Privacy mode",
                    description = "Hide notification sender and message text in the island",
                    checked = savedSettings.privacyModeEnabled,
                    onCheckedChange = { enabled ->
                        updateSettings(savedSettings.copy(privacyModeEnabled = enabled))
                    }
                )
                if (seenNotificationApps.isNotEmpty() || savedSettings.blockedNotificationPackages.isNotEmpty()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    Text(
                        text = "Per-app filter",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    val combinedApps = remember(seenNotificationApps, savedSettings.blockedNotificationPackages) {
                        val map = linkedMapOf<String, String>()
                        seenNotificationApps.forEach { map[it.packageName] = it.appLabel }
                        savedSettings.blockedNotificationPackages.forEach { pkg ->
                            if (!map.containsKey(pkg)) map[pkg] = pkg.substringAfterLast('.')
                        }
                        map.entries.toList()
                    }
                    combinedApps.take(8).forEach { (pkg, label) ->
                        val allowed = pkg !in savedSettings.blockedNotificationPackages
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            Switch(
                                checked = allowed,
                                onCheckedChange = { allow ->
                                    val nextBlocked = if (allow) {
                                        savedSettings.blockedNotificationPackages - pkg
                                    } else {
                                        savedSettings.blockedNotificationPackages + pkg
                                    }
                                    updateSettings(savedSettings.copy(blockedNotificationPackages = nextBlocked))
                                }
                            )
                        }
                    }
                }
            }

            // SPIDEY Assistant
            val spideyInstalled = remember(context) { SpideyActivityProvider.isSpideyInstalled(context) }
            DashboardSectionCard(title = "SPIDEY Assistant") {
                SettingSwitch(
                    title = "Show SPIDEY in island",
                    description = when {
                        !savedSettings.spideyEnabled ->
                            "Off — enable to show listening, speaking and confirmation states"
                        !spideyInstalled ->
                            "Enabled — waiting for SPIDEY (com.spidey.assistant) to be installed"
                        else ->
                            "Listening for local SPIDEY state broadcasts (no polling)"
                    },
                    checked = savedSettings.spideyEnabled,
                    onCheckedChange = { enable ->
                        updateSettings(savedSettings.copy(spideyEnabled = enable))
                    }
                )
            }

            // 10. Feature Status
            DashboardSectionCard(title = "Feature Status") {
                FeatureStatusRow("Overlay & Cutout Engine", "Ready", ready = true)
                FeatureStatusRow("Battery & Charging", "Ready", ready = true)
                FeatureStatusRow("Timer & Stopwatch", "Ready", ready = true)
                FeatureStatusRow(
                    "Music Controls",
                    if (hasNotificationAccess) "Ready" else "Needs access",
                    ready = hasNotificationAccess
                )
                FeatureStatusRow(
                    "Notifications",
                    if (hasNotificationAccess) "Ready" else "Needs access",
                    ready = hasNotificationAccess
                )
                FeatureStatusRow(
                    "Calls, Navigation & Progress",
                    if (hasNotificationAccess) "Ready" else "Needs access",
                    ready = hasNotificationAccess
                )
                FeatureStatusRow("Silent Mode & Headphones", "Ready", ready = true)
                FeatureStatusRow("Privacy & Priority Engine", "Ready", ready = true)
                FeatureStatusRow(
                    "SPIDEY Integration",
                    if (spideyInstalled) "Ready" else "SPIDEY not installed",
                    ready = spideyInstalled
                )
            }

            // 8. Settings & Diagnostics
            DashboardSectionCard(title = "Settings & Diagnostics") {
                Text(
                    text = "Overlay taps logged: $tapCount",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Overlay long-presses: $longPressCount",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Last tap: ${lastTapTime ?: "None yet"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Last swipe: ${lastSwipeAction ?: "None yet"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(spacing.xxs))
                OutlinedButton(
                    onClick = {
                        updateSettings(
                            IslandSettings.DEFAULT.copy(
                                hasCompletedOnboarding = savedSettings.hasCompletedOnboarding,
                                isIslandEnabled = savedSettings.isIslandEnabled
                            )
                        )
                    },
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Reset All Preferences")
                }
                TextButton(
                    onClick = onReplayOnboarding,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Replay Onboarding")
                }
            }

            // 9. About
            DashboardSectionCard(title = "About") {
                Text(
                    text = "Morphix v0.1.0",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Open-source (MIT) · No internet permission, no tracking, no ads, and no Accessibility Service.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun DashboardSectionCard(
    title: String,
    trailingAction: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit
) {
    val spacing = MorphixThemeTokens.spacing
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier.padding(spacing.md),
            verticalArrangement = Arrangement.spacedBy(spacing.xs)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.semantics { heading() }
                )
                trailingAction?.invoke()
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            content()
        }
    }
}

@Composable
private fun StatusBadge(
    label: String,
    isPositive: Boolean
) {
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            if (isPositive) MorphixColors.Positive else MaterialTheme.colorScheme.outline
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(if (isPositive) MorphixColors.Positive else MorphixColors.TextMuted)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun PermissionRow(
    title: String,
    status: String,
    isPositive: Boolean
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = status,
            style = MaterialTheme.typography.labelLarge,
            color = if (isPositive) MorphixColors.Positive else MorphixColors.Warning
        )
    }
}

@Composable
private fun FeatureStatusRow(
    name: String,
    status: String,
    ready: Boolean
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = name,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = status,
            style = MaterialTheme.typography.bodySmall,
            color = if (ready) MorphixColors.Positive else MorphixColors.TextMuted
        )
    }
}

@Composable
private fun SettingSwitch(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun SettingSlider(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    unit: String,
    onValueChange: (Float) -> Unit
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "${value.roundToInt()} $unit",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        Slider(
            value = value,
            onValueChange = { onValueChange(it.roundToInt().toFloat()) },
            valueRange = valueRange
        )
    }
}

private fun isNotificationPermissionGranted(context: android.content.Context): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    } else {
        true
    }
}
