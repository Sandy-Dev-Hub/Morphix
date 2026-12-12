package com.morphix.app.providers

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas

/** Resolves the label and icon of the app behind a notification. */
internal object AppInfoResolver {
    private const val ICON_PX = 96

    fun label(context: Context, packageName: String): String = runCatching {
        val pm = context.packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString()
    }.getOrElse { packageName.substringAfterLast('.') }

    fun icon(context: Context, packageName: String): Bitmap? = runCatching {
        val drawable = context.packageManager.getApplicationIcon(packageName)
        val bitmap = Bitmap.createBitmap(ICON_PX, ICON_PX, Bitmap.Config.ARGB_8888)
        drawable.setBounds(0, 0, ICON_PX, ICON_PX)
        drawable.draw(Canvas(bitmap))
        bitmap
    }.getOrNull()
}
