package com.morphix.app.permissions

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

/**
 * Helper for checking and requesting Android's SYSTEM_ALERT_WINDOW ("Display over other apps") permission.
 */
object OverlayPermissionHelper {

    fun isGranted(context: Context): Boolean =
        Settings.canDrawOverlays(context)

    fun createSettingsIntent(context: Context): Intent {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}")
        )
        if (context !is Activity) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return intent
    }

    fun openSettings(context: Context): Boolean {
        val intent = createSettingsIntent(context)
        return runCatching {
            context.startActivity(intent)
        }.recoverCatching {
            val fallback = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION).apply {
                if (context !is Activity) {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            context.startActivity(fallback)
        }.isSuccess
    }
}

/**
 * Observes [OverlayPermissionHelper.isGranted] and refreshes whenever the host lifecycle resumes.
 */
@Composable
fun rememberOverlayPermissionState(): State<Boolean> {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val grantedState = remember(context) {
        mutableStateOf(OverlayPermissionHelper.isGranted(context))
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                grantedState.value = OverlayPermissionHelper.isGranted(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    return grantedState
}
