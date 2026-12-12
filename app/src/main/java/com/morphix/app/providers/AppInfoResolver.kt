package com.morphix.app.providers

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.util.LruCache

/** Resolves and caches the label and icon of the app behind a notification. */
internal object AppInfoResolver {
    private const val ICON_PX = 96
    private const val MAX_CACHED_LABELS = 32
    private const val MAX_CACHED_ICONS = 24

    private val labelCache = LruCache<String, String>(MAX_CACHED_LABELS)
    private val iconCache = LruCache<String, Bitmap>(MAX_CACHED_ICONS)

    fun label(context: Context, packageName: String): String {
        if (packageName.isBlank()) return ""
        labelCache.get(packageName)?.let { return it }
        val resolved = runCatching {
            val pm = context.packageManager
            pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString()
        }.getOrElse { packageName.substringAfterLast('.') }
        labelCache.put(packageName, resolved)
        return resolved
    }

    fun icon(context: Context, packageName: String): Bitmap? {
        if (packageName.isBlank()) return null
        iconCache.get(packageName)?.let { return it }
        val resolved = runCatching {
            val drawable = context.packageManager.getApplicationIcon(packageName)
            val bitmap = Bitmap.createBitmap(ICON_PX, ICON_PX, Bitmap.Config.ARGB_8888)
            drawable.setBounds(0, 0, ICON_PX, ICON_PX)
            drawable.draw(Canvas(bitmap))
            bitmap
        }.getOrNull()
        if (resolved != null) {
            iconCache.put(packageName, resolved)
        }
        return resolved
    }
}
