package com.morphix.app.providers

import android.app.NotificationManager
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/**
 * Listener behind music sessions, notification alerts and live activities.
 *
 * Notification content is never logged or uploaded.
 */
class MorphixNotificationListenerService : NotificationListenerService() {

    override fun onListenerConnected() {
        super.onListenerConnected()
        MusicActivityProvider.attachContext(applicationContext)
        MusicActivityProvider.start()
        NotificationActivityProvider.attachContext(applicationContext)
        NotificationActivityProvider.onAccessConnected()
        LiveNotificationProvider.attachContext(applicationContext)
        LiveNotificationProvider.onListenerConnected { activeNotifications.orEmpty().toList() }
    }

    override fun onListenerDisconnected() {
        MusicActivityProvider.stop()
        NotificationActivityProvider.onAccessRevoked()
        LiveNotificationProvider.onAccessRevoked()
        super.onListenerDisconnected()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null) return
        NotificationActivityProvider.attachContext(applicationContext)
        LiveNotificationProvider.attachContext(applicationContext)
        if (LiveNotificationProvider.onNotificationPosted(sbn)) return
        NotificationActivityProvider.onNotificationPosted(sbn, isSilent = isSilenced(sbn))
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        if (sbn == null) return
        LiveNotificationProvider.onNotificationRemoved(sbn)
        NotificationActivityProvider.onNotificationRemoved(sbn)
    }

    /** True for "Silent" channels and for anything Do Not Disturb is holding back. */
    private fun isSilenced(sbn: StatusBarNotification): Boolean {
        val ranking = Ranking()
        if (currentRanking?.getRanking(sbn.key, ranking) != true) return false
        return ranking.importance < NotificationManager.IMPORTANCE_DEFAULT ||
            !ranking.matchesInterruptionFilter()
    }
}
