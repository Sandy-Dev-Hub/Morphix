package com.morphix.app.overlay

import android.content.ComponentCallbacks
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.graphics.Rect
import android.os.Build
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.morphix.app.MainActivity
import com.morphix.app.island.ActivityCategory
import com.morphix.app.island.ActivityProviderRegistry
import com.morphix.app.island.IslandActivity
import com.morphix.app.island.IslandState
import com.morphix.app.island.IslandStateManager
import com.morphix.app.island.activityOrNull
import com.morphix.app.permissions.OverlayPermissionHelper
import com.morphix.app.permissions.SourceAppLauncher
import com.morphix.app.providers.LiveNotificationProvider
import com.morphix.app.providers.MusicActivityProvider
import com.morphix.app.providers.NotificationActivityProvider
import com.morphix.app.providers.SpideyActivityProvider
import com.morphix.app.providers.TimerActivityProvider
import com.morphix.app.settings.AnimationPreset
import com.morphix.app.settings.IslandSettings
import com.morphix.app.ui.theme.MorphixColors
import com.morphix.app.ui.theme.MorphixTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import kotlin.math.abs
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Manages the Compose-based WindowManager overlay: a fixed-size compact window, a fixed-size
 * expanded window and a minimal bubble for a second activity. Windows are shown and hidden with
 * View visibility and never resize while visible, so SurfaceFlinger never produces a 1-frame
 * horizontal jump, and a hidden island never blocks touches.
 */
object IslandOverlayController {
    private const val TAG = "MorphixOverlay"

    private const val EXPANDED_WIDTH_DP = 336
    private const val EXPANDED_HEIGHT_DP = 164
    private const val EXPANDED_CORNER_DP = 28
    private const val CALL_BANNER_HEIGHT_DP = 76
    private const val CALL_BANNER_CORNER_DP = 38

    // Slightly larger than expanded target so spring overshoot never clips.
    private const val EXPANDED_WINDOW_WIDTH_DP = 352
    private const val EXPANDED_WINDOW_HEIGHT_DP = 184

    private const val BUBBLE_GAP_DP = 6
    private const val BUBBLE_SHOW_DELAY_MS = 250L
    private const val FIRST_FRAME_TIMEOUT_MS = 250L

    fun springSpecFor(preset: AnimationPreset) =
        IslandMotionConfig.fromPreset(preset).springSpec<Dp>()

    enum class PillColor { BLACK, WHITE }

    val stateManager = IslandStateManager()
    val providerRegistry = ActivityProviderRegistry(stateManager)

    private val _settings = MutableStateFlow(IslandSettings.DEFAULT)
    val settings: StateFlow<IslandSettings> = _settings.asStateFlow()

    /** Stands in for an activity while the user has the idle pill open. */
    private val defaultActivity = IslandActivity(
        id = "morphix-idle",
        category = ActivityCategory.ASSISTANT,
        title = "Morphix",
        subtitle = "No live activities"
    )

    private class OverlayWindow(
        val view: ComposeView,
        val params: WindowManager.LayoutParams,
        val owner: OverlayLifecycleOwner
    )

    /** Where the card starts (over the pill) and ends, relative to its window's top centre. */
    private data class CardPath(val startXPx: Float, val startYPx: Float, val endYPx: Float)

    private val cardPath = MutableStateFlow(CardPath(0f, 0f, 0f))

    private class ScreenInfo(
        val widthPx: Int,
        val heightPx: Int,
        val statusBarHeightPx: Int,
        val density: Float,
        val isLandscape: Boolean,
        val cutout: CutoutInfo,
        val privacyIndicator: CutoutRect?
    )

    private var compact: OverlayWindow? = null
    private var expanded: OverlayWindow? = null
    private var bubble: OverlayWindow? = null
    private var uiScope: CoroutineScope? = null
    private var lastAutoExpandedSession: String? = null

    private var configCallbacks: ComponentCallbacks? = null

    private val _isShowing = MutableStateFlow(false)

    /** True while the overlay is running, even if the island is hidden because nothing is active. */
    val isShowing: StateFlow<Boolean> = _isShowing.asStateFlow()

    private val _isExpanded = MutableStateFlow(false)
    val isExpanded: StateFlow<Boolean> = _isExpanded.asStateFlow()

    private val _showExpandedActions = MutableStateFlow(false)
    val showExpandedActions: StateFlow<Boolean> = _showExpandedActions.asStateFlow()

    private val _cutoutInfo = MutableStateFlow<CutoutInfo?>(null)
    val cutoutInfo: StateFlow<CutoutInfo?> = _cutoutInfo.asStateFlow()

    private val _pillColor = MutableStateFlow(PillColor.BLACK)
    val pillColor: StateFlow<PillColor> = _pillColor.asStateFlow()

    private val _tapCount = MutableStateFlow(0)
    val tapCount: StateFlow<Int> = _tapCount.asStateFlow()

    private val _longPressCount = MutableStateFlow(0)
    val longPressCount: StateFlow<Int> = _longPressCount.asStateFlow()

    private val _lastTapTime = MutableStateFlow<String?>(null)
    val lastTapTime: StateFlow<String?> = _lastTapTime.asStateFlow()

    private val _lastSwipeAction = MutableStateFlow<String?>(null)
    val lastSwipeAction: StateFlow<String?> = _lastSwipeAction.asStateFlow()

    /** The idle island is hidden unless the user asked for the idle pill. */
    internal fun isIslandVisible(state: IslandState, settings: IslandSettings): Boolean = when (state) {
        IslandState.Hidden -> false
        IslandState.Idle -> settings.showIdlePill
        else -> true
    }

    private fun isIslandVisibleNow() = isIslandVisible(stateManager.state.value, _settings.value)

    fun show(context: Context): Boolean {
        if (!OverlayPermissionHelper.isGranted(context)) {
            Log.w(TAG, "Cannot show Compose overlay: SYSTEM_ALERT_WINDOW not granted")
            return false
        }
        if (compact != null) {
            Log.d(TAG, "Compose overlay already running")
            return true
        }

        val appContext = context.applicationContext
        val windowManager = appContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager

        _isExpanded.value = false
        _showExpandedActions.value = false
        lastAutoExpandedSession = null
        stateManager.show()
        providerRegistry.refresh()

        val compactWindow = createWindow(appContext) {
            CompactIslandContent(
                onTap = { onIslandTap(appContext) },
                onLongPress = { onIslandLongPress() },
                onSwipe = { dx, dy, thresholdPx -> onIslandSwipe(dx, dy, thresholdPx) }
            )
        }
        val expandedWindow = createWindow(
            appContext,
            extraFlags = WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
        ) {
            ExpandedIslandContent(
                onTap = { onIslandTap(appContext) },
                onLongPress = { onIslandLongPress() },
                onSwipe = { dx, dy, thresholdPx -> onIslandSwipe(dx, dy, thresholdPx) },
                onOpenApp = { openMainApp(appContext) },
                onStopService = { MorphixOverlayService.stop(appContext) }
            )
        }
        expandedWindow.view.setOnTouchListener { _, event ->
            if (event.actionMasked == MotionEvent.ACTION_OUTSIDE) {
                collapseCard()
                true
            } else {
                false
            }
        }
        val bubbleWindow = createWindow(appContext) { BubbleContent(appContext) }

        compactWindow.view.visibility = if (isIslandVisibleNow()) View.VISIBLE else View.GONE
        expandedWindow.view.visibility = View.GONE
        bubbleWindow.view.visibility = View.GONE
        positionWindows(appContext, compactWindow, expandedWindow, bubbleWindow)

        // The card goes on top, so it covers the pill while the two swap places.
        val windows = listOf(compactWindow, bubbleWindow, expandedWindow)
        try {
            windows.forEach { windowManager.addView(it.view, it.params) }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to add overlay windows", e)
            windows.forEach { destroyWindow(windowManager, it) }
            _isShowing.value = false
            stateManager.hide()
            return false
        }
        compact = compactWindow
        expanded = expandedWindow
        bubble = bubbleWindow
        registerConfigCallback(appContext)
        uiScope = MainScope().also(::observeState)
        _isShowing.value = true
        Log.d(TAG, "Overlay running (cutout=${_cutoutInfo.value?.type})")
        return true
    }

    private fun createWindow(
        appContext: Context,
        extraFlags: Int = 0,
        content: @Composable () -> Unit
    ): OverlayWindow {
        val owner = OverlayLifecycleOwner().apply {
            onCreate()
            onStart()
            onResume()
        }
        val view = ComposeView(appContext).apply {
            owner.attachTo(this)
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent { MorphixTheme { content() } }
        }
        val params = WindowManager.LayoutParams(
            0,
            0,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                extraFlags,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            windowAnimations = 0
            layoutInDisplayCutoutMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            } else {
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        return OverlayWindow(view, params, owner)
    }

    private fun destroyWindow(windowManager: WindowManager, window: OverlayWindow) {
        runCatching { window.owner.apply { onPause(); onStop(); onDestroy() } }
        runCatching { windowManager.removeViewImmediate(window.view) }
    }

    private fun observeState(scope: CoroutineScope) {
        scope.launch {
            stateManager.state.collect { state ->
                if (state !is IslandState.Expanded) {
                    // The open activity ended, or the overlay was cleared.
                    _isExpanded.value = false
                    _showExpandedActions.value = false
                }
                val activity = state.activityOrNull
                if (activity?.autoExpand == true && activity.sessionKey != lastAutoExpandedSession) {
                    lastAutoExpandedSession = activity.sessionKey
                    expandCard()
                }
            }
        }
        scope.launch {
            combine(stateManager.state, _settings, ::isIslandVisible)
                .distinctUntilChanged()
                .collect { visible ->
                    // Hiding waits for the exit animation; see CompactIslandContent.
                    if (visible && !_isExpanded.value) compact?.view?.visibility = View.VISIBLE
                }
        }
        scope.launch {
            combine(
                providerRegistry.secondaryActivity,
                stateManager.state,
                _isExpanded
            ) { secondary, state, isExpanded ->
                secondary != null && state is IslandState.Compact && !isExpanded
            }.distinctUntilChanged().collectLatest { visible ->
                // Let a collapsing card clear the space first.
                if (visible) delay(BUBBLE_SHOW_DELAY_MS)
                bubble?.view?.visibility = if (visible) View.VISIBLE else View.GONE
            }
        }
    }

    fun setPillColor(color: PillColor) {
        _pillColor.value = color
    }

    fun applySettings(context: Context, newSettings: IslandSettings) {
        val safe = newSettings.clamped()
        _settings.value = safe
        _pillColor.value = if (safe.isWhitePill) PillColor.WHITE else PillColor.BLACK
        providerRegistry.transientDurationMs = safe.alertDurationMs.toLong()
        updateWindowLayout(context.applicationContext)
    }

    /** Briefly shows the island so the user can see where it sits while adjusting it. */
    fun previewPlacement() {
        if (!_isShowing.value) return
        providerRegistry.presentAlert(
            IslandActivity(
                id = "morphix-preview",
                category = ActivityCategory.ASSISTANT,
                title = "Alignment preview",
                subtitle = "Hides by itself",
                compactBadge = "Preview"
            )
        )
    }

    /** Confirms that the service started, since an idle island is hidden. */
    fun presentWelcome() {
        providerRegistry.presentAlert(
            IslandActivity(
                id = "morphix-welcome",
                category = ActivityCategory.ASSISTANT,
                title = "Morphix is on",
                subtitle = "The island appears when something is happening",
                compactBadge = "On"
            )
        )
    }

    fun toggleExpanded(): Boolean {
        val nextExpanded = !_isExpanded.value
        if (nextExpanded) {
            if (stateManager.state.value is IslandState.Idle) {
                stateManager.presentActivity(defaultActivity)
            }
            stateManager.expand()
        } else {
            _showExpandedActions.value = false
            stateManager.collapse()
            if (stateManager.state.value.activityOrNull?.id == defaultActivity.id) {
                stateManager.clearActivity()
            }
            // An alert may have been waiting behind the open card.
            providerRegistry.refresh()
        }
        _isExpanded.value = nextExpanded
        return nextExpanded
    }

    fun expandWithActions() {
        if (stateManager.state.value is IslandState.Idle) {
            stateManager.presentActivity(defaultActivity)
        }
        stateManager.expand()
        _isExpanded.value = true
        _showExpandedActions.value = true
        _longPressCount.value = _longPressCount.value + 1
    }

    private fun expandCard() {
        if (_isExpanded.value) return
        expanded?.view?.visibility = View.VISIBLE
        toggleExpanded()
    }

    private fun collapseCard() {
        if (_isExpanded.value) toggleExpanded()
    }

    /** Tap opens the app behind the activity. The idle pill has nothing to open. */
    private fun onIslandTap(appContext: Context) {
        _tapCount.value = _tapCount.value + 1
        _lastTapTime.value = SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(Date())
        stateManager.state.value.activityOrNull?.let { openSourceApp(appContext, it) }
    }

    /** Long press opens the card; a second one reveals Morphix's own actions. */
    private fun onIslandLongPress() {
        if (_isExpanded.value) {
            _longPressCount.value = _longPressCount.value + 1
            _showExpandedActions.value = !_showExpandedActions.value
        } else if (stateManager.state.value is IslandState.Idle) {
            expanded?.view?.visibility = View.VISIBLE
            expandWithActions()
        } else {
            _longPressCount.value = _longPressCount.value + 1
            expandCard()
        }
    }

    private fun openSourceApp(appContext: Context, activity: IslandActivity) {
        // Launch before collapsing: Android allows it because the overlay is on screen.
        val opened = when (activity.category) {
            ActivityCategory.MUSIC -> MusicActivityProvider.openSourceApp()
            ActivityCategory.NOTIFICATION -> {
                NotificationActivityProvider.openCurrentNotification()
                true
            }
            ActivityCategory.CALL,
            ActivityCategory.NAVIGATION,
            ActivityCategory.PROGRESS -> LiveNotificationProvider.openSourceApp(activity.id)
            ActivityCategory.BATTERY ->
                SourceAppLauncher.launch(appContext, Intent(Intent.ACTION_POWER_USAGE_SUMMARY))
            ActivityCategory.SYSTEM,
            ActivityCategory.BLUETOOTH ->
                SourceAppLauncher.launch(appContext, Intent(Settings.ACTION_SOUND_SETTINGS))
            else -> if (activity.id == SpideyActivityProvider.ACTIVITY_ID) {
                SpideyActivityProvider.openSourceApp()
            } else {
                openMainApp(appContext)
                true
            }
        }
        if (!opened) Log.w(TAG, "No app to open for ${activity.category}")
        collapseCard()
    }

    private fun onIslandSwipe(totalDxPx: Float, totalDyPx: Float, thresholdPx: Float) {
        val current = stateManager.state.value.activityOrNull
        val activityCount = when {
            current == null -> 0
            current.isTransient -> 1
            else -> providerRegistry.activeActivities.value.count { !it.isTransient }.coerceAtLeast(1)
        }
        val outcome = IslandGestureRules.evaluateSwipe(
            totalDragXPx = totalDxPx,
            totalDragYPx = totalDyPx,
            thresholdPx = thresholdPx,
            isExpanded = _isExpanded.value,
            activityCount = activityCount
        )
        applySwipeOutcome(outcome)
    }

    fun applySwipeOutcome(outcome: IslandSwipeOutcome) {
        when (outcome) {
            IslandSwipeOutcome.None -> return
            IslandSwipeOutcome.Expand -> {
                if (stateManager.state.value is IslandState.Idle) {
                    expanded?.view?.visibility = View.VISIBLE
                    expandWithActions()
                } else {
                    expandCard()
                }
                _lastSwipeAction.value = "Expand"
            }
            IslandSwipeOutcome.Collapse -> {
                collapseCard()
                _lastSwipeAction.value = "Collapse"
            }
            IslandSwipeOutcome.Dismiss -> {
                dismissCurrent()
                _lastSwipeAction.value = "Dismiss"
            }
            is IslandSwipeOutcome.SwitchActivity -> {
                providerRegistry.cycle(outcome.delta)
                _lastSwipeAction.value = if (outcome.delta > 0) "Next Activity" else "Previous Activity"
            }
        }
        IslandHaptics.perform(
            compact?.view ?: expanded?.view,
            _settings.value.hapticsEnabled,
            IslandHapticEvent.SWIPE
        )
        Log.d(TAG, "Swipe handled: ${_lastSwipeAction.value}")
    }

    private fun dismissCurrent() {
        val activity = stateManager.state.value.activityOrNull ?: return
        collapseCard()
        if (activity.category == ActivityCategory.NOTIFICATION) {
            NotificationActivityProvider.dismissCurrentNotification()
        }
        providerRegistry.dismiss(activity.id)
        if (stateManager.state.value.activityOrNull?.id == activity.id) {
            stateManager.clearActivity()
        }
    }

    private fun openMainApp(appContext: Context) {
        SourceAppLauncher.launch(
            appContext,
            Intent(appContext, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
        )
        collapseCard()
    }

    private fun registerConfigCallback(appContext: Context) {
        if (configCallbacks != null) return
        val callback = object : ComponentCallbacks {
            override fun onConfigurationChanged(newConfig: Configuration) {
                updateWindowLayout(appContext)
            }

            override fun onLowMemory() = Unit
        }
        appContext.registerComponentCallbacks(callback)
        configCallbacks = callback
    }

    private fun unregisterConfigCallback(appContext: Context) {
        val callback = configCallbacks ?: return
        appContext.unregisterComponentCallbacks(callback)
        configCallbacks = null
    }

    private fun updateWindowLayout(appContext: Context) {
        val compactWindow = compact ?: return
        val expandedWindow = expanded ?: return
        val bubbleWindow = bubble ?: return
        positionWindows(appContext, compactWindow, expandedWindow, bubbleWindow)
        val windowManager = appContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        listOf(compactWindow, expandedWindow, bubbleWindow).forEach { window ->
            if (window.view.isAttachedToWindow) {
                runCatching { windowManager.updateViewLayout(window.view, window.params) }
            }
        }
    }

    private fun positionWindows(
        appContext: Context,
        compactWindow: OverlayWindow,
        expandedWindow: OverlayWindow,
        bubbleWindow: OverlayWindow
    ) {
        val screen = readScreen(appContext)
        _cutoutInfo.value = screen.cutout
        val current = _settings.value
        fun px(dp: Float) = (dp * screen.density).toInt()

        val compactW = px(current.widthDp)
        val compactH = px(current.heightDp)
        val compactPos = calculatePosition(screen, compactW, compactH, compactW, compactH)
        compactWindow.params.place(compactPos, compactW, compactH)

        val expandedW = px(EXPANDED_WINDOW_WIDTH_DP.toFloat())
        // Anchored by the compact height so the card grows out of the pill.
        val cardPos = calculatePosition(
            screen,
            expandedW,
            compactH,
            visibleWidthPx = px(EXPANDED_WIDTH_DP.toFloat()),
            visibleHeightPx = px(EXPANDED_HEIGHT_DP.toFloat())
        )
        // The card may have to rest elsewhere than the pill (screen edge, privacy indicator). The
        // window spans both places and the card travels inside it, so nothing jumps.
        val windowY = minOf(compactPos.yPx, cardPos.yPx)
        val travelY = abs(compactPos.yPx - cardPos.yPx)
        expandedWindow.params.place(
            OverlayPosition(cardPos.xPx, windowY),
            expandedW,
            px(EXPANDED_WINDOW_HEIGHT_DP.toFloat()) + travelY
        )
        cardPath.value = CardPath(
            startXPx = (compactPos.xPx + compactW / 2f) - (cardPos.xPx + expandedW / 2f),
            startYPx = (compactPos.yPx - windowY).toFloat(),
            endYPx = (cardPos.yPx - windowY).toFloat()
        )

        val gap = px(BUBBLE_GAP_DP.toFloat())
        val rightX = compactPos.xPx + compactW + gap
        val bubbleX = if (rightX + compactH <= screen.widthPx) {
            rightX
        } else {
            (compactPos.xPx - gap - compactH).coerceAtLeast(0)
        }
        bubbleWindow.params.place(OverlayPosition(bubbleX, compactPos.yPx), compactH, compactH)
    }

    private fun WindowManager.LayoutParams.place(position: OverlayPosition, widthPx: Int, heightPx: Int) {
        x = position.xPx
        y = position.yPx
        width = widthPx
        height = heightPx
    }

    private fun readScreen(appContext: Context): ScreenInfo {
        val windowManager = appContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val displayMetrics = appContext.resources.displayMetrics
        val isLandscape =
            appContext.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

        val widthPx: Int
        val heightPx: Int
        val statusBarHeightPx: Int
        val cutoutRects: List<CutoutRect>
        var privacyIndicator: CutoutRect? = null

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val metrics = windowManager.currentWindowMetrics
            widthPx = metrics.bounds.width()
            heightPx = metrics.bounds.height()
            val insets = metrics.windowInsets
            statusBarHeightPx =
                insets.getInsetsIgnoringVisibility(WindowInsets.Type.statusBars()).top
            cutoutRects = insets.displayCutout?.boundingRects.orEmpty().map { it.toCutoutRect() }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                privacyIndicator = insets.privacyIndicatorBounds?.toCutoutRect()
            }
        } else {
            widthPx = displayMetrics.widthPixels
            heightPx = displayMetrics.heightPixels
            val resId = appContext.resources.getIdentifier("status_bar_height", "dimen", "android")
            statusBarHeightPx = if (resId > 0) appContext.resources.getDimensionPixelSize(resId) else 0
            @Suppress("DEPRECATION")
            val cutout = windowManager.defaultDisplay?.cutout
            cutoutRects = cutout?.boundingRects.orEmpty().map { it.toCutoutRect() }
        }

        return ScreenInfo(
            widthPx = widthPx,
            heightPx = heightPx,
            statusBarHeightPx = statusBarHeightPx,
            density = displayMetrics.density,
            isLandscape = isLandscape,
            cutout = CutoutPositioner.classifyCutout(
                boundingRects = cutoutRects,
                screenWidthPx = widthPx,
                screenHeightPx = heightPx,
                isLandscape = isLandscape
            ),
            privacyIndicator = privacyIndicator
        )
    }

    private fun Rect.toCutoutRect() = CutoutRect(left, top, right, bottom)

    private fun calculatePosition(
        screen: ScreenInfo,
        windowWidthPx: Int,
        anchorHeightPx: Int,
        visibleWidthPx: Int,
        visibleHeightPx: Int
    ): OverlayPosition {
        val current = _settings.value
        val position = CutoutPositioner.calculateOverlayPosition(
            cutoutInfo = screen.cutout,
            screenWidthPx = screen.widthPx,
            screenHeightPx = screen.heightPx,
            density = screen.density,
            isLandscape = screen.isLandscape,
            windowWidthPx = windowWidthPx,
            windowHeightPx = anchorHeightPx,
            statusBarHeightPx = screen.statusBarHeightPx,
            offsetXPx = (current.offsetXdp * screen.density).toInt(),
            offsetYPx = (current.offsetYdp * screen.density).toInt()
        )
        return CutoutPositioner.avoidPrivacyIndicator(
            position = position,
            windowWidthPx = windowWidthPx,
            visibleWidthPx = visibleWidthPx,
            visibleHeightPx = visibleHeightPx,
            indicator = screen.privacyIndicator,
            gapPx = (2 * screen.density).toInt()
        )
    }

    fun remove(context: Context) {
        uiScope?.cancel()
        uiScope = null
        val windows = listOfNotNull(compact, expanded, bubble)
        compact = null
        expanded = null
        bubble = null
        _isExpanded.value = false
        _showExpandedActions.value = false
        stateManager.hide()
        if (windows.isEmpty()) return

        val appContext = context.applicationContext
        unregisterConfigCallback(appContext)
        val windowManager = appContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        windows.forEach { destroyWindow(windowManager, it) }
        _isShowing.value = false
        Log.d(TAG, "Compose overlay removed")
    }

    /** Keeps the last activity drawable while the island animates away after it ended. */
    @Composable
    private fun rememberDrawnActivity(state: IslandState, isVisible: Boolean): IslandActivity? {
        val last = remember { arrayOfNulls<IslandActivity>(1) }
        val current = state.activityOrNull
        if (current != null) last[0] = current
        return current ?: if (isVisible) null else last[0]
    }

    @Composable
    private fun CompactIslandContent(
        onTap: () -> Unit,
        onLongPress: () -> Unit,
        onSwipe: (Float, Float, Float) -> Unit
    ) {
        val pillColor by pillColor.collectAsState()
        val islandState by stateManager.state.collectAsState()
        val currentSettings by settings.collectAsState()
        val musicState by MusicActivityProvider.mediaState.collectAsState()
        val reducedMotion by rememberSystemReducedMotion()

        val isVisible = isIslandVisible(islandState, currentSettings)
        val activity = rememberDrawnActivity(islandState, isVisible)

        val presence = remember { Animatable(if (isVisible) 1f else 0f) }
        LaunchedEffect(isVisible) {
            val target = if (isVisible) 1f else 0f
            if (reducedMotion) {
                presence.snapTo(target)
            } else {
                presence.animateTo(target, spring(stiffness = Spring.StiffnessMediumLow))
            }
            if (!isIslandVisibleNow()) compact?.view?.visibility = View.GONE
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    alpha = presence.value.coerceIn(0f, 1f)
                    scaleX = 0.5f + 0.5f * presence.value
                    scaleY = scaleX
                },
            contentAlignment = Alignment.TopCenter
        ) {
            MorphixIslandPill(
                width = currentSettings.widthDp.dp,
                height = currentSettings.heightDp.dp,
                cornerRadius = currentSettings.cornerRadiusDp
                    .coerceAtMost(currentSettings.heightDp / 2f).dp,
                morphProgress = 0f,
                isWhitePill = pillColor == PillColor.WHITE,
                islandTheme = currentSettings.islandTheme,
                islandAccent = currentSettings.accentColor,
                hapticsEnabled = currentSettings.hapticsEnabled,
                title = activity?.title.orEmpty(),
                subtitle = activity?.subtitle.orEmpty(),
                compactBadge = activity?.compactBadge,
                // The idle pill is plain black, with no indicator.
                accentColor = activity?.tone?.color(
                    accent = currentSettings.accentColor,
                    theme = currentSettings.islandTheme
                ) ?: Color.Transparent,
                activeCategory = activity?.category,
                glyph = activity?.displayGlyph(),
                activityIcon = activity?.icon,
                startedAtMs = activity?.startedAtMs,
                isMusicPlaying = musicState?.isPlaying == true,
                onTap = onTap,
                onLongPress = onLongPress,
                onSwipe = onSwipe
            )
        }
    }

    @Composable
    private fun ExpandedIslandContent(
        onTap: () -> Unit,
        onLongPress: () -> Unit,
        onSwipe: (Float, Float, Float) -> Unit,
        onOpenApp: () -> Unit,
        onStopService: () -> Unit
    ) {
        val pillColor by pillColor.collectAsState()
        val islandState by stateManager.state.collectAsState()
        val targetExpanded by isExpanded.collectAsState()
        val showActions by showExpandedActions.collectAsState()
        val currentSettings by settings.collectAsState()
        val timerSnapshot by TimerActivityProvider.snapshot.collectAsState()
        val musicState by MusicActivityProvider.mediaState.collectAsState()

        val isVisible = isIslandVisible(islandState, currentSettings)
        val activity = rememberDrawnActivity(islandState, isVisible)

        val compactGeo = IslandGeometry(
            currentSettings.widthDp,
            currentSettings.heightDp,
            currentSettings.cornerRadiusDp.coerceAtMost(currentSettings.heightDp / 2f)
        )
        val isCallBanner = activity?.category == ActivityCategory.CALL &&
            activity.actions.size >= 2 &&
            !showActions
        val expandedGeo = IslandGeometry(
            EXPANDED_WIDTH_DP.toFloat(),
            if (isCallBanner) CALL_BANNER_HEIGHT_DP.toFloat() else EXPANDED_HEIGHT_DP.toFloat(),
            if (isCallBanner) CALL_BANNER_CORNER_DP.toFloat() else EXPANDED_CORNER_DP.toFloat()
        )
        val reducedMotion by rememberSystemReducedMotion()
        val path by cardPath.collectAsState()
        // Lags targetExpanded on the way open, until the card is really on screen.
        var morphExpanded by remember { mutableStateOf(false) }
        val morphProgress = rememberIslandMorphProgress(
            targetExpanded = morphExpanded,
            motionConfig = currentSettings.motionConfig(reducedMotion = reducedMotion)
        )
        val currentGeo = interpolateIslandGeometry(compactGeo, expandedGeo, morphProgress.value)

        LaunchedEffect(targetExpanded) {
            if (targetExpanded) {
                // Showing a window takes Android several frames. Wait for the card to be drawn over
                // the pill, at the pill's size, or the start of the animation would be lost.
                expanded?.view?.let {
                    it.visibility = View.VISIBLE
                    it.awaitFrameOnScreen()
                }
                morphExpanded = true
                withFrameNanos { }
                compact?.view?.visibility = View.INVISIBLE
            } else {
                morphExpanded = false
                snapshotFlow { morphProgress.value to morphProgress.isRunning }
                    .first { (v, running) -> v == 0f && !running }
                // Swap back the same way: the pill is drawn underneath before the card goes.
                if (isIslandVisibleNow()) {
                    compact?.view?.let {
                        it.visibility = View.VISIBLE
                        it.awaitFrameOnScreen()
                    }
                } else {
                    compact?.view?.visibility = View.GONE
                }
                expanded?.view?.visibility = View.GONE
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    // The window is a little larger than the card; that margin counts as outside.
                    detectTapGestures(onTap = { collapseCard() })
                }
                .graphicsLayer {
                    // With nothing to collapse into, the card fades out as it shrinks.
                    alpha = if (isVisible) 1f else (morphProgress.value * 2f).coerceIn(0f, 1f)
                    val progress = morphProgress.value
                    translationX = path.startXPx * (1f - progress)
                    translationY = path.startYPx + (path.endYPx - path.startYPx) * progress
                },
            contentAlignment = Alignment.TopCenter
        ) {
            MorphixIslandPill(
                width = currentGeo.widthAsDp(),
                height = currentGeo.heightAsDp(),
                cornerRadius = currentGeo.cornerAsDp(),
                morphProgress = morphProgress.value,
                isWhitePill = pillColor == PillColor.WHITE,
                islandTheme = currentSettings.islandTheme,
                islandAccent = currentSettings.accentColor,
                hapticsEnabled = currentSettings.hapticsEnabled,
                title = activity?.title.orEmpty(),
                subtitle = activity?.subtitle.orEmpty(),
                compactBadge = activity?.compactBadge,
                accentColor = activity?.tone?.color(
                    accent = currentSettings.accentColor,
                    theme = currentSettings.islandTheme
                ) ?: Color.Transparent,
                activeCategory = activity?.category,
                glyph = activity?.displayGlyph(),
                activityIcon = activity?.icon,
                startedAtMs = activity?.startedAtMs,
                activityProgress = activity?.progress,
                actions = activity?.actions.orEmpty(),
                isTimerPaused = timerSnapshot.isPaused,
                isTimerFinished = timerSnapshot.isFinished,
                isMusicPlaying = musicState?.isPlaying == true,
                musicPositionMs = rememberMusicPosition(
                    musicState,
                    isVisible = targetExpanded && activity?.category == ActivityCategory.MUSIC
                ),
                musicDurationMs = musicState?.durationMs ?: 0L,
                showActions = showActions,
                onTap = onTap,
                onLongPress = onLongPress,
                onSwipe = onSwipe,
                onOpenApp = onOpenApp,
                onCollapse = { collapseCard() },
                onStop = onStopService,
                onTimerPauseResume = {
                    if (timerSnapshot.isPaused) TimerActivityProvider.resume() else TimerActivityProvider.pause()
                },
                onTimerCancel = { TimerActivityProvider.cancel() },
                onMusicPrevious = { MusicActivityProvider.skipToPrevious() },
                onMusicPlayPause = { MusicActivityProvider.togglePlayPause() },
                onMusicNext = { MusicActivityProvider.skipToNext() },
                onNotificationOpen = onTap,
                onNotificationDismiss = { dismissCurrent() },
                onAction = { action ->
                    val current = activity ?: return@MorphixIslandPill
                    if (current.category == ActivityCategory.ASSISTANT) {
                        SpideyActivityProvider.performAction(action.index)
                    } else {
                        LiveNotificationProvider.performAction(current.id, action.index)
                    }
                    collapseCard()
                }
            )
        }
    }

    /** Suspends until this view's next frame has been handed to the display. */
    private suspend fun View.awaitFrameOnScreen() {
        withTimeoutOrNull(FIRST_FRAME_TIMEOUT_MS) {
            suspendCancellableCoroutine { continuation ->
                viewTreeObserver.registerFrameCommitCallback { continuation.resume(Unit) }
                invalidate()
            }
        }
    }

    /** Minimal presentation of a second ongoing activity. */
    @Composable
    private fun BubbleContent(appContext: Context) {
        val secondary by providerRegistry.secondaryActivity.collectAsState()
        val currentSettings by settings.collectAsState()
        val pillColor by pillColor.collectAsState()
        val view = LocalView.current
        val activity = secondary ?: return
        val theme = currentSettings.islandTheme
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .clip(CircleShape)
                .pointerInput(activity.id) {
                    detectTapGestures(
                        onTap = { openSourceApp(appContext, activity) },
                        onLongPress = {
                            IslandHaptics.perform(
                                view,
                                currentSettings.hapticsEnabled,
                                IslandHapticEvent.LONG_PRESS
                            )
                            providerRegistry.focus(activity.id)
                            expandCard()
                        }
                    )
                },
            shape = CircleShape,
            color = theme.containerColor,
            border = BorderStroke(1.dp, theme.borderColor)
        ) {
            Box(contentAlignment = Alignment.Center) {
                IslandActivityIcon(
                    icon = activity.icon,
                    glyph = activity.displayGlyph(),
                    tint = activity.tone.color(
                        accent = currentSettings.accentColor,
                        theme = theme
                    ),
                    size = (currentSettings.heightDp * 0.53f).dp
                )
            }
        }
    }
}
