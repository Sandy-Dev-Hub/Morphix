package com.morphix.app.overlay

import android.content.Context
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Step 0 prototype: draws a single pill over the top-center camera area
 * using TYPE_APPLICATION_OVERLAY and logs every tap.
 */
object OverlayPrototypeManager {
    private const val TAG = "MorphixStep0"

    enum class PillColor { BLACK, WHITE }

    private var pillView: View? = null

    private val _isShowing = MutableStateFlow(false)
    val isShowing: StateFlow<Boolean> = _isShowing.asStateFlow()

    private val _pillColor = MutableStateFlow(PillColor.BLACK)
    val pillColor: StateFlow<PillColor> = _pillColor.asStateFlow()

    private val _tapCount = MutableStateFlow(0)
    val tapCount: StateFlow<Int> = _tapCount.asStateFlow()

    private val _lastTapTime = MutableStateFlow<String?>(null)
    val lastTapTime: StateFlow<String?> = _lastTapTime.asStateFlow()

    fun hasOverlayPermission(context: Context): Boolean =
        Settings.canDrawOverlays(context)

    fun show(context: Context): Boolean {
        if (!hasOverlayPermission(context)) {
            Log.w(TAG, "Cannot show overlay: SYSTEM_ALERT_WINDOW not granted")
            return false
        }
        if (pillView != null) {
            Log.d(TAG, "Overlay pill already visible")
            return true
        }

        val appContext = context.applicationContext
        val windowManager = appContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val density = appContext.resources.displayMetrics.density

        val pillWidthPx = (126 * density).toInt()
        val pillHeightPx = (34 * density).toInt()
        val topOffsetPx = (8 * density).toInt()

        val view = View(appContext).apply {
            background = createPillDrawable(pillHeightPx, _pillColor.value)
            contentDescription = "Morphix prototype pill"
            setOnClickListener {
                val newCount = _tapCount.value + 1
                val timestamp = SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(Date())
                _tapCount.value = newCount
                _lastTapTime.value = timestamp
                Log.d(TAG, "Pill tapped! count=$newCount at $timestamp")
            }
        }

        val params = WindowManager.LayoutParams(
            pillWidthPx,
            pillHeightPx,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            x = 0
            y = topOffsetPx
            layoutInDisplayCutoutMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            } else {
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }

        windowManager.addView(view, params)
        pillView = view
        _isShowing.value = true
        Log.d(TAG, "Overlay pill shown (w=$pillWidthPx, h=$pillHeightPx, y=$topOffsetPx)")
        return true
    }

    fun setPillColor(color: PillColor) {
        _pillColor.value = color
        pillView?.let { view ->
            val heightPx = view.height.takeIf { it > 0 }
                ?: (34 * view.resources.displayMetrics.density).toInt()
            view.background = createPillDrawable(heightPx, color)
        }
    }

    private fun createPillDrawable(heightPx: Int, color: PillColor): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(if (color == PillColor.BLACK) Color.BLACK else Color.WHITE)
            cornerRadius = heightPx / 2f
        }

    fun remove(context: Context) {
        val view = pillView ?: return
        val windowManager =
            context.applicationContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        try {
            windowManager.removeViewImmediate(view)
        } catch (e: IllegalArgumentException) {
            Log.w(TAG, "Overlay pill already removed", e)
        } finally {
            pillView = null
            _isShowing.value = false
            Log.d(TAG, "Overlay pill removed")
        }
    }
}
