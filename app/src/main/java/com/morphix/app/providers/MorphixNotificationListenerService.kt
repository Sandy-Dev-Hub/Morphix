package com.morphix.app.providers

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/**
 * NotificationListenerService required by Android for MediaSessionManager active session
 * access (Step 3.4) and notification integration (Step 3.5).
 *
 * Notification content is never logged or uploaded.
 */
class MorphixNotificationListenerService : NotificationListenerService() {

    override fun onListenerConnected() {
        super.onListenerConnected()
        MusicActivityProvider.attachContext(applicationContext)
        MusicActivityProvider.start()
    }

    override fun onListenerDisconnected() {
        MusicActivityProvider.stop()
        super.onListenerDisconnected()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        // Notification forwarding will be implemented in Step 3.5.
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        // Notification removal handling will be implemented in Step 3.5.
    }
}
