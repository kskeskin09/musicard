/**
 * Musicard (C) 2026, based on Metrolist
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.playback.dj

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Takes the bass out of one channel: everything well below [CUTOFF_HZ] (24 dB per octave). */
class BassFilter(
    sampleRate: Int,
) {
    // Two steps with these widths together make a filter that is flat above the cutoff.
    private val steps = listOf(HighPass(sampleRate, 0.5412), HighPass(sampleRate, 1.3066))

    fun next(sample: Float): Float = steps[1].next(steps[0].next(sample.toDouble())).toFloat()

    private class HighPass(
        sampleRate: Int,
        q: Double,
    ) {
        private val angle = 2 * PI * CUTOFF_HZ / sampleRate
        private val alpha = sin(angle) / (2 * q)
        private val scale = 1 / (1 + alpha)
        private val b0 = (1 + cos(angle)) / 2 * scale
        private val a1 = -2 * cos(angle) * scale
        private val a2 = (1 - alpha) * scale
        private var z1 = 0.0
        private var z2 = 0.0

        fun next(sample: Double): Double {
            val result = b0 * sample + z1
            z1 = -2 * b0 * sample - a1 * result + z2
            z2 = b0 * sample - a2 * result
            return result
        }
    }

    companion object {
        const val CUTOFF_HZ = 180.0
    }
}

/**
 * How much of a song's bass is taken out over time. It changes from [before] to [after] (0 is all
 * of the bass still there, 1 none) between two positions in the song.
 */
data class BassCut(
    val fromMs: Double,
    val toMs: Double,
    val before: Double,
    val after: Double,
) {
    fun at(positionMs: Double): Double {
        val progress = ((positionMs - fromMs) / (toMs - fromMs)).coerceIn(0.0, 1.0)
        return before + (after - before) * progress * progress * (3 - 2 * progress)
    }
}
