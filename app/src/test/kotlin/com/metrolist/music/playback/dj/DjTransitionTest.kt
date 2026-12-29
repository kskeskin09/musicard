package com.metrolist.music.playback.dj

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DjTransitionTest {
    private fun ending(bpm: Double) = BeatGrid(60_000 / bpm, 150_200.0, 1, 150_000.0, 194_000.0, List(200) { 1f })

    private fun beginning(bpm: Double) = BeatGrid(60_000 / bpm, 90.0, 2, 300.0, 45_000.0)

    @Test
    fun startsTheNextSongOnTheSameBeatOfTheBar() {
        val out = ending(120.0)
        val next = beginning(125.0)
        val transition = DjTransition.plan(out, 195_000.0, next, 8_000.0)!!

        assertEquals(0.96, transition.tempoRatio, 1e-9)
        // Pairs of bars, over before the sound of the playing song ends.
        assertEquals(8_000.0, transition.durationMs, 1e-6)
        assertTrue(transition.outMs + transition.durationMs <= 194_000)
        assertTrue(transition.outMs + transition.durationMs > 194_000 - 5 * out.periodMs)
        // No more than a beat of the next song is left out.
        assertTrue(transition.inMs >= 300 && transition.inMs < 300 + next.periodMs)

        val outBeat = Math.round((transition.outMs - out.firstBeatMs) / out.periodMs).toInt()
        val inBeat = Math.round((transition.inMs - next.firstBeatMs) / next.periodMs).toInt()
        assertEquals(out.beatInBar(outBeat), next.beatInBar(inBeat))
    }

    @Test
    fun onlyBlendsInTheLastTenPercent() {
        for (bpm in 60..200 step 7) {
            for (blendMs in 1_000..30_000 step 1_000) {
                val out = ending(bpm.toDouble())
                val transition = DjTransition.plan(out, 195_000.0, beginning(bpm.toDouble()), blendMs.toDouble())!!
                assertTrue(transition.outMs >= 195_000 * 0.9)
                assertTrue(transition.outMs + transition.durationMs <= out.audibleEndMs)
            }
        }
        // Silence from before the last 10% on: nothing left to blend with.
        assertNull(DjTransition.plan(ending(120.0), 220_000.0, beginning(120.0), 8_000.0))
    }

    @Test
    fun cutsAtMostHalfAMinuteOfALongSong() {
        assertEquals(189_000.0, DjTransition.earliestStartMs(210_000.0), 1e-6)
        assertEquals(570_000.0, DjTransition.earliestStartMs(600_000.0), 1e-6)
    }

    @Test
    fun prefersAMomentWithClearBeats() {
        // The beat stops 10 seconds before the sound does.
        val out = ending(120.0).copy(strengths = List(200) { if (it < 67) 1f else 0.1f })
        val transition = DjTransition.plan(out, 195_000.0, beginning(120.0), 4_000.0)!!
        assertTrue(transition.outMs >= 175_500)
        assertTrue(transition.outMs + transition.durationMs <= out.beatMs(67) + 2_000)
    }

    @Test
    fun leavesDistantTemposAlone() {
        assertNull(DjTransition.plan(ending(120.0), 195_000.0, beginning(133.0), 5_000.0))
        assertNull(DjTransition.plan(ending(120.0), 195_000.0, beginning(100.0), 5_000.0))
    }

    @Test
    fun matchesHalfAndDoubleTempo() {
        assertEquals(1.0, DjTransition.plan(ending(140.0), 195_000.0, beginning(70.0), 5_000.0)!!.tempoRatio, 1e-9)
        assertEquals(1.0, DjTransition.plan(ending(70.0), 195_000.0, beginning(140.0), 5_000.0)!!.tempoRatio, 1e-9)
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

    /** The same sound all along, with this share of its power in the bass. */
    private fun loudness(
        startMs: Double,
        bass: Float,
    ) = Loudness(startMs, FloatArray(450) { 0.1f }, FloatArray(450) { 0.1f * (1 - bass) })

    @Test
    fun onlyOneSongHasItsBassAtATime() {
        val transition =
            DjTransition.plan(
                ending(120.0).copy(loudness = loudness(150_000.0, bass = 0.6f)),
                195_000.0,
                beginning(126.0).copy(loudness = loudness(0.0, bass = 0.5f)),
                16_000.0,
            )!!
        assertEquals(16_000.0, transition.durationMs, 1e-6)
        for (step in 0..100) {
            val passed = transition.durationMs * step / 100
            val playing = transition.playingBassCut!!.at(transition.outMs + passed)
            val next = transition.nextBassCut!!.at(transition.inMs + passed * transition.tempoRatio)
            assertEquals(1.0, playing + next, 1e-6)
            if (step <= 45) assertEquals(0.0, playing, 1e-6)
            if (step >= 50) assertEquals(1.0, playing, 1e-6)
        }
    }

    @Test
    fun keepsTheBassWhenTheOtherSongHasNone() {
        val transition =
            DjTransition.plan(
                ending(120.0).copy(loudness = loudness(150_000.0, bass = 0.6f)),
                195_000.0,
                beginning(120.0).copy(loudness = loudness(0.0, bass = 0.02f)),
                16_000.0,
            )!!
        assertNull(transition.playingBassCut)
        assertTrue(transition.nextBassCut != null)
    }

    @Test
    fun blendsClashingKeysForHalfAsLong() {
        fun duration(key: Int) =
            DjTransition.plan(ending(120.0).copy(key = SongKey(0)), 195_000.0, beginning(120.0).copy(key = SongKey(key)), 16_000.0)!!.durationMs
        assertEquals(16_000.0, duration(1), 1e-6)
        assertEquals(8_000.0, duration(6), 1e-6)
    }
}
