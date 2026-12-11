package com.morphix.app.providers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MusicSessionSelectorTest {

    @Test
    fun prefersPlayingSessionOverPausedSession() {
        val pausedSpotify = MusicSessionCandidate(
            packageName = "com.spotify.music",
            title = "Paused Track",
            artist = "Artist A",
            isPlaying = false,
            isActiveState = true
        )
        val playingVlc = MusicSessionCandidate(
            packageName = "org.videolan.vlc",
            title = "Playing Track",
            artist = "Artist B",
            isPlaying = true,
            isActiveState = true
        )

        val idx = MusicSessionSelector.selectBestIndex(listOf(pausedSpotify, playingVlc))
        assertEquals(1, idx)
    }

    @Test
    fun fallsBackToPausedSessionWithMetadataWhenNothingIsPlaying() {
        val paused = MusicSessionCandidate(
            packageName = "com.google.android.apps.youtube.music",
            title = "Track One",
            artist = "Artist One",
            isPlaying = false,
            isActiveState = true
        )
        val idx = MusicSessionSelector.selectBestIndex(listOf(paused))
        assertEquals(0, idx)
    }

    @Test
    fun returnsNullWhenNoSessionsOrEmptyMetadata() {
        assertNull(MusicSessionSelector.selectBestIndex(emptyList()))
        assertNull(
            MusicSessionSelector.selectBestIndex(
                listOf(
                    MusicSessionCandidate(
                        packageName = "com.spotify.music",
                        title = "   ",
                        artist = null,
                        isPlaying = false,
                        isActiveState = false
                    )
                )
            )
        )
    }

    @Test
    fun formatsFallbackTitleAndArtist() {
        assertEquals("music", MusicSessionSelector.formatTitle(null, "com.spotify.music"))
        assertEquals("Playing media", MusicSessionSelector.formatArtist("  "))
        assertEquals("Radhimaa", MusicSessionSelector.formatTitle("  Radhimaa ", "com.spotify.music"))
    }
}
