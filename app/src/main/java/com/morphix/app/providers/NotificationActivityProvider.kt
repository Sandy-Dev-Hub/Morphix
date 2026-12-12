package com.morphix.app.providers

import android.Manifest
import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.graphics.Bitmap
import android.service.notification.StatusBarNotification
import com.morphix.app.island.ActivityCategory
import com.morphix.app.island.ActivityProvider
import com.morphix.app.island.IslandActivity
import com.morphix.app.island.IslandPriority
import com.morphix.app.island.ProviderEvent
import com.morphix.app.permissions.NotificationAccessHelper
import com.morphix.app.permissions.SourceAppLauncher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

data class SeenNotificationApp(
    val packageName: String,
    val appLabel: String
)

data class IslandNotificationData(
    val key: String,
    val packageName: String,
    val appLabel: String,
    val title: String,
    val text: String,
    val appIcon: Bitmap?,
    val contentIntent: PendingIntent?
)

/**
 * Pure-Kotlin notification filtering rules.
 */
object NotificationFilter {
    fun shouldProcess(
        packageName: String,
        ownPackageName: String,
        isOngoing: Boolean,
        isGroupSummary: Boolean,
        hasMediaSession: Boolean,
        blockedPackages: Set<String>,
        isSilent: Boolean = false,
        isProgress: Boolean = false,
        isQuietUpdate: Boolean = false
    ): Boolean {
        if (packageName.isBlank() || packageName == ownPackageName) return false
        if (isGroupSummary) return false
        if (hasMediaSession) return false
        if (isOngoing) return false
        // Alerts mark new events; silent posts, progress ticks and quiet updates are not events.
        if (isSilent || isProgress || isQuietUpdate) return false
        if (packageName in blockedPackages) return false
        return true
    }
}

/**
 * Formats notification content for the island, redacting sender and message text
 * when Privacy Mode is enabled.
 */
object NotificationActivityFormatter {
    const val HIDDEN_CONTENT_SUBTITLE = "Notification content hidden"

    fun format(
        appLabel: String,
        title: String,
        text: String,
        privacyModeEnabled: Boolean,
        icon: Bitmap? = null
    ): IslandActivity {
        val safeAppLabel = appLabel.ifBlank { "Notification" }
        return if (privacyModeEnabled) {
            IslandActivity(
                id = NotificationActivityProvider.ACTIVITY_ID,
                category = ActivityCategory.NOTIFICATION,
                title = safeAppLabel,
                subtitle = HIDDEN_CONTENT_SUBTITLE,
                compactBadge = "New",
                priority = IslandPriority.NOTIFICATION,
                isTransient = true,
                icon = icon
            )
        } else {
            IslandActivity(
                id = NotificationActivityProvider.ACTIVITY_ID,
                category = ActivityCategory.NOTIFICATION,
                title = title,
                subtitle = "$safeAppLabel · $text",
                compactBadge = "New",
                priority = IslandPriority.NOTIFICATION,
                isTransient = true,
                icon = icon
            )
        }
    }
}

/**
 * Notification provider driven by [MorphixNotificationListenerService].
 * Never logs or uploads notification content.
 */
object NotificationActivityProvider : ActivityProvider {

    const val ACTIVITY_ID = "morphix-notification"

    override val id: String = "notifications"
    override val category: ActivityCategory = ActivityCategory.NOTIFICATION
    override val requiredPermission: String = Manifest.permission.BIND_NOTIFICATION_LISTENER_SERVICE

    private val _isAvailable = MutableStateFlow(false)
    override val isAvailable: StateFlow<Boolean> = _isAvailable.asStateFlow()

    private val _events = MutableSharedFlow<ProviderEvent>(
        replay = 1,
        extraBufferCapacity = 16
    )
    override val events: Flow<ProviderEvent> = _events.asSharedFlow()

    private val _currentNotification = MutableStateFlow<IslandNotificationData?>(null)
    val currentNotification: StateFlow<IslandNotificationData?> = _currentNotification.asStateFlow()

    private val _seenApps = MutableStateFlow<List<SeenNotificationApp>>(emptyList())
    val seenApps: StateFlow<List<SeenNotificationApp>> = _seenApps.asStateFlow()

    private var appContext: Context? = null
    private var enabledByUser: Boolean = false
    private var blockedPackages: Set<String> = emptySet()
    private var privacyModeEnabled: Boolean = false

    fun attachContext(context: Context) {
        appContext = context.applicationContext
    }

    fun updateConfig(enabled: Boolean, blocked: Set<String>, privacyMode: Boolean = false) {
        val privacyChanged = privacyModeEnabled != privacyMode
        enabledByUser = enabled
        blockedPackages = blocked
        privacyModeEnabled = privacyMode
        val current = _currentNotification.value
        if (!enabled || (current != null && current.packageName in blocked)) {
            clearNotification()
        } else if (privacyChanged && current != null) {
            _events.tryEmit(
                ProviderEvent.ActivityUpdated(
                    NotificationActivityFormatter.format(
                        appLabel = current.appLabel,
                        title = current.title,
                        text = current.text,
                        privacyModeEnabled = privacyModeEnabled,
                        icon = current.appIcon
                    )
                )
            )
        }
    }

    override fun start() {
        val ctx = appContext ?: return
        val granted = NotificationAccessHelper.isGranted(ctx)
        _isAvailable.value = granted
        _events.tryEmit(ProviderEvent.AvailabilityChanged(granted))
        if (!granted || !enabledByUser) {
            clearNotification()
        }
    }

    override fun stop() {
        clearNotification()
    }

    fun onAccessConnected() {
        _isAvailable.value = true
        _events.tryEmit(ProviderEvent.AvailabilityChanged(true))
    }

    fun onAccessRevoked() {
        _isAvailable.value = false
        clearNotification()
        _events.tryEmit(ProviderEvent.AvailabilityChanged(false, "Notification access revoked"))
    }

    fun onNotificationPosted(sbn: StatusBarNotification?, isSilent: Boolean = false) {
        val ctx = appContext ?: return
        if (sbn == null) return

        val notification = sbn.notification ?: return
        val extras = notification.extras
        val pkg = sbn.packageName.orEmpty()

        val appLabel = AppInfoResolver.label(ctx, pkg)
        recordSeenApp(pkg, appLabel)

        if (!enabledByUser || !NotificationAccessHelper.isGranted(ctx)) return

        val isOngoing = (notification.flags and Notification.FLAG_ONGOING_EVENT) != 0
        val isGroupSummary = (notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0
        val hasMediaSession = extras?.containsKey(Notification.EXTRA_MEDIA_SESSION) == true

        if (!NotificationFilter.shouldProcess(
                packageName = pkg,
                ownPackageName = ctx.packageName,
                isOngoing = isOngoing,
                isGroupSummary = isGroupSummary,
                hasMediaSession = hasMediaSession,
                blockedPackages = blockedPackages,
                isSilent = isSilent,
                isProgress = LiveNotificationClassifier.hasProgress(notification),
                isQuietUpdate = (notification.flags and Notification.FLAG_ONLY_ALERT_ONCE) != 0 &&
                    _currentNotification.value?.key == sbn.key
            )
        ) {
            return
        }

        val title = extras?.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim()
            ?.takeIf { it.isNotEmpty() } ?: appLabel
        val text = extras?.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim()
            ?.takeIf { it.isNotEmpty() } ?: "New notification"

        val appIcon = AppInfoResolver.icon(ctx, pkg)
        val data = IslandNotificationData(
            key = sbn.key,
            packageName = pkg,
            appLabel = appLabel,
            title = title,
            text = text,
            appIcon = appIcon,
            contentIntent = notification.contentIntent
        )
        _currentNotification.value = data
        _events.tryEmit(
            ProviderEvent.ActivityUpdated(
                NotificationActivityFormatter.format(
                    appLabel = appLabel,
                    title = title,
                    text = text,
                    privacyModeEnabled = privacyModeEnabled,
                    icon = appIcon
                )
            )
        )
    }

    fun onNotificationRemoved(sbn: StatusBarNotification?) {
        if (sbn == null) return
        if (_currentNotification.value?.key == sbn.key) {
            clearNotification()
        }
    }

    fun openCurrentNotification() {
        val ctx = appContext
        val current = _currentNotification.value
        if (ctx != null && current != null) {
            SourceAppLauncher.send(ctx, current.contentIntent) ||
                SourceAppLauncher.launchPackage(ctx, current.packageName)
        }
        clearNotification()
    }

    fun dismissCurrentNotification() {
        clearNotification()
    }

    private fun clearNotification() {
        _currentNotification.value = null
        _events.tryEmit(ProviderEvent.ActivityCleared(ACTIVITY_ID))
    }

    private fun recordSeenApp(packageName: String, appLabel: String) {
        if (packageName.isBlank() || packageName == appContext?.packageName) return
        val existing = _seenApps.value
        if (existing.any { it.packageName == packageName }) return
        _seenApps.value = (existing + SeenNotificationApp(packageName, appLabel))
            .sortedBy { it.appLabel.lowercase() }
    }
}
