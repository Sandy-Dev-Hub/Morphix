package com.morphix.app.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.morphix.app.providers.AppInfoResolver
import com.morphix.app.ui.theme.AppPalette
import com.morphix.app.ui.theme.AppText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal data class FilterApp(val packageName: String, val label: String, val icon: Bitmap?)

/** Reads installed apps for the notification filter. Nothing leaves the device. */
internal object AppCatalog {

    /** Listed up front when installed, so the filter is useful before any alert arrives. */
    private val commonApps = listOf(
        "com.whatsapp",
        "org.telegram.messenger",
        "com.snapchat.android",
        "com.openai.chatgpt",
        "com.google.android.gm",
        "com.google.android.apps.maps"
    )

    private const val MAX_WITH_SEEN = 8

    /**
     * Packages to list: common apps, then the user's [chosen] ones, then apps that recently posted
     * ([seen]) while there is room.
     */
    fun selectPackages(
        chosen: Set<String>,
        seen: List<String>,
        isInstalled: (String) -> Boolean
    ): List<String> {
        val base = (commonApps + chosen.sorted()).distinct().filter(isInstalled)
        val extra = seen.filter { it !in base && isInstalled(it) }
            .take((MAX_WITH_SEEN - base.size).coerceAtLeast(0))
        return base + extra
    }

    suspend fun filterList(context: Context, chosen: Set<String>, seen: List<String>): List<FilterApp> =
        withContext(Dispatchers.IO) {
            selectPackages(chosen, seen) { isInstalled(context, it) }.map { load(context, it) }
        }

    suspend fun launchableApps(context: Context): List<FilterApp> = withContext(Dispatchers.IO) {
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        context.packageManager.queryIntentActivities(launcher, 0)
            .map { it.activityInfo.packageName }
            .distinct()
            .filter { it != context.packageName }
            .map { load(context, it) }
            .sortedBy { it.label.lowercase() }
    }

    private fun isInstalled(context: Context, packageName: String): Boolean =
        runCatching { context.packageManager.getApplicationInfo(packageName, 0).enabled }.getOrDefault(false)

    private fun load(context: Context, packageName: String) = FilterApp(
        packageName = packageName,
        label = AppInfoResolver.label(context, packageName),
        icon = AppInfoResolver.icon(context, packageName)
    )
}

@Composable
internal fun FilterAppRow(app: FilterApp, modifier: Modifier = Modifier, trailing: @Composable () -> Unit) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 55.dp)
            .padding(start = 16.dp, end = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(modifier = Modifier.size(37.dp)) {
            app.icon?.let { icon ->
                Image(
                    bitmap = remember(icon) { icon.asImageBitmap() },
                    contentDescription = null,
                    modifier = Modifier
                        .size(37.dp)
                        .clip(RoundedCornerShape(8.dp))
                )
            }
        }
        Text(
            text = app.label,
            style = AppText.CardTitle,
            color = AppPalette.Cream,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .padding(horizontal = 14.dp)
                .weight(1f)
        )
        trailing()
    }
}
