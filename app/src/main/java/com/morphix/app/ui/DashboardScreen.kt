package com.morphix.app.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.morphix.app.R
import com.morphix.app.overlay.IslandOverlayController
import com.morphix.app.overlay.MorphixOverlayService
import com.morphix.app.permissions.NotificationAccessHelper
import com.morphix.app.permissions.OverlayPermissionHelper
import com.morphix.app.permissions.rememberNotificationAccessState
import com.morphix.app.permissions.rememberOverlayPermissionState
import com.morphix.app.providers.LiveNotificationProvider
import com.morphix.app.providers.MusicActivityProvider
import com.morphix.app.providers.NotificationActivityProvider
import com.morphix.app.providers.SpideyActivityProvider
import com.morphix.app.settings.IslandSettings
import com.morphix.app.settings.IslandSettingsRepository
import com.morphix.app.ui.theme.AppPalette
import com.morphix.app.ui.theme.AppText
import kotlinx.coroutines.launch

internal enum class DashboardTab(val label: String, @DrawableRes val icon: Int) {
    HOME("Home", R.drawable.ic_home),
    STUDIO("Studio", R.drawable.ic_studio),
    ACTIVITIES("Activities", R.drawable.ic_activities),
    ALERTS("Alerts", R.drawable.ic_alerts),
    SETTINGS("Settings", R.drawable.ic_settings)
}

/** Screens one level below a tab. */
internal enum class DetailPage { SERVICE, ANIMATION, TIMER, APP_PICKER, PERMISSIONS, DIAGNOSTICS, ABOUT }

/** What every dashboard screen needs to read and change. */
internal class DashboardModel(
    val settings: IslandSettings,
    val isRunning: Boolean,
    val hasOverlayPermission: Boolean,
    val hasNotificationAccess: Boolean,
    val hasNotificationPermission: Boolean,
    val update: (IslandSettings) -> Unit,
    /** For size, position and colour: also shows the island briefly, since it may be hidden. */
    val updateAppearance: (IslandSettings) -> Unit,
    val setServiceEnabled: (Boolean) -> Unit,
    val requestNotificationAccess: () -> Unit,
    val requestReset: () -> Unit,
    val openTab: (DashboardTab) -> Unit,
    val openPage: (DetailPage) -> Unit,
    val openPermissionScreen: () -> Unit,
    val replayOnboarding: () -> Unit
)

@Composable
fun DashboardScreen(
    savedSettings: IslandSettings,
    repository: IslandSettingsRepository,
    onOpenPermissionScreen: () -> Unit = {},
    onReplayOnboarding: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val hasOverlayPermission by rememberOverlayPermissionState()
    val hasNotificationAccess by rememberNotificationAccessState()
    val isServiceRunning by MorphixOverlayService.isRunning.collectAsState()

    // Edits apply at once. Disk writes lag behind a moving slider, so what they report back is
    // ignored until the last one has finished.
    var settings by remember { mutableStateOf(savedSettings) }
    var pendingSaves by remember { mutableIntStateOf(0) }
    LaunchedEffect(savedSettings) {
        if (pendingSaves == 0) settings = savedSettings
    }

    var tab by rememberSaveable { mutableStateOf(DashboardTab.HOME) }
    var page by rememberSaveable { mutableStateOf<DetailPage?>(null) }
    var showNotificationAccessDialog by remember { mutableStateOf(false) }
    var showNotificationRationale by remember { mutableStateOf(false) }
    var showResetDialog by remember { mutableStateOf(false) }
    var askedNotificationThisSession by remember { mutableStateOf(false) }
    var hasNotificationPermission by remember {
        mutableStateOf(isNotificationPermissionGranted(context))
    }

    LaunchedEffect(settings, hasNotificationAccess) {
        IslandOverlayController.applySettings(context, settings)
        if (settings.musicEnabled && hasNotificationAccess) {
            MusicActivityProvider.attachContext(context)
            MusicActivityProvider.setEnabled(true)
        } else if (!hasNotificationAccess) {
            MusicActivityProvider.stop()
        }
        NotificationActivityProvider.attachContext(context)
        NotificationActivityProvider.updateConfig(
            enabled = settings.notificationsEnabled,
            blocked = settings.blockedNotificationPackages,
            privacyMode = settings.privacyModeEnabled
        )
        LiveNotificationProvider.attachContext(context)
        LiveNotificationProvider.updateConfig(
            enabled = settings.liveActivitiesEnabled,
            blocked = settings.blockedNotificationPackages
        )
    }
    LaunchedEffect(hasNotificationAccess) {
        if (hasNotificationAccess) {
            NotificationActivityProvider.onAccessConnected()
            NotificationActivityProvider.start()
        } else {
            NotificationActivityProvider.onAccessRevoked()
            LiveNotificationProvider.onAccessRevoked()
        }
    }

    fun update(newSettings: IslandSettings) {
        val safe = newSettings.clamped()
        settings = safe
        IslandOverlayController.applySettings(context, safe)
        pendingSaves++
        scope.launch {
            try {
                repository.save(safe)
            } finally {
                pendingSaves--
            }
        }
    }

    fun setIslandEnabled(enabled: Boolean) {
        settings = settings.copy(isIslandEnabled = enabled)
        scope.launch { repository.setIslandEnabled(enabled) }
    }

    fun startService() {
        setIslandEnabled(true)
        MorphixOverlayService.start(context)
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasNotificationPermission = isNotificationPermissionGranted(context)
                if (!OverlayPermissionHelper.isGranted(context) && MorphixOverlayService.isRunning.value) {
                    MorphixOverlayService.stop(context)
                    setIslandEnabled(false)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotificationPermission = granted || isNotificationPermissionGranted(context)
        askedNotificationThisSession = true
        startService()
    }

    fun setServiceEnabled(enable: Boolean) {
        when {
            !enable -> {
                setIslandEnabled(false)
                MorphixOverlayService.stop(context)
            }
            !hasOverlayPermission -> onOpenPermissionScreen()
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                !hasNotificationPermission &&
                !askedNotificationThisSession -> showNotificationRationale = true
            else -> startService()
        }
    }

    val model = DashboardModel(
        settings = settings,
        isRunning = isServiceRunning,
        hasOverlayPermission = hasOverlayPermission,
        hasNotificationAccess = hasNotificationAccess,
        hasNotificationPermission = hasNotificationPermission,
        update = ::update,
        updateAppearance = {
            update(it)
            IslandOverlayController.previewPlacement()
        },
        setServiceEnabled = ::setServiceEnabled,
        requestNotificationAccess = { showNotificationAccessDialog = true },
        requestReset = { showResetDialog = true },
        openTab = {
            tab = it
            page = null
        },
        openPage = { page = it },
        openPermissionScreen = onOpenPermissionScreen,
        replayOnboarding = onReplayOnboarding
    )

    BackHandler(enabled = page != null || tab != DashboardTab.HOME) {
        if (page != null) page = null else tab = DashboardTab.HOME
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AppPalette.Background)
    ) {
        Box(modifier = Modifier.weight(1f)) {
            val openPage = page
            if (openPage != null) {
                DetailScreen(page = openPage, model = model, onBack = { page = null })
            } else {
                when (tab) {
                    DashboardTab.HOME -> HomeTab(model)
                    DashboardTab.STUDIO -> StudioTab(model)
                    DashboardTab.ACTIVITIES -> ActivitiesTab(model)
                    DashboardTab.ALERTS -> AlertsTab(model)
                    DashboardTab.SETTINGS -> SettingsTab(model)
                }
            }
        }
        BottomNav(selected = tab, onSelect = model.openTab)
    }

    if (showNotificationAccessDialog) {
        AppDialog(
            title = "Notification access",
            text = "Android requires this so Morphix can see media sessions, notifications, calls and " +
                "other ongoing activities. Morphix never logs or uploads any of it.\n\nIf Morphix is " +
                "greyed out in the list, open App info, tap ⋮ at the top right and choose Allow " +
                "restricted settings first.",
            confirm = "Open settings",
            onConfirm = { NotificationAccessHelper.openNotificationListenerSettings(context) },
            dismiss = "App info",
            onDismissButton = { NotificationAccessHelper.openAppInfoSettings(context) },
            onClose = { showNotificationAccessDialog = false }
        )
    }
    if (showNotificationRationale) {
        AppDialog(
            title = "Status notification",
            text = "Morphix runs a small foreground service to keep the island available. Allowing " +
                "notifications lets Android show its status with a quick Stop button. The island " +
                "works either way.",
            confirm = "Continue",
            onConfirm = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            },
            dismiss = "Skip",
            onDismissButton = {
                askedNotificationThisSession = true
                startService()
            },
            onClose = { showNotificationRationale = false }
        )
    }
    if (showResetDialog) {
        AppDialog(
            title = "Reset preferences?",
            text = "This restores the default look, size and animation, and turns off music, live " +
                "activities, notifications and app filters.",
            confirm = "Reset",
            onConfirm = {
                update(
                    IslandSettings.DEFAULT.copy(
                        hasCompletedOnboarding = settings.hasCompletedOnboarding,
                        isIslandEnabled = settings.isIslandEnabled
                    )
                )
            },
            dismiss = "Cancel",
            onDismissButton = {},
            onClose = { showResetDialog = false }
        )
    }
}

@Composable
private fun BottomNav(selected: DashboardTab, onSelect: (DashboardTab) -> Unit) {
    val accent = MaterialTheme.colorScheme.primary
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(AppPalette.NavBar)
            .navigationBarsPadding()
            .padding(horizontal = 8.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        DashboardTab.entries.forEach { tab ->
            val isSelected = tab == selected
            Column(
                modifier = Modifier
                    .weight(1f)
                    .selectable(
                        selected = isSelected,
                        role = Role.Tab,
                        interactionSource = null,
                        indication = null,
                        onClick = { onSelect(tab) }
                    ),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 60.dp, height = 36.dp)
                        .clip(CircleShape)
                        .background(if (isSelected) lerp(accent, Color.White, 0.2f) else Color.Transparent),
                    contentAlignment = Alignment.Center
                ) {
                    AppIcon(
                        tab.icon,
                        tint = if (isSelected) MaterialTheme.colorScheme.onPrimary else AppPalette.CreamMuted,
                        size = 22.dp
                    )
                }
                Text(
                    text = tab.label,
                    style = AppText.Nav,
                    color = if (isSelected) lerp(accent, Color.White, 0.35f) else AppPalette.CreamMuted,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun AppDialog(
    title: String,
    text: String,
    confirm: String,
    onConfirm: () -> Unit,
    dismiss: String,
    onDismissButton: () -> Unit,
    onClose: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onClose,
        containerColor = AppPalette.Card,
        title = { Text(text = title, style = AppText.Section, color = AppPalette.Cream) },
        text = { Text(text = text, style = AppText.ScreenSubtitle, color = AppPalette.CreamMuted) },
        confirmButton = {
            Button(onClick = {
                onClose()
                onConfirm()
            }) { Text(confirm) }
        },
        dismissButton = {
            TextButton(onClick = {
                onClose()
                onDismissButton()
            }) { Text(dismiss) }
        }
    )
}

internal fun openWebPage(context: Context, url: String) {
    runCatching {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }.onFailure {
        Toast.makeText(context, "No browser found. Visit $url", Toast.LENGTH_LONG).show()
    }
}

/** SPIDEY is upcoming, so every entry point leads to the project page. */
internal fun openSpideyProject(context: Context) = openWebPage(context, SpideyActivityProvider.PROJECT_URL)

@Composable
internal fun rememberVersionName(): String {
    val context = LocalContext.current
    return remember(context) {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull().orEmpty()
    }
}

private fun isNotificationPermissionGranted(context: Context): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
