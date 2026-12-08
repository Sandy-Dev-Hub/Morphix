package com.morphix.app.overlay

import android.content.ComponentCallbacks
import android.content.Context
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.os.Build
import android.util.Log
import android.view.Gravity
import android.view.WindowInsets
import android.view.WindowManager
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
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

    fun springSpecFor(preset: AnimationPreset) = when (preset) {
        AnimationPreset.SNAPPY -> spring<Dp>(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMedium
        )
        AnimationPreset.BALANCED -> spring<Dp>(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        )
        AnimationPreset.GENTLE -> spring<Dp>(
            dampingRatio = Spring.DampingRatioLowBouncy,
            stiffness = Spring.StiffnessLow
        )
    }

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

    private val _cutoutInfo = MutableStateFlow<CutoutInfo?>(null)
    val cutoutInfo: StateFlow<CutoutInfo?> = _cutoutInfo.asStateFlow()

    private val _pillColor = MutableStateFlow(PillColor.BLACK)
    val pillColor: StateFlow<PillColor> = _pillColor.asStateFlow()

    private val _tapCount = MutableStateFlow(0)
    val tapCount: StateFlow<Int> = _tapCount.asStateFlow()

    private val _lastTapTime = MutableStateFlow<String?>(null)
    val lastTapTime: StateFlow<String?> = _lastTapTime.asStateFlow()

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
        isWindowExpanded = false
        stateManager.show()
        stateManager.presentActivity(defaultActivity)

        val view = ComposeView(appContext).apply {
            owner.attachTo(this)
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                MorphixTheme {
                    ComposeIslandContent(
                        onTap = { onIslandTap(appContext) },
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
            stateManager.collapse()
        }
        _isExpanded.value = nextExpanded
        return nextExpanded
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
            _isShowing.value = false
            stateManager.hide()
            Log.d(TAG, "Compose overlay removed")
        }
    }

    @Composable
    private fun ComposeIslandContent(
        onTap: () -> Unit,
        onRequestWindowExpanded: (Boolean) -> Unit
    ) {
        val pillColor by pillColor.collectAsState()
        val islandState by stateManager.state.collectAsState()
        val targetExpanded by isExpanded.collectAsState()
        val currentSettings by settings.collectAsState()

        if (islandState is IslandState.Hidden) return

        val compactWidthDp = currentSettings.widthDp
        val compactHeightDp = currentSettings.heightDp
        val compactCornerDp = currentSettings.cornerRadiusDp.coerceAtMost(compactHeightDp / 2f)

        val springSpec = springSpecFor(currentSettings.animationPreset)

        val animatedWidth by animateDpAsState(
            targetValue = if (targetExpanded) EXPANDED_WIDTH_DP.dp else compactWidthDp.dp,
            animationSpec = springSpec,
            label = "islandWidth"
        )
        val animatedHeight by animateDpAsState(
            targetValue = if (targetExpanded) EXPANDED_HEIGHT_DP.dp else compactHeightDp.dp,
            animationSpec = springSpec,
            label = "islandHeight"
        )
        val animatedCorner by animateDpAsState(
            targetValue = if (targetExpanded) EXPANDED_CORNER_DP.dp else compactCornerDp.dp,
            animationSpec = springSpec,
            label = "islandCorner"
        )

        // Shrink the WindowManager window only AFTER the collapse animation settles and frames commit.
        // If the user taps again during collapse, this effect cancels and keeps the window large.
        LaunchedEffect(targetExpanded, compactWidthDp, compactHeightDp) {
            if (targetExpanded) {
                onRequestWindowExpanded(true)
            } else {
                snapshotFlow { animatedWidth to animatedHeight }
                    .first { (w, h) ->
                        w == compactWidthDp.dp && h == compactHeightDp.dp
                    }
                withFrameNanos { }
                delay(32)
                onRequestWindowExpanded(false)
            }
        }

        val isBlack = pillColor == PillColor.BLACK
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.TopCenter
        ) {
            MorphixIslandPill(
                width = animatedWidth,
                height = animatedHeight,
                cornerRadius = animatedCorner,
                isWhitePill = !isBlack,
                expanded = targetExpanded,
                title = defaultActivity.title,
                subtitle = defaultActivity.subtitle.orEmpty(),
                onTap = onTap
            )
        }
    }
}

/**
 * Shared island composable used by both the real WindowManager overlay and the Dashboard live preview.
 */
@Composable
fun MorphixIslandPill(
    width: Dp,
    height: Dp,
    cornerRadius: Dp,
    isWhitePill: Boolean,
    expanded: Boolean,
    title: String = "Morphix",
    subtitle: String = "Island active · Tap to collapse",
    onTap: () -> Unit = {}
) {
    val containerColor = if (isWhitePill) Color.White else Color.Black
    val contentColor = if (isWhitePill) Color(0xFF111113) else MorphixColors.TextPrimary
    val secondaryColor = if (isWhitePill) Color(0xFF52525B) else MorphixColors.TextSecondary
    val borderColor = if (isWhitePill) Color(0xFFD4D4D8) else MorphixColors.SurfaceBorder

    val shape = RoundedCornerShape(cornerRadius)
    Surface(
        modifier = Modifier
            .width(width)
            .height(height)
            .clip(shape)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onTap
            ),
        shape = shape,
        color = containerColor,
        border = BorderStroke(1.dp, borderColor)
    ) {
        AnimatedContent(
            targetState = expanded,
            transitionSpec = {
                fadeIn(animationSpec = tween(160)) togetherWith
                    fadeOut(animationSpec = tween(100))
            },
            label = "islandContent"
        ) { isExpandedState ->
            if (isExpandedState) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 20.dp, vertical = 16.dp),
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
                            color = contentColor
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Beyond the Notch",
                            style = MaterialTheme.typography.bodyMedium,
                            color = contentColor
                        )
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = secondaryColor
                        )
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 12.dp),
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
        }
    }
}
