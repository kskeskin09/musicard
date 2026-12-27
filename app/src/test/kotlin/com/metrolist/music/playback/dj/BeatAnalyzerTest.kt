package com.metrolist.music.playback.dj

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

class BeatAnalyzerTest {
    private val sampleRate = 44_100
    private val random = Random(1)

    /** Kick on every beat, a louder one on the first of the bar, and a hi-hat in between. */
    private fun drums(
        bpm: Double,
        seconds: Int,
        firstBeatSeconds: Double,
    ): FloatArray {
        val samples = FloatArray(seconds * sampleRate)
        val period = 60 / bpm
        var beat = 0
        while (firstBeatSeconds + beat * period < seconds - 1) {
            val start = ((firstBeatSeconds + beat * period) * sampleRate).toInt()
            val loudness = if (beat % 4 == 0) 0.9 else 0.45
            for (i in 0 until sampleRate / 8) {
                val t = i.toDouble() / sampleRate
                samples[start + i] += (loudness * exp(-t * 25) * sin(2 * PI * 60 * t)).toFloat()
            }
            val hat = start + (period / 2 * sampleRate).toInt()
            for (i in 0 until sampleRate / 40) {
                samples[hat + i] += (0.2 * exp(-i / 200.0) * (random.nextDouble() * 2 - 1)).toFloat()
            }
            beat++
        }
        return samples
    }

    private fun analyze(
        samples: FloatArray,
        startMs: Double = 0.0,
    ): BeatGrid? = BeatAnalyzer(sampleRate).apply { samples.toList().chunked(4_321).forEach { add(it.toFloatArray()) } }.finish(startMs)

    @Test
    fun findsTempoBeatsAndBars() {
        for (bpm in listOf(97.3, 128.0, 171.0)) {
            val grid = analyze(drums(bpm, seconds = 40, firstBeatSeconds = 1.3), startMs = 10_000.0)
            assertNotNull("$bpm bpm", grid)
            assertEquals(bpm, grid!!.bpm, 0.05)
            // Every drum hit, also the last ones, is close to a beat of the grid.
            for (beat in listOf(0, 20, 40)) {
                val hitMs = 11_300 + beat * 60_000 / bpm
                val index = Math.round((hitMs - grid.firstBeatMs) / grid.periodMs).toInt()
                assertEquals("$bpm bpm, beat $beat", 0.0, abs(grid.beatMs(index) - hitMs), 25.0)
                assertEquals("$bpm bpm, beat $beat", 0, grid.beatInBar(index))
            }
        }
    }

    @Test
    fun reportsWhereTheSoundIs() {
        val grid = analyze(FloatArray(3 * sampleRate) + drums(120.0, 30, 0.0) + FloatArray(5 * sampleRate))!!
        assertEquals(3_000.0, grid.audibleStartMs, 60.0)
        assertEquals(32_000.0, grid.audibleEndMs, 1_000.0)
    }

    @Test
    fun ignoresAudioWithoutASteadyBeat() {
        assertNull(analyze(FloatArray(30 * sampleRate)))
        assertNull(analyze(FloatArray(30 * sampleRate) { random.nextFloat() - 0.5f }))
        assertNull(analyze(drums(100.0, 18, 0.0) + drums(131.0, 18, 0.0)))
    }
}
