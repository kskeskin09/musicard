package com.metrolist.music.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackBufferingTest {
    private fun mayLoad(
        bufferedS: Long,
        positionS: Long = 0,
        playing: Boolean = true,
        metered: Boolean = false,
    ) = BufferAheadPolicy.mayLoadMore(bufferedS * 1_000_000, positionS * 1_000_000, playing) { metered }

    @Test
    fun `loads the whole song on wifi and less on mobile data`() {
        assertTrue(mayLoad(300))
        assertFalse(mayLoad(600))
        assertTrue(mayLoad(170, metered = true))
        assertFalse(mayLoad(180, metered = true))
    }

    @Test
    fun `paused player keeps only the minimum`() {
        assertTrue(mayLoad(49, playing = false))
        assertFalse(mayLoad(50, playing = false))
    }

    @Test
    fun `loads only the start of the next song`() {
        // 200 s left of the current song.
        assertTrue(mayLoad(210, positionS = -200))
        assertFalse(mayLoad(320, positionS = -200))
    }

    @Test
    fun `minimum is kept even when next songs are short`() {
        assertTrue(mayLoad(40, positionS = -5))
    }

    @Test
    fun `second stall raises the resume reserve until it is old`() {
        var now = 0L
        val tracker = StallTracker { now }
        assertFalse(tracker.isStallingRepeatedly())
        tracker.onStall()
        assertEquals(StallTracker.RESUME_BUFFER_US, tracker.resumeBufferUs())
        now = 60_000
        tracker.onStall()
        assertTrue(tracker.isStallingRepeatedly())
        assertEquals(StallTracker.REPEATED_RESUME_BUFFER_US, tracker.resumeBufferUs())
        now = StallTracker.WINDOW_MS + 1
        assertFalse(tracker.isStallingRepeatedly())
    }

    @Test
    fun `one outage with many retries counts as one stall`() {
        val tracker = StallTracker { 0L }
        repeat(4) { tracker.onConnectionError() }
        assertTrue(tracker.isRecoveringFromError())
        assertFalse(tracker.isStallingRepeatedly())
        tracker.onPlaybackStarted()
        assertFalse(tracker.isRecoveringFromError())
        tracker.onConnectionError()
        assertTrue(tracker.isStallingRepeatedly())
    }

    @Test
    fun `retry delays start short and are capped`() {
        assertEquals(listOf(1_000L, 2_000L, 4_000L, 8_000L, 16_000L, 30_000L, 30_000L), (0..6).map(::networkRetryDelayMs))
    }

    @Test
    fun `full speed url asks for the whole file once`() {
        val url = "https://r1.googlevideo.com/videoplayback?itag=251"
        val full = fullSpeedStreamUrl(url, 1_000)
        assertEquals("$url&range=0-999", full)
        assertEquals(full, fullSpeedStreamUrl(full, 1_000))
        assertEquals(url, fullSpeedStreamUrl(url, null))
        assertEquals(url, fullSpeedStreamUrl(url, 0))
    }
}
