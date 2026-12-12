package com.morphix.app.providers

import android.Manifest
import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.graphics.Bitmap
import android.os.Bundle
import android.service.notification.StatusBarNotification
import com.morphix.app.island.ActivityCategory
import com.morphix.app.island.ActivityProvider
import com.morphix.app.island.IslandAction
import com.morphix.app.island.IslandActivity
import com.morphix.app.island.IslandGlyph
import com.morphix.app.island.IslandPriority
import com.morphix.app.island.IslandTone
import com.morphix.app.island.ProviderEvent
import com.morphix.app.permissions.NotificationAccessHelper
import com.morphix.app.permissions.SourceAppLauncher
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

enum class LiveKind { INCOMING_CALL, ONGOING_CALL, NAVIGATION, PROGRESS }

/** The notification fields that decide whether it is a live activity. */
data class LiveNotificationTraits(
    val category: String?,
    val isOngoing: Boolean,
    val isGroupSummary: Boolean = false,
    val hasMediaSession: Boolean = false,
    val isPromotedOngoing: Boolean = false,
    val hasProgress: Boolean = false,
    val isProgressComplete: Boolean = false,
    val callType: Int = CALL_TYPE_UNKNOWN,
    val hasFullScreenIntent: Boolean = false,
    val hasAnswerIntent: Boolean = false
) {
    companion object {
        const val CALL_TYPE_UNKNOWN = 0
        const val CALL_TYPE_INCOMING = 1
        const val CALL_TYPE_ONGOING = 2
        const val CALL_TYPE_SCREENING = 3
    }
}

/**
 * Android has no equivalent of ActivityKit, so ongoing notifications are the public, user-authorized
 * source for calls, navigation, deliveries, rides, workouts and task progress.
 */
object LiveNotificationClassifier {

    private val ongoingCategories = setOf(
        Notification.CATEGORY_PROGRESS,
        "workout",
        "stopwatch"
    )

    fun classify(traits: LiveNotificationTraits): LiveKind? {
        if (traits.isGroupSummary || traits.hasMediaSession) return null
        if (traits.category == Notification.CATEGORY_CALL) {
            return when (traits.callType) {
                LiveNotificationTraits.CALL_TYPE_INCOMING,
                LiveNotificationTraits.CALL_TYPE_SCREENING -> LiveKind.INCOMING_CALL
                LiveNotificationTraits.CALL_TYPE_ONGOING ->
                    if (traits.hasAnswerIntent) LiveKind.INCOMING_CALL else LiveKind.ONGOING_CALL
                else -> when {
                    traits.hasAnswerIntent || traits.hasFullScreenIntent -> LiveKind.INCOMING_CALL
                    traits.isOngoing -> LiveKind.ONGOING_CALL
                    else -> null
                }
            }
        }
        if (!traits.isOngoing || traits.isProgressComplete) return null
        return when {
            traits.category == Notification.CATEGORY_NAVIGATION -> LiveKind.NAVIGATION
            traits.hasProgress ||
                traits.isPromotedOngoing ||
                traits.category in ongoingCategories -> LiveKind.PROGRESS
            else -> null
        }
    }

    fun hasProgress(notification: Notification): Boolean {
        val extras = notification.extras ?: return false
        return extras.getInt(Notification.EXTRA_PROGRESS_MAX, 0) > 0 ||
            extras.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE, false)
    }
}

private class Control(val label: String, val intent: PendingIntent, val tone: IslandTone)

private class LiveSource(
    val packageName: String,
    val contentIntent: PendingIntent?,
    val controls: List<Control>
)

/**
 * Mirrors ongoing notifications as persistent island activities. Each stays exactly as long as the
 * notification behind it. Never logs or uploads notification content.
 */
object LiveNotificationProvider : ActivityProvider {

    private const val MAX_ACTIONS = 3

    // Literals because these constants are newer than minSdk or compileSdk.
    private const val EXTRA_CALL_TYPE = "android.callType"
    private const val EXTRA_ANSWER_INTENT = "android.answerIntent"
    private const val EXTRA_DECLINE_INTENT = "android.declineIntent"
    private const val EXTRA_HANG_UP_INTENT = "android.hangUpIntent"
    private const val FLAG_PROMOTED_ONGOING = 0x00040000

    override val id: String = "live-notifications"
    override val category: ActivityCategory = ActivityCategory.PROGRESS
    override val requiredPermission: String = Manifest.permission.BIND_NOTIFICATION_LISTENER_SERVICE

    private val _isAvailable = MutableStateFlow(false)
    override val isAvailable: StateFlow<Boolean> = _isAvailable.asStateFlow()

    private val _events = MutableSharedFlow<ProviderEvent>(extraBufferCapacity = 64)
    override val events: Flow<ProviderEvent> = _events.asSharedFlow()

    private val live = ConcurrentHashMap<String, LiveSource>()
    private val iconCache = ConcurrentHashMap<String, Bitmap?>()

    private var appContext: Context? = null
    private var enabledByUser = false
    private var blockedPackages: Set<String> = emptySet()

    /** Set while the listener is connected, so activities already in progress can be picked up. */
    private var activeNotifications: (() -> List<StatusBarNotification>)? = null

    fun attachContext(context: Context) {
        appContext = context.applicationContext
    }

    fun updateConfig(enabled: Boolean, blocked: Set<String>) {
        if (enabled == enabledByUser && blocked == blockedPackages) return
        enabledByUser = enabled
        blockedPackages = blocked
        rescan()
    }

    override fun start() {
        val ctx = appContext ?: return
        _isAvailable.value = NotificationAccessHelper.isGranted(ctx)
        rescan()
    }

    override fun stop() = clearAll()

    fun onListenerConnected(source: () -> List<StatusBarNotification>) {
        activeNotifications = source
        _isAvailable.value = true
        rescan()
    }

    fun onAccessRevoked() {
        activeNotifications = null
        _isAvailable.value = false
        clearAll()
    }

    private fun rescan() {
        clearAll()
        if (!enabledByUser) return
        runCatching { activeNotifications?.invoke() }.getOrNull()?.forEach { onNotificationPosted(it) }
    }

    /** Returns true when the notification is shown as a live activity. */
    fun onNotificationPosted(sbn: StatusBarNotification): Boolean {
        val ctx = appContext ?: return false
        val notification = sbn.notification ?: return false
        val pkg = sbn.packageName.orEmpty()
        val kind = if (enabledByUser && pkg != ctx.packageName && pkg !in blockedPackages) {
            LiveNotificationClassifier.classify(traitsOf(notification))
        } else {
            null
        }
        if (kind == null) {
            remove(sbn.key)
            return false
        }

        val source = LiveSource(pkg, notification.contentIntent, controlsOf(notification, kind))
        live[sbn.key] = source
        _events.tryEmit(
            ProviderEvent.ActivityUpdated(buildActivity(ctx, sbn, notification, kind, source))
        )
        return true
    }

    fun onNotificationRemoved(sbn: StatusBarNotification) = remove(sbn.key)

    fun openSourceApp(activityId: String): Boolean {
        val ctx = appContext ?: return false
        val source = live[activityId] ?: return false
        return SourceAppLauncher.send(ctx, source.contentIntent) ||
            SourceAppLauncher.launchPackage(ctx, source.packageName)
    }

    fun performAction(activityId: String, index: Int): Boolean {
        val ctx = appContext ?: return false
        return SourceAppLauncher.send(ctx, live[activityId]?.controls?.getOrNull(index)?.intent)
    }

    private fun remove(key: String) {
        if (live.remove(key) != null) {
            _events.tryEmit(ProviderEvent.ActivityCleared(key))
        }
    }

    private fun clearAll() {
        live.clear()
        iconCache.clear()
        _events.tryEmit(ProviderEvent.ActivityCleared())
    }

    private fun traitsOf(notification: Notification): LiveNotificationTraits {
        val extras = notification.extras ?: Bundle.EMPTY
        val max = extras.getInt(Notification.EXTRA_PROGRESS_MAX, 0)
        val current = extras.getInt(Notification.EXTRA_PROGRESS, 0)
        return LiveNotificationTraits(
            category = notification.category,
            isOngoing = (notification.flags and Notification.FLAG_ONGOING_EVENT) != 0,
            isGroupSummary = (notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0,
            hasMediaSession = extras.containsKey(Notification.EXTRA_MEDIA_SESSION),
            isPromotedOngoing = (notification.flags and FLAG_PROMOTED_ONGOING) != 0,
            hasProgress = LiveNotificationClassifier.hasProgress(notification),
            isProgressComplete = max in 1..current,
            callType = extras.getInt(EXTRA_CALL_TYPE, LiveNotificationTraits.CALL_TYPE_UNKNOWN),
            hasFullScreenIntent = notification.fullScreenIntent != null,
            hasAnswerIntent = extras.containsKey(EXTRA_ANSWER_INTENT) ||
                notification.actions.orEmpty().any { action ->
                    val label = action.title?.toString()?.lowercase().orEmpty()
                    label.contains("answer") || label.contains("accept")
                }
        )
    }

    private fun buildActivity(
        ctx: Context,
        sbn: StatusBarNotification,
        notification: Notification,
        kind: LiveKind,
        source: LiveSource
    ): IslandActivity {
        val extras = notification.extras ?: Bundle.EMPTY
        val appLabel = AppInfoResolver.label(ctx, source.packageName)
        val title = extras.text(Notification.EXTRA_TITLE) ?: appLabel
        val text = extras.text(Notification.EXTRA_TEXT)

        val max = extras.getInt(Notification.EXTRA_PROGRESS_MAX, 0)
        val indeterminate = extras.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE, false)
        val progress = if (max > 0 && !indeterminate) {
            (extras.getInt(Notification.EXTRA_PROGRESS, 0).toFloat() / max).coerceIn(0f, 1f)
        } else {
            null
        }
        val showsElapsed = extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER, false) &&
            !extras.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN, false)

        val base = IslandActivity(
            id = sbn.key,
            category = ActivityCategory.PROGRESS,
            title = title,
            subtitle = listOfNotNull(appLabel, text).joinToString(" · "),
            // Answering turns an incoming call into a new session that can be dismissed separately.
            sessionKey = "${sbn.key}|$kind",
            startedAtMs = notification.`when`.takeIf { it > 0L && showsElapsed },
            progress = progress,
            actions = source.controls.mapIndexed { index, control ->
                IslandAction(index, control.label, control.tone)
            }
        )
        return when (kind) {
            LiveKind.INCOMING_CALL -> base.copy(
                category = ActivityCategory.CALL,
                priority = IslandPriority.INCOMING_CALL,
                compactBadge = "Call",
                glyph = IslandGlyph.CALL,
                tone = IslandTone.POSITIVE,
                autoExpand = true,
                startedAtMs = null
            )
            LiveKind.ONGOING_CALL -> base.copy(
                category = ActivityCategory.CALL,
                priority = IslandPriority.ONGOING_CALL,
                compactBadge = "Call",
                glyph = IslandGlyph.CALL,
                tone = IslandTone.POSITIVE,
                startedAtMs = if (showsElapsed && notification.`when` > 0L) notification.`when` else null
            )
            LiveKind.NAVIGATION -> base.copy(
                category = ActivityCategory.NAVIGATION,
                priority = IslandPriority.NAVIGATION,
                // Navigation apps put the distance to the next turn first in the title.
                compactBadge = title,
                glyph = IslandGlyph.NAVIGATION
            )
            LiveKind.PROGRESS -> base.copy(
                priority = IslandPriority.PROGRESS,
                compactBadge = progress?.let { "${(it * 100).toInt()}%" } ?: title,
                glyph = IslandGlyph.DOWNLOAD,
                icon = iconCache.getOrPut(source.packageName) {
                    AppInfoResolver.icon(ctx, source.packageName)
                }
            )
        }
    }

    private fun controlsOf(notification: Notification, kind: LiveKind): List<Control> {
        val extras = notification.extras ?: Bundle.EMPTY
        fun control(label: String, extra: String, tone: IslandTone): Control? =
            extras.pendingIntent(extra)?.let { Control(label, it, tone) }

        val callControls = when (kind) {
            LiveKind.INCOMING_CALL -> listOfNotNull(
                control("Decline", EXTRA_DECLINE_INTENT, IslandTone.NEGATIVE),
                control("Answer", EXTRA_ANSWER_INTENT, IslandTone.POSITIVE)
            )
            LiveKind.ONGOING_CALL -> listOfNotNull(
                control("End call", EXTRA_HANG_UP_INTENT, IslandTone.NEGATIVE)
            )
            else -> emptyList()
        }
        if (callControls.isNotEmpty()) return callControls

        return notification.actions.orEmpty()
            // The overlay cannot take keyboard input, so a reply action would do nothing.
            .filter { it.remoteInputs.isNullOrEmpty() }
            .mapNotNull { action ->
                val intent = action.actionIntent ?: return@mapNotNull null
                val label = action.title?.toString()?.trim()?.takeIf { it.isNotEmpty() }
                    ?: return@mapNotNull null
                val lower = label.lowercase()
                val tone = when {
                    lower.contains("decline") || lower.contains("reject") ||
                        lower.contains("end") || lower.contains("hang") -> IslandTone.NEGATIVE
                    lower.contains("answer") || lower.contains("accept") -> IslandTone.POSITIVE
                    else -> IslandTone.ACCENT
                }
                Control(label, intent, tone)
            }
            .take(MAX_ACTIONS)
    }

    private fun Bundle.text(key: String): String? =
        getCharSequence(key)?.toString()?.trim()?.takeIf { it.isNotEmpty() }

    @Suppress("DEPRECATION")
    private fun Bundle.pendingIntent(key: String): PendingIntent? =
        runCatching { getParcelable<PendingIntent>(key) }.getOrNull()
}
