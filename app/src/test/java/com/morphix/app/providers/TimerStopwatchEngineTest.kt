package com.morphix.app.providers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TimerStopwatchEngineTest {

    @Test
    fun timerStaysAccurateAcrossScreenOffJumpAndPauseResume() {
        var nowMs = 10_000L
        val engine = TimerStopwatchEngine { nowMs }

        val started = engine.startTimer(durationMs = 120_000L, label = "Tea")
        assertTrue(started.isActive)
        assertTrue(started.isRunning)
        assertEquals("02:00", started.formattedTime)

        // Simulate 45s passing with screen off (monotonic clock advances)
        nowMs += 45_000L
        val afterJump = engine.snapshot()
        assertEquals(75_000L, afterJump.displayMs)
        assertEquals("01:15", afterJump.formattedTime)

        // Pause for 60s; remaining time must stay frozen at 75s
        val paused = engine.pause()!!
        assertTrue(paused.isPaused)
        assertFalse(paused.isRunning)
        nowMs += 60_000L
        assertEquals(75_000L, engine.snapshot().displayMs)

        // Resume and advance 75s -> timer finishes at 00:00
        val resumed = engine.resume()!!
        assertTrue(resumed.isRunning)
        nowMs += 75_000L
        val finished = engine.snapshot()
        assertTrue(finished.isFinished)
        assertFalse(finished.isRunning)
        assertEquals("00:00", finished.formattedTime)

        // Cancel clears active state
        val cancelled = engine.cancel()
        assertFalse(cancelled.isActive)
    }

    @Test
    fun stopwatchCountsAcrossScreenOffAndPreservesPausedElapsed() {
        var nowMs = 5_000L
        val engine = TimerStopwatchEngine { nowMs }

        engine.startStopwatch()
        nowMs += 32_000L
        assertEquals("00:32", engine.snapshot().formattedTime)

        engine.pause()
        nowMs += 120_000L // Paused for 2 minutes
        assertEquals(32_000L, engine.snapshot().displayMs)

        engine.resume()
        nowMs += 30_000L
        assertEquals(62_000L, engine.snapshot().displayMs)
        assertEquals("01:02", engine.snapshot().formattedTime)

        engine.cancel()
        assertFalse(engine.snapshot().isActive)
    }
}
