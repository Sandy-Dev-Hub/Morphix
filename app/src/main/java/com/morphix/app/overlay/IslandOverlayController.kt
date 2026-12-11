package com.morphix.app.overlay

import android.content.ComponentCallbacks
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.os.Build
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.morphix.app.MainActivity
import com.morphix.app.island.ActivityCategory
import com.morphix.app.island.ActivityProviderRegistry
import com.morphix.app.island.IslandActivity
import com.morphix.app.island.IslandState
import com.morphix.app.island.IslandStateManager
import com.morphix.app.permissions.OverlayPermissionHelper
import com.morphix.app.providers.TimerActivityProvider
import com.morphix.app.settings.AnimationPreset
import com.morphix.app.settings.IslandSettings
import com.morphix.app.ui.theme.MorphixColors
import com.morphix.app.ui.theme.MorphixTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Manages the Compose-based WindowManager overlay using a fixed-size compact window
 * and a fixed-size expanded window (View.GONE when collapsed).
 * Because neither window resizes or shifts X while visible, SurfaceFlinger never produces
 * a 1-frame horizontal jump when collapsing.
 */
object IslandOverlayController {
    private const val TAG = "MorphixOverlay"

    private const val EXPANDED_WIDTH_DP = 336
    private const val EXPANDED_HEIGHT_DP = 148
    private const val EXPANDED_CORNER_DP = 28

    // Slightly larger than expanded target so spring overshoot never clips.
    private const val EXPANDED_WINDOW_WIDTH_DP = 352
    private const val EXPANDED_WINDOW_HEIGHT_DP = 168

    fun springSpecFor(preset: AnimationPreset) =
        IslandMotionConfig.fromPreset(preset).springSpec<Dp>()

    enum class PillColor { BLACK, WHITE }

    val stateManager = IslandStateManager()
    val providerRegistry = ActivityProviderRegistry(stateManager)

    private val _settings = MutableStateFlow(IslandSettings.DEFAULT)
    val settings: StateFlow<IslandSettings> = _settings.asStateFlow()

    private val defaultActivity = IslandActivity(
        id = "morphix-idle",
        category = ActivityCategory.ASSISTANT,
        title = "Morphix",
        subtitle = "Island active · Tap to collapse"
    )

    private var compactView: ComposeView? = null
    private var compactParams: WindowManager.LayoutParams? = null
    private var compactLifecycleOwner: OverlayLifecycleOwner? = null

    private var expandedView: ComposeView? = null
    private var expandedParams: WindowManager.LayoutParams? = null
    private var expandedLifecycleOwner: OverlayLifecycleOwner? = null

    private var configCallbacks: ComponentCallbacks? = null

    private val _isShowing = MutableStateFlow(false)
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

    private val _activities = MutableStateFlow(listOf(defaultActivity))
    private val _activeIndex = MutableStateFlow(0)

    fun show(context: Context): Boolean {
        if (!OverlayPermissionHelper.isGranted(context)) {
            Log.w(TAG, "Cannot show Compose overlay: SYSTEM_ALERT_WINDOW not granted")
            return false
        }
        if (compactView != null) {
            Log.d(TAG, "Compose overlay already visible")
            return true
        }

        val appContext = context.applicationContext
        val windowManager = appContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val density = appContext.resources.displayMetrics.density
        val currentSettings = _settings.value

        val compactW = (currentSettings.widthDp * density).toInt()
        val compactH = (currentSettings.heightDp * density).toInt()
        val compactPos = computePositionAndUpdateCutout(appContext, compactW, compactH)

        val expandedW = (EXPANDED_WINDOW_WIDTH_DP * density).toInt()
        val expandedH = (EXPANDED_WINDOW_HEIGHT_DP * density).toInt()
        val expandedPos = computePositionAndUpdateCutout(appContext, expandedW, compactH)

        val cOwner = OverlayLifecycleOwner().apply {
            onCreate()
            onStart()
            onResume()
        }
        val eOwner = OverlayLifecycleOwner().apply {
            onCreate()
            onStart()
            onResume()
        }

        _isExpanded.value = false
        _showExpandedActions.value = false
        _activities.value = listOf(defaultActivity)
        _activeIndex.value = 0
        stateManager.show()
        if (providerRegistry.activeActivities.value.isEmpty()) {
            stateManager.presentActivity(defaultActivity)
        }

        val cView = ComposeView(appContext).apply {
            cOwner.attachTo(this)
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                MorphixTheme {
                    CompactIslandContent(
                        onTap = { onIslandTap(appContext) },
                        onLongPress = { onIslandLongPress(appContext) },
                        onSwipe = { dx, dy, thresholdPx ->
                            onIslandSwipe(appContext, dx, dy, thresholdPx)
                        }
                    )
                }
            }
        }

        val eView = ComposeView(appContext).apply {
            visibility = View.GONE
            eOwner.attachTo(this)
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                MorphixTheme {
                    ExpandedIslandContent(
                        onTap = { onIslandTap(appContext) },
                        onLongPress = { onIslandLongPress(appContext) },
                        onSwipe = { dx, dy, thresholdPx ->
                            onIslandSwipe(appContext, dx, dy, thresholdPx)
                        },
                        onOpenApp = { openMainApp(appContext) },
                        onCollapse = { collapseFromAction(appContext) },
                        onStopService = { MorphixOverlayService.stop(appContext) },
                        onSettleCollapsed = {
                            cView.visibility = View.VISIBLE
                            withFrameNanos { }
                            delay(16)
                            if (!_isExpanded.value) {
                                visibility = View.GONE
                            }
                        },
                        onStartExpanded = {
                            visibility = View.VISIBLE
                            withFrameNanos { }
                            if (_isExpanded.value) {
                                cView.visibility = View.INVISIBLE
                            }
                        }
                    )
                }
            }
        }

        val cParams = createOverlayParams(compactW, compactH, compactPos)
        val eParams = createOverlayParams(expandedW, expandedH, expandedPos)

        try {
            windowManager.addView(eView, eParams)
            windowManager.addView(cView, cParams)
            compactLifecycleOwner = cOwner
            expandedLifecycleOwner = eOwner
            compactView = cView
            expandedView = eView
            compactParams = cParams
            expandedParams = eParams
            registerConfigCallback(appContext)
            _isShowing.value = true
            Log.d(
                TAG,
                "Compose dual-window overlay shown (compact=${compactW}x${compactH}, cutout=${_cutoutInfo.value?.type})"
            )
            return true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to add overlay windows", e)
            runCatching {
                windowManager.removeViewImmediate(cView)
            }
            runCatching {
                windowManager.removeViewImmediate(eView)
            }
            runCatching {
                cOwner.onPause(); cOwner.onStop(); cOwner.onDestroy()
                eOwner.onPause(); eOwner.onStop(); eOwner.onDestroy()
            }
            _isShowing.value = false
            stateManager.hide()
            return false
        }
    }

    private fun createOverlayParams(
        widthPx: Int,
        heightPx: Int,
        position: OverlayPosition
    ): WindowManager.LayoutParams = WindowManager.LayoutParams(
        widthPx,
        heightPx,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
        PixelFormat.TRANSLUCENT
    ).apply {
        gravity = Gravity.TOP or Gravity.START
        x = position.xPx
        y = position.yPx
        windowAnimations = 0
        layoutInDisplayCutoutMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        } else {
            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
    }

    fun setPillColor(color: PillColor) {
        _pillColor.value = color
    }

    fun applySettings(context: Context, newSettings: IslandSettings) {
        val safe = newSettings.clamped()
        _settings.value = safe
        _pillColor.value = if (safe.isWhitePill) PillColor.WHITE else PillColor.BLACK

        val cView = compactView ?: return
        val cParams = compactParams ?: return
        if (!cView.isAttachedToWindow) return

        val appContext = context.applicationContext
        val windowManager = appContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val density = appContext.resources.displayMetrics.density

        val compactW = (safe.widthDp * density).toInt()
        val compactH = (safe.heightDp * density).toInt()
        val compactPos = computePositionAndUpdateCutout(appContext, compactW, compactH)
        cParams.width = compactW
        cParams.height = compactH
        cParams.x = compactPos.xPx
        cParams.y = compactPos.yPx
        runCatching { windowManager.updateViewLayout(cView, cParams) }

        val eView = expandedView
        val eParams = expandedParams
        if (eView != null && eParams != null && eView.isAttachedToWindow) {
            val expandedW = (EXPANDED_WINDOW_WIDTH_DP * density).toInt()
            val expandedH = (EXPANDED_WINDOW_HEIGHT_DP * density).toInt()
            val expandedPos = computePositionAndUpdateCutout(appContext, expandedW, compactH)
            eParams.width = expandedW
            eParams.height = expandedH
            eParams.x = expandedPos.xPx
            eParams.y = expandedPos.yPx
            runCatching { windowManager.updateViewLayout(eView, eParams) }
        }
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

    private fun onIslandTap(appContext: Context) {
        val newCount = _tapCount.value + 1
        val timestamp = SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(Date())
        _tapCount.value = newCount
        _lastTapTime.value = timestamp

        val nextExpanded = toggleExpanded()
        if (nextExpanded) {
            expandedView?.visibility = View.VISIBLE
        }
        Log.d(TAG, "Compose island tapped! count=$newCount expanded=$nextExpanded at $timestamp")
    }

    private fun onIslandLongPress(appContext: Context) {
        expandedView?.visibility = View.VISIBLE
        expandWithActions()
        Log.d(TAG, "Compose island long-pressed! count=${_longPressCount.value} (tapCount=${_tapCount.value})")
    }

    private fun onIslandSwipe(
        appContext: Context,
        totalDxPx: Float,
        totalDyPx: Float,
        thresholdPx: Float
    ) {
        val currentCount = if (stateManager.state.value is IslandState.Idle) 0 else _activities.value.size
        val outcome = IslandGestureRules.evaluateSwipe(
            totalDragXPx = totalDxPx,
            totalDragYPx = totalDyPx,
            thresholdPx = thresholdPx,
            isExpanded = _isExpanded.value,
            activityCount = currentCount
        )
        applySwipeOutcome(appContext, outcome)
    }

    fun applySwipeOutcome(appContext: Context?, outcome: IslandSwipeOutcome) {
        when (outcome) {
            IslandSwipeOutcome.None -> Unit
            IslandSwipeOutcome.Expand -> {
                if (!_isExpanded.value) {
                    expandedView?.visibility = View.VISIBLE
                    toggleExpanded()
                }
                _lastSwipeAction.value = "Expand"
                IslandHaptics.perform(expandedView ?: compactView, _settings.value.hapticsEnabled, IslandHapticEvent.SWIPE)
            }
            IslandSwipeOutcome.Collapse -> {
                if (_isExpanded.value) {
                    _showExpandedActions.value = false
                    toggleExpanded()
                }
                _lastSwipeAction.value = "Collapse"
                IslandHaptics.perform(expandedView ?: compactView, _settings.value.hapticsEnabled, IslandHapticEvent.SWIPE)
            }
            IslandSwipeOutcome.Dismiss -> {
                _showExpandedActions.value = false
                _isExpanded.value = false
                stateManager.clearActivity()
                _lastSwipeAction.value = "Dismiss"
                IslandHaptics.perform(compactView ?: expandedView, _settings.value.hapticsEnabled, IslandHapticEvent.SWIPE)
            }
            is IslandSwipeOutcome.SwitchActivity -> {
                val list = _activities.value
                if (list.isNotEmpty()) {
                    val nextIndex = IslandGestureRules.resolveActivityIndex(
                        currentIndex = _activeIndex.value,
                        delta = outcome.delta,
                        count = list.size
                    )
                    _activeIndex.value = nextIndex
                    stateManager.presentActivity(list[nextIndex])
                }
                _lastSwipeAction.value = if (outcome.delta > 0) "Next Activity" else "Previous Activity"
                IslandHaptics.perform(compactView ?: expandedView, _settings.value.hapticsEnabled, IslandHapticEvent.SWIPE)
            }
        }
        if (outcome != IslandSwipeOutcome.None) {
            Log.d(TAG, "Swipe handled: ${_lastSwipeAction.value}")
        }
    }

    private fun collapseFromAction(appContext: Context) {
        _showExpandedActions.value = false
        if (_isExpanded.value) {
            toggleExpanded()
        }
    }

    private fun openMainApp(appContext: Context) {
        val intent = Intent(appContext, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        runCatching { appContext.startActivity(intent) }
        collapseFromAction(appContext)
    }

    private fun refreshPositionForCurrentBounds(context: Context) {
        val cView = compactView ?: return
        val cParams = compactParams ?: return
        if (!cView.isAttachedToWindow) return

        val appContext = context.applicationContext
        val windowManager = appContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager

        val cPos = computePositionAndUpdateCutout(appContext, cParams.width, cParams.height)
        cParams.x = cPos.xPx
        cParams.y = cPos.yPx
        runCatching { windowManager.updateViewLayout(cView, cParams) }

        val eView = expandedView
        val eParams = expandedParams
        if (eView != null && eParams != null && eView.isAttachedToWindow) {
            val ePos = computePositionAndUpdateCutout(appContext, eParams.width, cParams.height)
            eParams.x = ePos.xPx
            eParams.y = ePos.yPx
            runCatching { windowManager.updateViewLayout(eView, eParams) }
        }
    }

    private fun registerConfigCallback(appContext: Context) {
        if (configCallbacks != null) return
        val callback = object : ComponentCallbacks {
            override fun onConfigurationChanged(newConfig: Configuration) {
                refreshPositionForCurrentBounds(appContext)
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

    private fun computePositionAndUpdateCutout(
        appContext: Context,
        windowWidthPx: Int,
        windowHeightPx: Int
    ): OverlayPosition {
        val windowManager = appContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val density = appContext.resources.displayMetrics.density
        val isLandscape =
            appContext.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

        val screenWidthPx: Int
        val screenHeightPx: Int
        val statusBarHeightPx: Int
        val cutoutRects: List<CutoutRect>

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val metrics = windowManager.currentWindowMetrics
            val bounds = metrics.bounds
            screenWidthPx = bounds.width()
            screenHeightPx = bounds.height()
            val insets = metrics.windowInsets
            statusBarHeightPx =
                insets.getInsetsIgnoringVisibility(WindowInsets.Type.statusBars()).top
            cutoutRects = insets.displayCutout?.boundingRects?.map { rect ->
                CutoutRect(rect.left, rect.top, rect.right, rect.bottom)
            }.orEmpty()
        } else {
            val dm = appContext.resources.displayMetrics
            screenWidthPx = dm.widthPixels
            screenHeightPx = dm.heightPixels
            val resId = appContext.resources.getIdentifier("status_bar_height", "dimen", "android")
            statusBarHeightPx = if (resId > 0) appContext.resources.getDimensionPixelSize(resId) else 0
            @Suppress("DEPRECATION")
            val cutout = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                windowManager.defaultDisplay?.cutout
            } else {
                null
            }
            cutoutRects = cutout?.boundingRects?.map { rect ->
                CutoutRect(rect.left, rect.top, rect.right, rect.bottom)
            }.orEmpty()
        }

        val info = CutoutPositioner.classifyCutout(
            boundingRects = cutoutRects,
            screenWidthPx = screenWidthPx,
            screenHeightPx = screenHeightPx,
            isLandscape = isLandscape
        )
        _cutoutInfo.value = info

        val currentSettings = _settings.value
        return CutoutPositioner.calculateOverlayPosition(
            cutoutInfo = info,
            screenWidthPx = screenWidthPx,
            screenHeightPx = screenHeightPx,
            density = density,
            isLandscape = isLandscape,
            windowWidthPx = windowWidthPx,
            windowHeightPx = windowHeightPx,
            statusBarHeightPx = statusBarHeightPx,
            offsetXPx = (currentSettings.offsetXdp * density).toInt(),
            offsetYPx = (currentSettings.offsetYdp * density).toInt()
        )
    }

    fun remove(context: Context) {
        val cView = compactView
        val eView = expandedView
        val cOwner = compactLifecycleOwner
        val eOwner = expandedLifecycleOwner
        if (cView == null && eView == null && cOwner == null && eOwner == null) {
            _isExpanded.value = false
            _showExpandedActions.value = false
            stateManager.hide()
            return
        }

        val appContext = context.applicationContext
        unregisterConfigCallback(appContext)
        val windowManager =
            appContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager

        try {
            cOwner?.apply { onPause(); onStop(); onDestroy() }
            eOwner?.apply { onPause(); onStop(); onDestroy() }
            if (cView != null) windowManager.removeViewImmediate(cView)
            if (eView != null) windowManager.removeViewImmediate(eView)
        } catch (e: Exception) {
            Log.w(TAG, "Compose overlay cleanup warning", e)
        } finally {
            compactView = null
            compactParams = null
            compactLifecycleOwner = null
            expandedView = null
            expandedParams = null
            expandedLifecycleOwner = null
            _isExpanded.value = false
            _showExpandedActions.value = false
            _isShowing.value = false
            stateManager.hide()
            Log.d(TAG, "Compose overlay removed")
        }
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

        if (islandState is IslandState.Hidden) return

        val compactWidthDp = currentSettings.widthDp
        val compactHeightDp = currentSettings.heightDp
        val compactCornerDp = currentSettings.cornerRadiusDp.coerceAtMost(compactHeightDp / 2f)
        val isBlack = pillColor == PillColor.BLACK
        val isIdle = islandState is IslandState.Idle
        val activeActivity = when (val s = islandState) {
            is IslandState.Compact -> s.activity
            is IslandState.Expanded -> s.activity
            else -> null
        }

        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter
        ) {
            MorphixIslandPill(
                width = compactWidthDp.dp,
                height = compactHeightDp.dp,
                cornerRadius = compactCornerDp.dp,
                morphProgress = 0f,
                isWhitePill = !isBlack,
                hapticsEnabled = currentSettings.hapticsEnabled,
                title = activeActivity?.title ?: "Morphix",
                subtitle = if (isIdle) "Idle · Tap to wake" else activeActivity?.subtitle.orEmpty(),
                compactBadge = activeActivity?.compactBadge,
                accentColor = accentColorFor(activeActivity),
                activeCategory = activeActivity?.category,
                showActions = false,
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
        onCollapse: () -> Unit,
        onStopService: () -> Unit,
        onSettleCollapsed: suspend () -> Unit,
        onStartExpanded: suspend () -> Unit
    ) {
        val pillColor by pillColor.collectAsState()
        val islandState by stateManager.state.collectAsState()
        val targetExpanded by isExpanded.collectAsState()
        val showActions by showExpandedActions.collectAsState()
        val currentSettings by settings.collectAsState()
        val timerSnapshot by TimerActivityProvider.snapshot.collectAsState()

        if (islandState is IslandState.Hidden) return

        val activeActivity = when (val s = islandState) {
            is IslandState.Compact -> s.activity
            is IslandState.Expanded -> s.activity
            else -> null
        }

        val compactWidthDp = currentSettings.widthDp
        val compactHeightDp = currentSettings.heightDp
        val compactCornerDp = currentSettings.cornerRadiusDp.coerceAtMost(compactHeightDp / 2f)

        val compactGeo = IslandGeometry(compactWidthDp, compactHeightDp, compactCornerDp)
        val expandedGeo = IslandGeometry(
            EXPANDED_WIDTH_DP.toFloat(),
            EXPANDED_HEIGHT_DP.toFloat(),
            EXPANDED_CORNER_DP.toFloat()
        )
        val reducedMotion by rememberSystemReducedMotion()
        val morphProgress = rememberIslandMorphProgress(
            targetExpanded = targetExpanded,
            motionConfig = currentSettings.motionConfig(reducedMotion = reducedMotion)
        )
        val currentGeo = interpolateIslandGeometry(compactGeo, expandedGeo, morphProgress.value)

        LaunchedEffect(targetExpanded) {
            if (targetExpanded) {
                onStartExpanded()
            } else {
                snapshotFlow { morphProgress.value to morphProgress.isRunning }
                    .first { (v, running) -> v == 0f && !running }
                onSettleCollapsed()
            }
        }

        val isBlack = pillColor == PillColor.BLACK
        val isIdle = islandState is IslandState.Idle
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter
        ) {
            MorphixIslandPill(
                width = currentGeo.widthAsDp(),
                height = currentGeo.heightAsDp(),
                cornerRadius = currentGeo.cornerAsDp(),
                morphProgress = morphProgress.value,
                isWhitePill = !isBlack,
                hapticsEnabled = currentSettings.hapticsEnabled,
                title = activeActivity?.title ?: "Morphix",
                subtitle = if (isIdle) "Idle · Tap to wake" else activeActivity?.subtitle.orEmpty(),
                compactBadge = activeActivity?.compactBadge,
                accentColor = accentColorFor(activeActivity),
                activeCategory = activeActivity?.category,
                isTimerPaused = timerSnapshot.isPaused,
                isTimerFinished = timerSnapshot.isFinished,
                showActions = showActions,
                onTap = onTap,
                onLongPress = onLongPress,
                onSwipe = onSwipe,
                onOpenApp = onOpenApp,
                onCollapse = onCollapse,
                onStop = onStopService,
                onTimerPauseResume = {
                    if (timerSnapshot.isPaused) TimerActivityProvider.resume() else TimerActivityProvider.pause()
                },
                onTimerCancel = { TimerActivityProvider.cancel() }
            )
        }
    }

    private fun accentColorFor(activity: IslandActivity?): Color {
        if (activity == null) return MorphixColors.Accent
        return when (activity.category) {
            ActivityCategory.BATTERY -> {
                if (activity.title.startsWith("Low")) MorphixColors.Negative else MorphixColors.Positive
            }
            ActivityCategory.TIMER -> MorphixColors.Warning
            else -> MorphixColors.Accent
        }
    }
}

/**
 * Shared island composable used by both the real WindowManager overlay and in-app previews.
 * Content fade and scale are driven directly by [morphProgress] so they stay synchronized with the shape.
 */
@Composable
fun MorphixIslandPill(
    width: Dp,
    height: Dp,
    cornerRadius: Dp,
    morphProgress: Float,
    isWhitePill: Boolean,
    hapticsEnabled: Boolean = true,
    title: String = "Morphix",
    subtitle: String = "Island active · Tap to collapse",
    compactBadge: String? = null,
    accentColor: Color = MorphixColors.Accent,
    activeCategory: ActivityCategory? = null,
    isTimerPaused: Boolean = false,
    isTimerFinished: Boolean = false,
    showActions: Boolean = false,
    onTap: () -> Unit = {},
    onLongPress: () -> Unit = {},
    onSwipe: (totalDxPx: Float, totalDyPx: Float, thresholdPx: Float) -> Unit = { _, _, _ -> },
    onOpenApp: () -> Unit = {},
    onCollapse: () -> Unit = {},
    onStop: () -> Unit = {},
    onTimerPauseResume: () -> Unit = {},
    onTimerCancel: () -> Unit = {}
) {
    val containerColor = if (isWhitePill) Color.White else Color.Black
    val contentColor = if (isWhitePill) Color(0xFF111113) else MorphixColors.TextPrimary
    val secondaryColor = if (isWhitePill) Color(0xFF52525B) else MorphixColors.TextSecondary
    val borderColor = if (isWhitePill) Color(0xFFD4D4D8) else MorphixColors.SurfaceBorder
    val actionSurfaceColor = if (isWhitePill) Color(0xFFE4E4E7) else MorphixColors.SurfaceElevated
    val choreography = calculateContentChoreography(morphProgress)

    val density = LocalDensity.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val maxDragPx = with(density) { 14.dp.toPx() }
    val swipeThresholdPx = with(density) { IslandGestureRules.DEFAULT_THRESHOLD_DP.dp.toPx() }
    val dragOffsetX = remember { Animatable(0f) }
    var totalDx by remember { mutableFloatStateOf(0f) }
    var totalDy by remember { mutableFloatStateOf(0f) }

    val allowHorizontalDrag = morphProgress > 0.15f
    val shape = RoundedCornerShape(cornerRadius)
    Surface(
        modifier = Modifier
            .width(width)
            .height(height)
            .graphicsLayer {
                if (allowHorizontalDrag) {
                    translationX = dragOffsetX.value
                }
            }
            .clip(shape)
            .pointerInput(onTap, onLongPress, hapticsEnabled) {
                detectTapGestures(
                    onTap = {
                        IslandHaptics.perform(view, hapticsEnabled, IslandHapticEvent.TAP)
                        onTap()
                    },
                    onLongPress = {
                        IslandHaptics.perform(view, hapticsEnabled, IslandHapticEvent.LONG_PRESS)
                        onLongPress()
                    }
                )
            }
            .pointerInput(onSwipe, maxDragPx, swipeThresholdPx, allowHorizontalDrag) {
                detectDragGestures(
                    onDragStart = {
                        totalDx = 0f
                        totalDy = 0f
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        totalDx += dragAmount.x
                        totalDy += dragAmount.y
                        if (allowHorizontalDrag) {
                            scope.launch {
                                dragOffsetX.snapTo((totalDx * 0.18f).coerceIn(-maxDragPx, maxDragPx))
                            }
                        }
                    },
                    onDragEnd = {
                        val finalDx = totalDx
                        val finalDy = totalDy
                        onSwipe(finalDx, finalDy, swipeThresholdPx)
                        scope.launch {
                            dragOffsetX.animateTo(0f, spring(stiffness = Spring.StiffnessMedium))
                        }
                    },
                    onDragCancel = {
                        scope.launch {
                            dragOffsetX.animateTo(0f, spring(stiffness = Spring.StiffnessMedium))
                        }
                    }
                )
            },
        shape = shape,
        color = containerColor,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clipToBounds()
        ) {
            if (choreography.compactAlpha > 0.01f) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 12.dp)
                        .graphicsLayer {
                            alpha = choreography.compactAlpha
                            scaleX = choreography.compactScale
                            scaleY = choreography.compactScale
                        },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(accentColor)
                    )
                    if (!compactBadge.isNullOrBlank()) {
                        Text(
                            text = compactBadge,
                            style = MaterialTheme.typography.labelSmall,
                            color = contentColor,
                            maxLines = 1,
                            overflow = TextOverflow.Clip
                        )
                    }
                }
            }

            if (choreography.expandedAlpha > 0.01f) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 20.dp, vertical = 16.dp)
                        .graphicsLayer {
                            alpha = choreography.expandedAlpha
                            scaleX = choreography.expandedScale
                            scaleY = choreography.expandedScale
                        },
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(accentColor)
                        )
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleLarge,
                            color = contentColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (showActions) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                IslandActionChip(
                                    label = "Open App",
                                    backgroundColor = actionSurfaceColor,
                                    contentColor = contentColor,
                                    onClick = onOpenApp,
                                    modifier = Modifier.weight(1f)
                                )
                                IslandActionChip(
                                    label = "Collapse",
                                    backgroundColor = actionSurfaceColor,
                                    contentColor = contentColor,
                                    onClick = onCollapse,
                                    modifier = Modifier.weight(1f)
                                )
                                IslandActionChip(
                                    label = "Stop",
                                    backgroundColor = MorphixColors.Negative.copy(alpha = 0.2f),
                                    contentColor = MorphixColors.Negative,
                                    onClick = onStop,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        } else if (activeCategory == ActivityCategory.TIMER) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                if (!isTimerFinished) {
                                    IslandActionChip(
                                        label = if (isTimerPaused) "Resume" else "Pause",
                                        backgroundColor = actionSurfaceColor,
                                        contentColor = contentColor,
                                        onClick = onTimerPauseResume,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                IslandActionChip(
                                    label = if (isTimerFinished) "Dismiss" else "Cancel",
                                    backgroundColor = MorphixColors.Negative.copy(alpha = 0.2f),
                                    contentColor = MorphixColors.Negative,
                                    onClick = onTimerCancel,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        } else {
                            Text(
                                text = "Beyond the Notch",
                                style = MaterialTheme.typography.bodyMedium,
                                color = contentColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = secondaryColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun IslandActionChip(
    label: String,
    backgroundColor: Color,
    contentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .height(32.dp)
            .clip(RoundedCornerShape(10.dp))
            .pointerInput(onClick) {
                detectTapGestures(onTap = { onClick() })
            },
        shape = RoundedCornerShape(10.dp),
        color = backgroundColor
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
