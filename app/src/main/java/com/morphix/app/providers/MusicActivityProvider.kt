package com.morphix.app.providers

import android.Manifest
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.morphix.app.island.ActivityCategory
import com.morphix.app.island.ActivityProvider
import com.morphix.app.island.IslandActivity
import com.morphix.app.island.IslandPriority
import com.morphix.app.island.ProviderEvent
import com.morphix.app.permissions.NotificationAccessHelper
import com.morphix.app.permissions.SourceAppLauncher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

data class MusicSessionCandidate(
    val packageName: String,
    val title: String?,
    val artist: String?,
    val isPlaying: Boolean,
    val isActiveState: Boolean
)

data class MusicSessionState(
    val packageName: String,
    val title: String,
    val artist: String,
    val artwork: Bitmap?,
    val isPlaying: Boolean,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val positionUpdatedAtMs: Long = 0L,
    val playbackSpeed: Float = 1f
) {
    /** Position at [nowMs] (elapsedRealtime), extrapolated from the session's last report. */
    fun positionAt(nowMs: Long): Long {
        if (!isPlaying || positionUpdatedAtMs <= 0L) return positionMs
        val advanced = ((nowMs - positionUpdatedAtMs).coerceAtLeast(0L) * playbackSpeed).toLong()
        val position = (positionMs + advanced).coerceAtLeast(0L)
        return if (durationMs > 0L) position.coerceAtMost(durationMs) else position
    }
}

/**
 * Pure-Kotlin session selection and metadata fallback logic.
 */
object MusicSessionSelector {
    fun selectBestIndex(candidates: List<MusicSessionCandidate>): Int? {
        if (candidates.isEmpty()) return null
        val playingIdx = candidates.indexOfFirst { it.isPlaying }
        if (playingIdx >= 0) return playingIdx
        val activeIdx = candidates.indexOfFirst { it.isActiveState && !it.title.isNullOrBlank() }
        if (activeIdx >= 0) return activeIdx
        return candidates.indexOfFirst { !it.title.isNullOrBlank() }.takeIf { it >= 0 }
    }

    fun formatTitle(rawTitle: String?, packageName: String): String =
        rawTitle?.trim()?.takeIf { it.isNotEmpty() } ?: packageName.substringAfterLast('.')

    fun formatArtist(rawArtist: String?): String =
        rawArtist?.trim()?.takeIf { it.isNotEmpty() } ?: "Playing media"

    /** How much longer a paused session may stay visible; zero or less means it is stale. */
    fun remainingPausedLingerMs(pausedSinceMs: Long, nowMs: Long): Long =
        pausedSinceMs + PAUSED_LINGER_MS - nowMs

    const val PAUSED_LINGER_MS = 120_000L
}

/**
 * Callback-driven music provider using [MediaSessionManager] and [MediaController.Callback].
 * Never logs media titles, artists, or metadata.
 */
object MusicActivityProvider : ActivityProvider {

    const val ACTIVITY_ID = "morphix-music"
    private const val MAX_ARTWORK_PX = 128

    override val id: String = "music"
    override val category: ActivityCategory = ActivityCategory.MUSIC
    override val requiredPermission: String = Manifest.permission.BIND_NOTIFICATION_LISTENER_SERVICE

    private val _isAvailable = MutableStateFlow(false)
    override val isAvailable: StateFlow<Boolean> = _isAvailable.asStateFlow()

    private val _events = MutableSharedFlow<ProviderEvent>(
        replay = 1,
        extraBufferCapacity = 16
    )
    override val events: Flow<ProviderEvent> = _events.asSharedFlow()

    private val _mediaState = MutableStateFlow<MusicSessionState?>(null)
    val mediaState: StateFlow<MusicSessionState?> = _mediaState.asStateFlow()

    private val mainHandler = Handler(Looper.getMainLooper())
    private var appContext: Context? = null
    private var sessionManager: MediaSessionManager? = null
    private var sessionsListener: MediaSessionManager.OnActiveSessionsChangedListener? = null
    private val trackedControllers = mutableMapOf<MediaController, MediaController.Callback>()
    private var activeController: MediaController? = null
    private var enabledByUser: Boolean = false
    private var lastPlayingPackage: String? = null
    private var observedPauseAtMs: Long = 0L
    private val expirePausedSession = Runnable { clearSession() }

    fun attachContext(context: Context) {
        appContext = context.applicationContext
    }

    fun setEnabled(enabled: Boolean) {
        enabledByUser = enabled
        if (!enabled) {
            stop()
        } else {
            start()
        }
    }

    override fun start() {
        val ctx = appContext ?: return
        if (!enabledByUser) {
            clearSession()
            return
        }
        if (!NotificationAccessHelper.isGranted(ctx)) {
            _isAvailable.value = false
            _events.tryEmit(ProviderEvent.AvailabilityChanged(false, "Notification access required"))
            clearSession()
            return
        }

        val manager = ctx.getSystemService(Context.MEDIA_SESSION_SERVICE) as? MediaSessionManager
        if (manager == null) {
            _isAvailable.value = false
            return
        }
        sessionManager = manager
        val component = NotificationAccessHelper.listenerComponent(ctx)

        if (sessionsListener == null) {
            val listener = MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
                updateControllers(controllers.orEmpty())
            }
            try {
                manager.addOnActiveSessionsChangedListener(listener, component, mainHandler)
                sessionsListener = listener
                _isAvailable.value = true
                _events.tryEmit(ProviderEvent.AvailabilityChanged(true))
                updateControllers(manager.getActiveSessions(component))
            } catch (_: SecurityException) {
                _isAvailable.value = false
                _events.tryEmit(ProviderEvent.AvailabilityChanged(false, "Notification access revoked"))
                clearSession()
            }
        } else {
            runCatching {
                updateControllers(manager.getActiveSessions(component))
            }.onFailure {
                _isAvailable.value = false
                clearSession()
            }
        }
    }

    override fun stop() {
        val listener = sessionsListener
        if (listener != null) {
            runCatching { sessionManager?.removeOnActiveSessionsChangedListener(listener) }
        }
        sessionsListener = null
        clearControllerCallbacks()
        activeController = null
        clearSession()
    }

    fun togglePlayPause() {
        val controller = activeController ?: return
        val state = controller.playbackState?.state
        if (state == PlaybackState.STATE_PLAYING || state == PlaybackState.STATE_BUFFERING) {
            controller.transportControls.pause()
        } else {
            controller.transportControls.play()
        }
    }

    /** Opens the player that owns the current session. */
    fun openSourceApp(): Boolean {
        val ctx = appContext ?: return false
        val controller = activeController ?: return false
        return SourceAppLauncher.send(ctx, controller.sessionActivity) ||
            SourceAppLauncher.launchPackage(ctx, controller.packageName)
    }

    fun skipToNext() {
        activeController?.transportControls?.skipToNext()
    }

    fun skipToPrevious() {
        activeController?.transportControls?.skipToPrevious()
    }

    private fun updateControllers(controllers: List<MediaController>) {
        clearControllerCallbacks()
        controllers.forEach { controller ->
            val callback = object : MediaController.Callback() {
                override fun onPlaybackStateChanged(state: PlaybackState?) {
                    refreshFromControllers(controllers)
                }

                override fun onMetadataChanged(metadata: MediaMetadata?) {
                    refreshFromControllers(controllers)
                }

                override fun onSessionDestroyed() {
                    refreshFromControllers(controllers.filter { it != controller })
                }
            }
            controller.registerCallback(callback, mainHandler)
            trackedControllers[controller] = callback
        }
        refreshFromControllers(controllers)
    }

    private fun refreshFromControllers(controllers: List<MediaController>) {
        if (!enabledByUser) {
            clearSession()
            return
        }
        val candidates = controllers.map { controller ->
            val meta = controller.metadata
            val pb = controller.playbackState?.state
            val isPlaying = pb == PlaybackState.STATE_PLAYING || pb == PlaybackState.STATE_BUFFERING
            val isActiveState = isPlaying || pb == PlaybackState.STATE_PAUSED
            val rawTitle = meta?.getString(MediaMetadata.METADATA_KEY_TITLE)
                ?: meta?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
            val rawArtist = meta?.getString(MediaMetadata.METADATA_KEY_ARTIST)
                ?: meta?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
            MusicSessionCandidate(
                packageName = controller.packageName,
                title = rawTitle,
                artist = rawArtist,
                isPlaying = isPlaying,
                isActiveState = isActiveState
            )
        }

        val bestIdx = MusicSessionSelector.selectBestIndex(candidates)
        if (bestIdx == null) {
            activeController = null
            clearSession()
            return
        }

        val chosen = controllers[bestIdx]
        val candidate = candidates[bestIdx]
        val playback = chosen.playbackState
        mainHandler.removeCallbacks(expirePausedSession)
        if (candidate.isPlaying) {
            lastPlayingPackage = candidate.packageName
        } else {
            val now = SystemClock.elapsedRealtime()
            if (lastPlayingPackage == candidate.packageName) {
                lastPlayingPackage = null
                observedPauseAtMs = now
            }
            val pausedSince = maxOf(playback?.lastPositionUpdateTime ?: 0L, observedPauseAtMs)
            val remaining = MusicSessionSelector.remainingPausedLingerMs(pausedSince, now)
            if (!candidate.isActiveState || remaining <= 0L) {
                activeController = null
                clearSession()
                return
            }
            mainHandler.postDelayed(expirePausedSession, remaining)
        }
        activeController = chosen

        val meta = chosen.metadata
        val rawArt = meta?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: meta?.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: meta?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
        val scaledArt = rawArt?.let(::scaleBitmapDown)
        val durationMs = meta?.getLong(MediaMetadata.METADATA_KEY_DURATION)?.coerceAtLeast(0L) ?: 0L
        val positionMs = playback?.position?.coerceAtLeast(0L) ?: 0L

        val title = MusicSessionSelector.formatTitle(candidate.title, candidate.packageName)
        val artist = MusicSessionSelector.formatArtist(candidate.artist)
        val state = MusicSessionState(
            packageName = candidate.packageName,
            title = title,
            artist = artist,
            artwork = scaledArt,
            isPlaying = candidate.isPlaying,
            positionMs = positionMs,
            durationMs = durationMs,
            positionUpdatedAtMs = playback?.lastPositionUpdateTime ?: 0L,
            playbackSpeed = playback?.playbackSpeed ?: 1f
        )
        _mediaState.value = state
        _events.tryEmit(
            ProviderEvent.ActivityUpdated(
                IslandActivity(
                    id = ACTIVITY_ID,
                    category = ActivityCategory.MUSIC,
                    title = title,
                    subtitle = artist,
                    compactBadge = if (candidate.isPlaying) "▶" else "⏸",
                    priority = IslandPriority.MUSIC,
                    sessionKey = "${candidate.packageName}|$title",
                    icon = scaledArt
                )
            )
        )
    }

    private fun scaleBitmapDown(source: Bitmap): Bitmap {
        val maxDim = maxOf(source.width, source.height)
        if (maxDim <= MAX_ARTWORK_PX || maxDim <= 0) return source
        val scale = MAX_ARTWORK_PX.toFloat() / maxDim.toFloat()
        val w = (source.width * scale).toInt().coerceAtLeast(1)
        val h = (source.height * scale).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(source, w, h, true)
    }

    private fun clearControllerCallbacks() {
        trackedControllers.forEach { (controller, callback) ->
            runCatching { controller.unregisterCallback(callback) }
        }
        trackedControllers.clear()
    }

    private fun clearSession() {
        mainHandler.removeCallbacks(expirePausedSession)
        _mediaState.value = null
        _events.tryEmit(ProviderEvent.ActivityCleared(ACTIVITY_ID))
    }
}
