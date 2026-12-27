package com.metrolist.music.playback.dj

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DjTransitionTest {
    private fun ending(bpm: Double) = BeatGrid(60_000 / bpm, 150_200.0, 1, 150_000.0, 194_000.0)

    private fun beginning(bpm: Double) = BeatGrid(60_000 / bpm, 90.0, 2, 300.0, 45_000.0)

    @Test
    fun startsTheNextSongOnTheSameBeatOfTheBar() {
        val out = ending(120.0)
        val next = beginning(125.0)
        val transition = DjTransition.plan(out, next, fadeMs = 5_000.0)!!

        assertEquals(0.96, transition.tempoRatio, 1e-9)
        // Whole bars, over before the sound of the playing song ends.
        assertEquals(6_000.0, transition.durationMs, 1e-6)
        assertTrue(transition.outMs + transition.durationMs <= 194_000)
        assertTrue(transition.outMs + transition.durationMs > 194_000 - 5 * out.periodMs)
        // No more than a beat of the next song is left out.
        assertTrue(transition.inMs >= 300 && transition.inMs < 300 + next.periodMs)

        val outBeat = Math.round((transition.outMs - out.firstBeatMs) / out.periodMs).toInt()
        val inBeat = Math.round((transition.inMs - next.firstBeatMs) / next.periodMs).toInt()
        assertEquals(out.beatInBar(outBeat), next.beatInBar(inBeat))
    }

    @Test
    fun leavesDistantTemposAlone() {
        assertNull(DjTransition.plan(ending(120.0), beginning(133.0), 5_000.0))
        assertNull(DjTransition.plan(ending(120.0), beginning(100.0), 5_000.0))
    }

    @Test
    fun matchesHalfAndDoubleTempo() {
        assertEquals(1.0, DjTransition.plan(ending(140.0), beginning(70.0), 5_000.0)!!.tempoRatio, 1e-9)
        assertEquals(1.0, DjTransition.plan(ending(70.0), beginning(140.0), 5_000.0)!!.tempoRatio, 1e-9)
    }

    @Test
    fun measuresHowFarTheBeatsAreApart() {
        val transition = DjTransition(outMs = 100_000.0, inMs = 500.0, durationMs = 8_000.0, tempoRatio = 1.05, beatMs = 500.0)
        // Two seconds in, the next song has played 2.1 s of itself.
        assertEquals(0.0, transition.beatErrorMs(102_000.0, 2_600.0), 1e-6)
        assertEquals(-20.0, transition.beatErrorMs(102_000.0, 2_579.0), 1e-6)
        // Nearly a whole beat late is a little early for the beat before.
        assertEquals(20.0, transition.beatErrorMs(102_000.0, 2_096.0), 1e-6)
        assertEquals(-480.0, transition.startErrorMs(102_000.0, 2_096.0), 1e-6)
    }
}
