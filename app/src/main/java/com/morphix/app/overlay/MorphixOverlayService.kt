package com.morphix.app.overlay

import android.app.AppOpsManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.morphix.app.MainActivity
import com.morphix.app.permissions.OverlayPermissionHelper
import com.morphix.app.providers.AudioDeviceProvider
import com.morphix.app.providers.BatteryActivityProvider
import com.morphix.app.providers.LiveNotificationProvider
import com.morphix.app.providers.MusicActivityProvider
import com.morphix.app.providers.NotificationActivityProvider
import com.morphix.app.providers.RingerModeProvider
import com.morphix.app.providers.SpideyActivityProvider
import com.morphix.app.providers.TimerActivityProvider
import com.morphix.app.settings.IslandSettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Foreground service (specialUse) that owns the Morphix overlay window lifecycle.
 *
 * Handles permission revocation via AppOpsManager, sticky restarts after process death,
 * and clean WindowManager / coroutine teardown.
 */
class MorphixOverlayService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mainHandler = Handler(Looper.getMainLooper())
    private var settingsJob: Job? = null
    private var appOpsListener: AppOpsManager.OnOpChangedListener? = null
    private var systemAlertProviderIds: List<String> = emptyList()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                Log.d(TAG, "Received ACTION_STOP")
                serviceScope.launch {
                    runCatching { IslandSettingsRepository(this@MorphixOverlayService).setIslandEnabled(false) }
                    stopOverlayAndSelf()
                }
                return START_NOT_STICKY
            }

            else -> {
                ensureNotificationChannel()
                val notification = buildNotification()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    startForeground(
                        NOTIFICATION_ID,
                        notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                    )
                } else {
                    startForeground(NOTIFICATION_ID, notification)
                }

                if (!OverlayPermissionHelper.isGranted(this)) {
                    Log.w(TAG, "Overlay permission missing; stopping service")
                    stopOverlayAndSelf()
                    return START_NOT_STICKY
                }

                startWatchingOverlayPermission()

                val isStickyRestart = intent == null
                if (settingsJob == null) {
                    val repo = IslandSettingsRepository(this)
                    settingsJob = serviceScope.launch {
                        val initial = repo.settings.first()
                        if (isStickyRestart && !initial.isIslandEnabled) {
                            Log.d(TAG, "Sticky restart skipped: island disabled in settings")
                            stopOverlayAndSelf()
                            return@launch
                        }
                        if (!isStickyRestart && !initial.isIslandEnabled) {
                            repo.setIslandEnabled(true)
                        }
                        IslandOverlayController.applySettings(this@MorphixOverlayService, initial)
                        val shown = IslandOverlayController.show(this@MorphixOverlayService)
                        if (!shown) {
                            stopOverlayAndSelf()
                            return@launch
                        }
                        TimerActivityProvider.attachContext(this@MorphixOverlayService)
                        MusicActivityProvider.attachContext(this@MorphixOverlayService)
                        MusicActivityProvider.setEnabled(initial.musicEnabled)
                        NotificationActivityProvider.attachContext(this@MorphixOverlayService)
                        NotificationActivityProvider.updateConfig(
                            enabled = initial.notificationsEnabled,
                            blocked = initial.blockedNotificationPackages,
                            privacyMode = initial.privacyModeEnabled
                        )
                        LiveNotificationProvider.attachContext(this@MorphixOverlayService)
                        LiveNotificationProvider.updateConfig(
                            enabled = initial.liveActivitiesEnabled,
                            blocked = initial.blockedNotificationPackages
                        )
                        SpideyActivityProvider.attachContext(this@MorphixOverlayService)
                        SpideyActivityProvider.updateConfig(
                            enabled = initial.spideyEnabled,
                            privacyMode = initial.privacyModeEnabled
                        )
                        setSystemAlertsEnabled(initial.systemAlertsEnabled)
                        setTimerEnabled(initial.timerEnabled)
                        IslandOverlayController.providerRegistry.register(
                            MusicActivityProvider
                        )
                        IslandOverlayController.providerRegistry.register(
                            NotificationActivityProvider
                        )
                        IslandOverlayController.providerRegistry.register(
                            LiveNotificationProvider
                        )
                        if (SpideyActivityProvider.IS_RELEASED) {
                            IslandOverlayController.providerRegistry.register(
                                SpideyActivityProvider
                            )
                        }
                        IslandOverlayController.providerRegistry.startAll(serviceScope)
                        if (!isStickyRestart) IslandOverlayController.presentWelcome()
                        _isRunning.value = true
                        repo.settings.collect { updated ->
                            if (!OverlayPermissionHelper.isGranted(this@MorphixOverlayService)) {
                                stopOverlayAndSelf()
                            } else {
                                MusicActivityProvider.setEnabled(updated.musicEnabled)
                                NotificationActivityProvider.updateConfig(
                                    enabled = updated.notificationsEnabled,
                                    blocked = updated.blockedNotificationPackages,
                                    privacyMode = updated.privacyModeEnabled
                                )
                                LiveNotificationProvider.updateConfig(
                                    enabled = updated.liveActivitiesEnabled,
                                    blocked = updated.blockedNotificationPackages
                                )
                                SpideyActivityProvider.updateConfig(
                                    enabled = updated.spideyEnabled,
                                    privacyMode = updated.privacyModeEnabled
                                )
                                setSystemAlertsEnabled(updated.systemAlertsEnabled)
                                setTimerEnabled(updated.timerEnabled)
                                IslandOverlayController.applySettings(
                                    this@MorphixOverlayService,
                                    updated
                                )
                            }
                        }
                    }
                } else {
                    val shown = IslandOverlayController.show(this)
                    _isRunning.value = shown
                }
                Log.d(TAG, "MorphixOverlayService active (sticky=$isStickyRestart)")
                return START_STICKY
            }
        }
    }

    override fun onDestroy() {
        stopWatchingOverlayPermission()
        IslandOverlayController.providerRegistry.stopAll()
        setSystemAlertsEnabled(false)
        settingsJob?.cancel()
        settingsJob = null
        serviceScope.cancel()
        IslandOverlayController.remove(this)
        _isRunning.value = false
        Log.d(TAG, "MorphixOverlayService destroyed")
        super.onDestroy()
    }

    private fun setTimerEnabled(enabled: Boolean) {
        val registry = IslandOverlayController.providerRegistry
        val isRegistered = registry.providers.value.any { it.id == TimerActivityProvider.id }
        if (enabled && !isRegistered) {
            registry.register(TimerActivityProvider)
        } else if (!enabled && isRegistered) {
            registry.unregister(TimerActivityProvider.id)
        }
    }

    /** Adds or removes the charging, ringer and headphone alerts. */
    private fun setSystemAlertsEnabled(enabled: Boolean) {
        val registry = IslandOverlayController.providerRegistry
        if (enabled && systemAlertProviderIds.isEmpty()) {
            val providers = listOf(
                BatteryActivityProvider(this),
                RingerModeProvider(this),
                AudioDeviceProvider(this)
            )
            systemAlertProviderIds = providers.map { it.id }
            providers.forEach(registry::register)
        } else if (!enabled) {
            systemAlertProviderIds.forEach(registry::unregister)
            systemAlertProviderIds = emptyList()
        }
    }

    private fun startWatchingOverlayPermission() {
        if (appOpsListener != null) return
        val appOps = getSystemService(APP_OPS_SERVICE) as? AppOpsManager ?: return
        val listener = AppOpsManager.OnOpChangedListener { op, pkg ->
            if (op == AppOpsManager.OPSTR_SYSTEM_ALERT_WINDOW && pkg == packageName) {
                mainHandler.post {
                    if (!OverlayPermissionHelper.isGranted(this)) {
                        Log.w(TAG, "SYSTEM_ALERT_WINDOW revoked at runtime; stopping service")
                        serviceScope.launch {
                            runCatching {
                                IslandSettingsRepository(this@MorphixOverlayService)
                                    .setIslandEnabled(false)
                            }
                            stopOverlayAndSelf()
                        }
                    }
                }
            }
        }
        runCatching {
            appOps.startWatchingMode(
                AppOpsManager.OPSTR_SYSTEM_ALERT_WINDOW,
                packageName,
                listener
            )
            appOpsListener = listener
        }
    }

    private fun stopWatchingOverlayPermission() {
        val listener = appOpsListener ?: return
        val appOps = getSystemService(APP_OPS_SERVICE) as? AppOpsManager
        runCatching { appOps?.stopWatchingMode(listener) }
        appOpsListener = null
    }

    private fun stopOverlayAndSelf() {
        stopWatchingOverlayPermission()
        IslandOverlayController.providerRegistry.stopAll()
        setSystemAlertsEnabled(false)
        settingsJob?.cancel()
        settingsJob = null
        IslandOverlayController.remove(this)
        _isRunning.value = false
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java) ?: return
            if (manager.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Morphix Island Service",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Keeps the Morphix overlay island active."
                    setShowBadge(false)
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    private fun buildNotification(): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openAppPendingIntent = PendingIntent.getActivity(
            this,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, MorphixOverlayService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPendingIntent = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Morphix is active")
            .setContentText("Tap to open Morphix settings")
            .setOngoing(true)
            .setSilent(true)
            .setContentIntent(openAppPendingIntent)
            .addAction(0, "Stop", stopPendingIntent)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    companion object {
        private const val TAG = "MorphixOverlayService"
        private const val CHANNEL_ID = "morphix_overlay_channel"
        private const val NOTIFICATION_ID = 1001
        private const val ACTION_START = "com.morphix.app.action.START_OVERLAY"
        private const val ACTION_STOP = "com.morphix.app.action.STOP_OVERLAY"

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        fun start(context: Context) {
            val appContext = context.applicationContext
            val intent = Intent(appContext, MorphixOverlayService::class.java).apply {
                action = ACTION_START
            }
            ContextCompat.startForegroundService(appContext, intent)
        }

        fun stop(context: Context) {
            val appContext = context.applicationContext
            appContext.stopService(Intent(appContext, MorphixOverlayService::class.java))
        }
    }
}
