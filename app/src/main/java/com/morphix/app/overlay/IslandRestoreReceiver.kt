package com.morphix.app.overlay

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.morphix.app.permissions.OverlayPermissionHelper
import com.morphix.app.settings.IslandSettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Updating the app stops its service. Brings the island back afterwards if the user had it on.
 */
class IslandRestoreReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val appContext = context.applicationContext
        val pending = goAsync()
        CoroutineScope(Dispatchers.Main).launch {
            try {
                val settings = IslandSettingsRepository(appContext).settings.first()
                if (settings.isIslandEnabled && OverlayPermissionHelper.isGranted(appContext)) {
                    MorphixOverlayService.start(appContext)
                }
            } finally {
                pending.finish()
            }
        }
    }
}
