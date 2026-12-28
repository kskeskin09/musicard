package com.metrolist.music.playback.dj

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sqrt

class BlendVolumesTest {
    private fun dB(power: Double) = 10 * log10(power)

    private fun power(
        volumes: BlendVolumes.Volumes,
        playing: Double,
        next: Double,
    ) = volumes.playing * volumes.playing * playing + volumes.next * volumes.next * next

    @Test
    fun equallyLoudSongsFadeAsUsual() {
        val half = BlendVolumes.at(0.5, 0.1, 0.1, 0.1, 0.1)
        assertEquals(sqrt(0.5).toFloat(), half.playing, 0.01f)
        assertEquals(sqrt(0.5).toFloat(), half.next, 0.01f)
    }

    @Test
    fun aQuietBeginningDoesNotMakeAHole() {
        // The next song starts 10 dB below its usual level.
        for (step in 1..7) {
            val volumes = BlendVolumes.at(step / 10.0, 0.1, 0.1, 0.01, 0.1)
            assertTrue("step $step", abs(dB(power(volumes, 0.1, 0.01) / 0.1)) < 1)
        }
    }

    @Test
    fun startsAndEndsWithoutAJump() {
        for (now in listOf(0.01, 0.1, 0.4)) {
            val start = BlendVolumes.at(0.0, now, 0.1, now, 0.1)
            val end = BlendVolumes.at(1.0, now, 0.1, now, 0.1)
            assertEquals(1f, start.playing, 0.001f)
            assertEquals(0f, start.next, 0.001f)
            assertEquals(0f, end.playing, 0.001f)
            assertEquals(1f, end.next, 0.001f)
        }
    }

    @Test
    fun withoutMeasurementsItIsAPlainCrossfade() {
        val volumes = BlendVolumes.at(0.5, 0.0, 0.0, 0.0, 0.0)
        assertEquals(volumes.playing, volumes.next, 0.001f)
    }

    @Test
    fun blendsBeforeTheEndingFadesAway() {
        // The sound is ten times weaker from 180 s on.
        val loudness = Loudness(150_000.0, FloatArray(450) { if (it < 300) 0.1f else 0.01f })
        val ending = BeatGrid(500.0, 150_200.0, 1, 150_000.0, 194_000.0, List(200) { 1f }, loudness)
        val transition = DjTransition.plan(ending, 195_000.0, BeatGrid(500.0, 90.0, 2, 300.0, 45_000.0), 4_000.0)!!
        assertTrue(transition.outMs >= 195_000 * 0.9)
        assertTrue(transition.outMs + transition.durationMs * 0.75 <= 180_500)
    }
}
