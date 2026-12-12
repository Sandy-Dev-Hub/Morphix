package com.morphix.app.providers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.morphix.app.island.ActivityCategory
import com.morphix.app.island.ActivityProvider
import com.morphix.app.island.IslandAction
import com.morphix.app.island.IslandActivity
import com.morphix.app.island.IslandGlyph
import com.morphix.app.island.IslandPriority
import com.morphix.app.island.IslandTone
import com.morphix.app.island.ProviderEvent
import com.morphix.app.permissions.SourceAppLauncher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

enum class SpideyState {
    IDLE,
    LISTENING,
    THINKING,
    SPEAKING,
    EXECUTING,
    CONFIRMATION,
    ERROR;

    companion object {
        fun fromWire(raw: String?): SpideyState? =
            entries.firstOrNull { it.name.equals(raw?.trim(), ignoreCase = true) }
    }
}

/**
 * Pure-Kotlin mapper from SPIDEY assistant states into Morphix [IslandActivity] models,
 * respecting Privacy Mode.
 */
object SpideyStateMapper {

    const val ACTION_STOP = 1
    const val ACTION_CONFIRM = 2
    const val ACTION_CANCEL = 3

    fun toIslandActivity(
        state: SpideyState,
        subtitle: String?,
        privacyModeEnabled: Boolean
    ): IslandActivity? {
        val cleanSubtitle = subtitle?.trim()?.takeIf { it.isNotEmpty() }
        return when (state) {
            SpideyState.IDLE -> null
            SpideyState.LISTENING -> IslandActivity(
                id = SpideyActivityProvider.ACTIVITY_ID,
                category = ActivityCategory.ASSISTANT,
                title = "SPIDEY",
                subtitle = if (privacyModeEnabled) "Listening…" else cleanSubtitle ?: "Listening…",
                compactBadge = "Listening",
                priority = IslandPriority.ASSISTANT,
                sessionKey = "spidey-listening",
                glyph = IslandGlyph.MIC,
                tone = IslandTone.ACCENT,
                actions = listOf(IslandAction(ACTION_STOP, "Stop", IslandTone.NEGATIVE))
            )
            SpideyState.THINKING -> IslandActivity(
                id = SpideyActivityProvider.ACTIVITY_ID,
                category = ActivityCategory.ASSISTANT,
                title = "SPIDEY",
                subtitle = if (privacyModeEnabled) "Thinking…" else cleanSubtitle ?: "Thinking…",
                compactBadge = "Thinking",
                priority = IslandPriority.ASSISTANT,
                sessionKey = "spidey-thinking",
                glyph = IslandGlyph.MIC,
                tone = IslandTone.ACCENT,
                actions = listOf(IslandAction(ACTION_STOP, "Cancel", IslandTone.NEGATIVE))
            )
            SpideyState.SPEAKING -> IslandActivity(
                id = SpideyActivityProvider.ACTIVITY_ID,
                category = ActivityCategory.ASSISTANT,
                title = "SPIDEY",
                subtitle = if (privacyModeEnabled) "Speaking…" else cleanSubtitle ?: "Speaking…",
                compactBadge = "Speaking",
                priority = IslandPriority.ASSISTANT,
                sessionKey = "spidey-speaking",
                glyph = IslandGlyph.MIC,
                tone = IslandTone.POSITIVE,
                actions = listOf(IslandAction(ACTION_STOP, "Stop", IslandTone.NEGATIVE))
            )
            SpideyState.EXECUTING -> IslandActivity(
                id = SpideyActivityProvider.ACTIVITY_ID,
                category = ActivityCategory.ASSISTANT,
                title = "SPIDEY",
                subtitle = if (privacyModeEnabled) "Running action…" else cleanSubtitle ?: "Running action…",
                compactBadge = "Working",
                priority = IslandPriority.ASSISTANT,
                sessionKey = "spidey-executing",
                glyph = IslandGlyph.MIC,
                tone = IslandTone.ACCENT,
                actions = listOf(IslandAction(ACTION_STOP, "Cancel", IslandTone.NEGATIVE))
            )
            SpideyState.CONFIRMATION -> IslandActivity(
                id = SpideyActivityProvider.ACTIVITY_ID,
                category = ActivityCategory.ASSISTANT,
                title = "SPIDEY",
                subtitle = if (privacyModeEnabled) {
                    "Action confirmation needed"
                } else {
                    cleanSubtitle ?: "Confirm action?"
                },
                compactBadge = "Confirm",
                priority = IslandPriority.ACTIONABLE,
                sessionKey = "spidey-confirm-${cleanSubtitle.orEmpty().hashCode()}",
                autoExpand = true,
                glyph = IslandGlyph.MIC,
                tone = IslandTone.WARNING,
                actions = listOf(
                    IslandAction(ACTION_CONFIRM, "Confirm", IslandTone.POSITIVE),
                    IslandAction(ACTION_CANCEL, "Cancel", IslandTone.NEGATIVE)
                )
            )
            SpideyState.ERROR -> IslandActivity(
                id = SpideyActivityProvider.ACTIVITY_ID,
                category = ActivityCategory.ASSISTANT,
                title = "SPIDEY",
                subtitle = if (privacyModeEnabled) "Assistant alert" else cleanSubtitle ?: "Couldn't complete action",
                compactBadge = "Alert",
                priority = IslandPriority.SYSTEM_ALERT,
                isTransient = true,
                sessionKey = "spidey-error-${cleanSubtitle.orEmpty().hashCode()}",
                glyph = IslandGlyph.MIC,
                tone = IslandTone.NEGATIVE
            )
        }
    }
}

/**
 * Event-driven bridge for SPIDEY (`com.spidey.assistant`) over explicit local broadcasts.
 * Uses no background polling, no internet, and no Accessibility Service; never logs voice text.
 */
object SpideyActivityProvider : ActivityProvider {

    /**
     * SPIDEY is still in development, so the app presents it as upcoming and the overlay service
     * does not register this bridge. Set to true when SPIDEY ships.
     */
    const val IS_RELEASED = false

    const val PROJECT_URL = "https://github.com/Sandy-Dev-Hub/Spidey"

    const val ACTIVITY_ID = "morphix-spidey"
    const val SPIDEY_PACKAGE = "com.spidey.assistant"
    const val ACTION_SPIDEY_STATE = "com.morphix.app.action.SPIDEY_STATE"
    const val ACTION_MORPHIX_COMMAND = "com.spidey.assistant.action.MORPHIX_COMMAND"

    const val EXTRA_STATE = "state"
    const val EXTRA_SUBTITLE = "subtitle"
    const val EXTRA_SENDER_PACKAGE = "sender_package"
    const val EXTRA_COMMAND = "command"

    const val COMMAND_STOP = "STOP"
    const val COMMAND_CONFIRM = "CONFIRM"
    const val COMMAND_CANCEL = "CANCEL"

    private const val MIN_UPDATE_INTERVAL_MS = 120L

    override val id: String = "spidey"
    override val category: ActivityCategory = ActivityCategory.ASSISTANT
    override val requiredPermission: String? = null

    private val _isAvailable = MutableStateFlow(false)
    override val isAvailable: StateFlow<Boolean> = _isAvailable.asStateFlow()

    private val _events = MutableSharedFlow<ProviderEvent>(
        replay = 1,
        extraBufferCapacity = 16
    )
    override val events: Flow<ProviderEvent> = _events.asSharedFlow()

    private var appContext: Context? = null
    private var receiver: BroadcastReceiver? = null
    private var enabledByUser: Boolean = false
    private var privacyModeEnabled: Boolean = false

    private var lastState: SpideyState = SpideyState.IDLE
    private var lastSubtitle: String? = null
    private var lastEventAtMs: Long = 0L

    fun attachContext(context: Context) {
        appContext = context.applicationContext
    }

    fun isSpideyInstalled(context: Context): Boolean = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.getPackageInfo(
                SPIDEY_PACKAGE,
                PackageManager.PackageInfoFlags.of(0)
            )
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(SPIDEY_PACKAGE, 0)
        }
        true
    } catch (_: Exception) {
        false
    }

    fun updateConfig(enabled: Boolean, privacyMode: Boolean) {
        val privacyChanged = privacyModeEnabled != privacyMode
        enabledByUser = enabled
        privacyModeEnabled = privacyMode
        if (!enabled) {
            clearState()
        } else if (privacyChanged && lastState != SpideyState.IDLE) {
            emitState(lastState, lastSubtitle)
        }
    }

    override fun start() {
        val ctx = appContext ?: return
        val installed = isSpideyInstalled(ctx)
        _isAvailable.value = installed
        _events.tryEmit(ProviderEvent.AvailabilityChanged(installed))
        if (receiver != null) return

        val filter = IntentFilter(ACTION_SPIDEY_STATE)
        val br = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (intent?.action != ACTION_SPIDEY_STATE) return
                val rawState = intent.getStringExtra(EXTRA_STATE)
                val parsedState = SpideyState.fromWire(rawState) ?: return
                val subtitle = intent.getStringExtra(EXTRA_SUBTITLE)
                val sender = intent.getStringExtra(EXTRA_SENDER_PACKAGE)
                onStateReceived(parsedState, subtitle, sender)
            }
        }
        ContextCompat.registerReceiver(ctx, br, filter, ContextCompat.RECEIVER_EXPORTED)
        receiver = br
    }

    override fun stop() {
        val ctx = appContext
        receiver?.let { br ->
            runCatching { ctx?.unregisterReceiver(br) }
        }
        receiver = null
        clearState()
    }

    fun onStateReceived(
        state: SpideyState,
        subtitle: String?,
        senderPackage: String?,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        if (!enabledByUser) return false
        if (senderPackage != null && senderPackage != SPIDEY_PACKAGE) return false
        if (state == lastState && subtitle == lastSubtitle && nowMs - lastEventAtMs < MIN_UPDATE_INTERVAL_MS) {
            return false
        }
        lastState = state
        lastSubtitle = subtitle
        lastEventAtMs = nowMs
        emitState(state, subtitle)
        return true
    }

    fun openSourceApp(): Boolean {
        val ctx = appContext ?: return false
        return SourceAppLauncher.launchPackage(ctx, SPIDEY_PACKAGE)
    }

    fun performAction(actionIndex: Int) {
        val command = when (actionIndex) {
            SpideyStateMapper.ACTION_STOP -> COMMAND_STOP
            SpideyStateMapper.ACTION_CONFIRM -> COMMAND_CONFIRM
            SpideyStateMapper.ACTION_CANCEL -> COMMAND_CANCEL
            else -> return
        }
        appContext?.let { ctx ->
            val intent = Intent(ACTION_MORPHIX_COMMAND)
                .setPackage(SPIDEY_PACKAGE)
                .putExtra(EXTRA_COMMAND, command)
            ctx.sendBroadcast(intent)
        }
        clearState()
    }

    private fun emitState(state: SpideyState, subtitle: String?) {
        val activity = SpideyStateMapper.toIslandActivity(
            state = state,
            subtitle = subtitle,
            privacyModeEnabled = privacyModeEnabled
        )
        if (activity == null) {
            _events.tryEmit(ProviderEvent.ActivityCleared(ACTIVITY_ID))
        } else {
            _events.tryEmit(ProviderEvent.ActivityUpdated(activity))
        }
    }

    private fun clearState() {
        lastState = SpideyState.IDLE
        lastSubtitle = null
        _events.tryEmit(ProviderEvent.ActivityCleared(ACTIVITY_ID))
    }
}
