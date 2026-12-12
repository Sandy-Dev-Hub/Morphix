package com.morphix.app.permissions

import android.app.ActivityOptions
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build

/** Opens the app behind an activity, in response to a tap on the island. */
object SourceAppLauncher {

    /**
     * Sends [intent]. Android 14+ drops activity starts from a background sender unless the sender
     * opts in, and the overlay always counts as background.
     */
    fun send(context: Context, intent: PendingIntent?): Boolean {
        if (intent == null) return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val sentWithOptions = runCatching {
                val options = ActivityOptions.makeBasic()
                    .setPendingIntentBackgroundActivityStartMode(
                        ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
                    )
                intent.send(context, 0, null, null, null, null, options.toBundle())
            }.isSuccess
            if (sentWithOptions) return true
        }
        return runCatching {
            intent.send()
        }.isSuccess
    }

    fun launchPackage(context: Context, packageName: String): Boolean {
        val intent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return false
        return launch(context, intent)
    }

    fun launch(context: Context, intent: Intent): Boolean = runCatching {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.isSuccess
}
