package com.morphix.app.island

import android.graphics.Bitmap

/**
 * Supported activity domains for Morphix.
 */
enum class ActivityCategory {
    MUSIC,
    BATTERY,
    NOTIFICATION,
    BLUETOOTH,
    TIMER,
    NAVIGATION,
    CALL,
    PROGRESS,
    SYSTEM,
    ASSISTANT,
    EXTENSION
}

/** Icon shown when an activity has no bitmap of its own. */
enum class IslandGlyph {
    BOLT,
    BATTERY,
    BELL,
    BELL_OFF,
    VIBRATE,
    HEADPHONES,
    TIMER,
    CALL,
    NAVIGATION,
    DOWNLOAD,
    MUSIC,
    MIC
}

enum class IslandTone { ACCENT, POSITIVE, WARNING, NEGATIVE }

/** A control backed by a real action at the source. [index] identifies it to the provider. */
data class IslandAction(
    val index: Int,
    val label: String,
    val tone: IslandTone = IslandTone.ACCENT
)

/**
 * Ordering between simultaneous activities: actionable events, then transient alerts,
 * then ongoing sessions.
 */
object IslandPriority {
    const val INCOMING_CALL = 100
    const val TIMER_FINISHED = 90

    /** At or above this, an activity takes over even from a card the user has expanded. */
    const val ACTIONABLE = 90

    const val LOW_BATTERY = 80
    const val SYSTEM_ALERT = 75
    const val NOTIFICATION = 70
    const val ASSISTANT = 60

    const val ONGOING_CALL = 50
    const val NAVIGATION = 45
    const val TIMER = 40
    const val MUSIC = 30
    const val PROGRESS = 20
}

/**
 * Lightweight representation of a live activity shown inside the island.
 *
 * @property isTransient shown briefly after a state change, then removed automatically.
 * @property sessionKey identifies one run of the activity (a track, a timer, a call). An activity the
 * user swiped away stays away until its session key changes or it ends.
 * @property autoExpand opens the expanded card once per [sessionKey] (incoming calls).
 * @property startedAtMs wall-clock start; when set, the compact badge shows elapsed time.
 * @property progress 0..1, or null when the activity has no measurable progress.
 */
data class IslandActivity(
    val id: String,
    val category: ActivityCategory,
    val title: String,
    val subtitle: String? = null,
    val compactBadge: String? = null,
    val priority: Int = 0,
    val isTransient: Boolean = false,
    val sessionKey: String = id,
    val autoExpand: Boolean = false,
    val glyph: IslandGlyph? = null,
    val tone: IslandTone = IslandTone.ACCENT,
    val icon: Bitmap? = null,
    val startedAtMs: Long? = null,
    val progress: Float? = null,
    val actions: List<IslandAction> = emptyList()
)
