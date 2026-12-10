package com.morphix.app.overlay

import android.content.ComponentCallbacks
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.os.Build
import android.util.Log
import android.view.Gravity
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
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.morphix.app.MainActivity
import com.morphix.app.island.ActivityCategory
import com.morphix.app.island.IslandActivity
import com.morphix.app.island.IslandState
import com.morphix.app.island.IslandStateManager
import com.morphix.app.permissions.OverlayPermissionHelper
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
 * Manages the Compose-based WindowManager overlay window.
 * Enlarges the window before expanding and shrinks it only after collapsing finishes,
 * keeping surrounding screen touches unblocked.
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

    private val _settings = MutableStateFlow(IslandSettings.DEFAULT)
    val settings: StateFlow<IslandSettings> = _settings.asStateFlow()

    private val defaultActivity = IslandActivity(
        id = "morphix-idle",
        category = ActivityCategory.ASSISTANT,
        title = "Morphix",
        subtitle = "Island active · Tap to collapse"
    )

    private var composeView: ComposeView? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var lifecycleOwner: OverlayLifecycleOwner? = null
    private var configCallbacks: ComponentCallbacks? = null
    private var isWindowExpanded = false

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
        if (composeView != null) {
            Log.d(TAG, "Compose overlay already visible")
            return true
        }

        val appContext = context.applicationContext
        val windowManager = appContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val density = appContext.resources.displayMetrics.density

        val currentSettings = _settings.value
        val widthPx = (currentSettings.widthDp * density).toInt()
        val heightPx = (currentSettings.heightDp * density).toInt()
        val position = computePositionAndUpdateCutout(appContext, widthPx, heightPx)

        val owner = OverlayLifecycleOwner().apply {
            onCreate()
            onStart()
            onResume()
        }

        _isExpanded.value = false
        _showExpandedActions.value = false
        isWindowExpanded = false
        _activities.value = listOf(defaultActivity)
        _activeIndex.value = 0
        stateManager.show()
        stateManager.presentActivity(defaultActivity)

        val view = ComposeView(appContext).apply {
            owner.attachTo(this)
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                MorphixTheme {
                    ComposeIslandContent(
                        onTap = { onIslandTap(appContext) },
                        onLongPress = { onIslandLongPress(appContext) },
                        onSwipe = { dx, dy, thresholdPx ->
                            onIslandSwipe(appContext, dx, dy, thresholdPx)
                        },
                        onOpenApp = { openMainApp(appContext) },
                        onCollapse = { collapseFromAction(appContext) },
                        onStopService = { MorphixOverlayService.stop(appContext) },
                        onRequestWindowExpanded = { expanded ->
                            updateWindowSize(appContext, expanded)
                        }
                    )
                }
            }
        }

        val params = WindowManager.LayoutParams(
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

        try {
            windowManager.addView(view, params)
            lifecycleOwner = owner
            composeView = view
            layoutParams = params
            registerConfigCallback(appContext)
            _isShowing.value = true
            Log.d(
                TAG,
                "Compose overlay shown (w=$widthPx, h=$heightPx, x=${position.xPx}, y=${position.yPx}, cutout=${_cutoutInfo.value?.type})"
            )
            return true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to add overlay window", e)
            runCatching {
                owner.onPause()
                owner.onStop()
                owner.onDestroy()
            }
            _isShowing.value = false
            stateManager.hide()
            return false
        }
    }

    fun setPillColor(color: PillColor) {
        _pillColor.value = color
    }

    fun applySettings(context: Context, newSettings: IslandSettings) {
        val safe = newSettings.clamped()
        _settings.value = safe
        _pillColor.value = if (safe.isWhitePill) PillColor.WHITE else PillColor.BLACK

        val view = composeView ?: return
        val params = layoutParams ?: return
        if (!view.isAttachedToWindow) return

        val appContext = context.applicationContext
        val windowManager = appContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val density = appContext.resources.displayMetrics.density

        val targetW = if (isWindowExpanded) {
            (EXPANDED_WINDOW_WIDTH_DP * density).toInt()
        } else {
            (safe.widthDp * density).toInt()
        }
        val targetH = if (isWindowExpanded) {
            (EXPANDED_WINDOW_HEIGHT_DP * density).toInt()
        } else {
            (safe.heightDp * density).toInt()
        }
        val position = computePositionAndUpdateCutout(appContext, targetW, targetH)
        params.width = targetW
        params.height = targetH
        params.x = position.xPx
        params.y = position.yPx

        try {
            windowManager.updateViewLayout(view, params)
        } catch (e: Exception) {
            Log.w(TAG, "Skipped live settings update", e)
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

        val nextExpanded = !_isExpanded.value
        if (nextExpanded) {
            // Enlarge the window BEFORE starting the expand spring animation.
            updateWindowSize(appContext, expanded = true)
        }
        toggleExpanded()
        Log.d(TAG, "Compose island tapped! count=$newCount expanded=$nextExpanded at $timestamp")
    }

    private fun onIslandLongPress(appContext: Context) {
        updateWindowSize(appContext, expanded = true)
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
                    if (appContext != null) updateWindowSize(appContext, expanded = true)
                    toggleExpanded()
                }
                _lastSwipeAction.value = "Expand"
            }
            IslandSwipeOutcome.Collapse -> {
                if (_isExpanded.value) {
                    _showExpandedActions.value = false
                    toggleExpanded()
                }
                _lastSwipeAction.value = "Collapse"
            }
            IslandSwipeOutcome.Dismiss -> {
                _showExpandedActions.value = false
                _isExpanded.value = false
                stateManager.clearActivity()
                _lastSwipeAction.value = "Dismiss"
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

    private fun updateWindowSize(context: Context, expanded: Boolean) {
        if (isWindowExpanded == expanded) return
        val view = composeView ?: return
        val params = layoutParams ?: return
        if (!view.isAttachedToWindow) return

        val appContext = context.applicationContext
        val windowManager = appContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val density = appContext.resources.displayMetrics.density

        val currentSettings = _settings.value
        val windowWidthPx = ((if (expanded) EXPANDED_WINDOW_WIDTH_DP.toFloat() else currentSettings.widthDp) * density).toInt()
        val windowHeightPx = ((if (expanded) EXPANDED_WINDOW_HEIGHT_DP.toFloat() else currentSettings.heightDp) * density).toInt()
        val position = computePositionAndUpdateCutout(appContext, windowWidthPx, windowHeightPx)

        params.width = windowWidthPx
        params.height = windowHeightPx
        params.x = position.xPx
        params.y = position.yPx

        try {
            windowManager.updateViewLayout(view, params)
            isWindowExpanded = expanded
        } catch (e: Exception) {
            Log.w(TAG, "Skipped window resize", e)
        }
    }

    private fun refreshPositionForCurrentBounds(context: Context) {
        val view = composeView ?: return
        val params = layoutParams ?: return
        if (!view.isAttachedToWindow) return

        val appContext = context.applicationContext
        val windowManager = appContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val position = computePositionAndUpdateCutout(appContext, params.width, params.height)
        params.x = position.xPx
        params.y = position.yPx

        try {
            windowManager.updateViewLayout(view, params)
            Log.d(TAG, "Updated overlay position for config change: x=${position.xPx}, y=${position.yPx}, cutout=${_cutoutInfo.value?.type}")
        } catch (e: IllegalArgumentException) {
            Log.w(TAG, "Skipped config position refresh: view not attached", e)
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
        val view = composeView
        val owner = lifecycleOwner
        if (view == null && owner == null) {
            _isExpanded.value = false
            isWindowExpanded = false
            stateManager.hide()
            return
        }

        val appContext = context.applicationContext
        unregisterConfigCallback(appContext)
        val windowManager =
            appContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager

        try {
            owner?.apply {
                onPause()
                onStop()
                onDestroy()
            }
            if (view != null) {
                windowManager.removeViewImmediate(view)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Compose overlay cleanup warning", e)
        } finally {
            composeView = null
            layoutParams = null
            lifecycleOwner = null
            isWindowExpanded = false
            _isExpanded.value = false
            _showExpandedActions.value = false
            _isShowing.value = false
            stateManager.hide()
            Log.d(TAG, "Compose overlay removed")
        }
    }

    @Composable
    private fun ComposeIslandContent(
        onTap: () -> Unit,
        onLongPress: () -> Unit,
        onSwipe: (Float, Float, Float) -> Unit,
        onOpenApp: () -> Unit,
        onCollapse: () -> Unit,
        onStopService: () -> Unit,
        onRequestWindowExpanded: (Boolean) -> Unit
    ) {
        val pillColor by pillColor.collectAsState()
        val islandState by stateManager.state.collectAsState()
        val targetExpanded by isExpanded.collectAsState()
        val showActions by showExpandedActions.collectAsState()
        val currentSettings by settings.collectAsState()
        val activities by _activities.collectAsState()
        val activeIndex by _activeIndex.collectAsState()
        val activeActivity = activities.getOrNull(activeIndex) ?: defaultActivity

        if (islandState is IslandState.Hidden) return

        val compactWidthDp = currentSettings.widthDp
        val compactHeightDp = currentSettings.heightDp
        val compactCornerDp = currentSettings.cornerRadiusDp.coerceAtMost(compactHeightDp / 2f)

        val compactGeo = IslandGeometry(compactWidthDp, compactHeightDp, compactCornerDp)
        val expandedGeo = IslandGeometry(
            EXPANDED_WIDTH_DP.toFloat(),
            EXPANDED_HEIGHT_DP.toFloat(),
            EXPANDED_CORNER_DP.toFloat()
        )
        val morphProgress = rememberIslandMorphProgress(
            targetExpanded = targetExpanded,
            motionConfig = currentSettings.motionConfig()
        )
        val currentGeo = interpolateIslandGeometry(compactGeo, expandedGeo, morphProgress.value)

        // Shrink the WindowManager window only AFTER the collapse morph settles and frames commit.
        // If the user taps again during collapse, this effect cancels and keeps the window large.
        LaunchedEffect(targetExpanded, compactWidthDp, compactHeightDp) {
            if (targetExpanded) {
                onRequestWindowExpanded(true)
            } else {
                snapshotFlow { morphProgress.value to morphProgress.isRunning }
                    .first { (v, running) -> v == 0f && !running }
                withFrameNanos { }
                delay(32)
                onRequestWindowExpanded(false)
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
                title = if (isIdle) "Morphix" else activeActivity.title,
                subtitle = if (isIdle) "Dismissed · Tap to wake" else activeActivity.subtitle.orEmpty(),
                showActions = showActions,
                onTap = onTap,
                onLongPress = onLongPress,
                onSwipe = onSwipe,
                onOpenApp = onOpenApp,
                onCollapse = onCollapse,
                onStop = onStopService
            )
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
    title: String = "Morphix",
    subtitle: String = "Island active · Tap to collapse",
    showActions: Boolean = false,
    onTap: () -> Unit = {},
    onLongPress: () -> Unit = {},
    onSwipe: (totalDxPx: Float, totalDyPx: Float, thresholdPx: Float) -> Unit = { _, _, _ -> },
    onOpenApp: () -> Unit = {},
    onCollapse: () -> Unit = {},
    onStop: () -> Unit = {}
) {
    val containerColor = if (isWhitePill) Color.White else Color.Black
    val contentColor = if (isWhitePill) Color(0xFF111113) else MorphixColors.TextPrimary
    val secondaryColor = if (isWhitePill) Color(0xFF52525B) else MorphixColors.TextSecondary
    val borderColor = if (isWhitePill) Color(0xFFD4D4D8) else MorphixColors.SurfaceBorder
    val actionSurfaceColor = if (isWhitePill) Color(0xFFE4E4E7) else MorphixColors.SurfaceElevated
    val choreography = calculateContentChoreography(morphProgress)

    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val maxDragPx = with(density) { 16.dp.toPx() }
    val swipeThresholdPx = with(density) { IslandGestureRules.DEFAULT_THRESHOLD_DP.dp.toPx() }
    val dragOffsetX = remember { Animatable(0f) }
    val dragOffsetY = remember { Animatable(0f) }
    var totalDx by remember { mutableFloatStateOf(0f) }
    var totalDy by remember { mutableFloatStateOf(0f) }

    val shape = RoundedCornerShape(cornerRadius)
    Surface(
        modifier = Modifier
            .width(width)
            .height(height)
            .graphicsLayer {
                translationX = dragOffsetX.value
                translationY = dragOffsetY.value
            }
            .clip(shape)
            .pointerInput(onTap, onLongPress) {
                detectTapGestures(
                    onTap = { onTap() },
                    onLongPress = { onLongPress() }
                )
            }
            .pointerInput(onSwipe, maxDragPx, swipeThresholdPx) {
                detectDragGestures(
                    onDragStart = {
                        totalDx = 0f
                        totalDy = 0f
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        totalDx += dragAmount.x
                        totalDy += dragAmount.y
                        scope.launch {
                            dragOffsetX.snapTo((totalDx * 0.25f).coerceIn(-maxDragPx, maxDragPx))
                            dragOffsetY.snapTo((totalDy * 0.25f).coerceIn(-maxDragPx, maxDragPx))
                        }
                    },
                    onDragEnd = {
                        val finalDx = totalDx
                        val finalDy = totalDy
                        onSwipe(finalDx, finalDy, swipeThresholdPx)
                        scope.launch {
                            dragOffsetX.animateTo(0f, spring(stiffness = Spring.StiffnessMedium))
                        }
                        scope.launch {
                            dragOffsetY.animateTo(0f, spring(stiffness = Spring.StiffnessMedium))
                        }
                    },
                    onDragCancel = {
                        scope.launch {
                            dragOffsetX.animateTo(0f, spring(stiffness = Spring.StiffnessMedium))
                        }
                        scope.launch {
                            dragOffsetY.animateTo(0f, spring(stiffness = Spring.StiffnessMedium))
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
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 12.dp)
                        .graphicsLayer {
                            alpha = choreography.compactAlpha
                            scaleX = choreography.compactScale
                            scaleY = choreography.compactScale
                        },
                    contentAlignment = Alignment.CenterStart
                ) {
                    Box(
                        modifier = Modifier
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(MorphixColors.Accent)
                    )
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
                                .background(MorphixColors.Accent)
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
