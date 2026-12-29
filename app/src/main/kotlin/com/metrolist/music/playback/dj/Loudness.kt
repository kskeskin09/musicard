/**
 * Musicard (C) 2026, based on Metrolist
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.playback.dj

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * How loud a piece of a song is over time, as signal power. Times are positions in the song.
 *
 * @param powers one value for every [STEP_MS]
 * @param powersWithoutBass the same for the sound that [BassFilter] leaves over
 */
class Loudness(
    private val startMs: Double,
    private val powers: FloatArray,
    private val powersWithoutBass: FloatArray = powers,
) {
    /** How loud the piece is as a whole. */
    val usual: Double = if (powers.isEmpty()) 0.0 else powers.average()

    /**
     * Over about a second, so single drum hits don't count.
     *
     * @param bassCut share of the bass that is taken out
     */
    fun at(
        positionMs: Double,
        bassCut: Double = 0.0,
    ): Double {
        val whole = powers.around(positionMs)
        return whole + bassCut * (powersWithoutBass.around(positionMs) - whole)
    }

    /** Power of only the bass between two positions, as a share of the [usual] power. */
    fun bassShare(
        fromMs: Double,
        toMs: Double,
    ): Double {
        if (usual <= 0) return 0.0
        val middles = (0 until SHARE_SAMPLES).map { fromMs + (toMs - fromMs) * (it + 0.5) / SHARE_SAMPLES }
        return middles.sumOf { at(it) - at(it, bassCut = 1.0) } / SHARE_SAMPLES / usual
    }

    private fun FloatArray.around(positionMs: Double): Double {
        val middle = ((positionMs - startMs) / STEP_MS).toInt()
        val from = (middle - SMOOTH_STEPS / 2).coerceIn(0, size)
        val to = (middle + SMOOTH_STEPS / 2).coerceIn(from, size)
        if (from == to) return 0.0
        var sum = 0.0
        for (i in from until to) sum += this[i]
        return sum / (to - from)
    }

    /** Collects the powers from samples handed over in order. */
    class Meter(
        sampleRate: Int,
        private val startMs: Double,
    ) {
        private val samplesPerStep = sampleRate * STEP_MS / 1000
        private val bassFilter = BassFilter(sampleRate)
        private val powers = ArrayList<Float>()
        private val powersWithoutBass = ArrayList<Float>()
        private var sum = 0.0
        private var sumWithoutBass = 0.0
        private var count = 0

        fun add(samples: FloatArray) {
            for (sample in samples) {
                sum += sample * sample
                val rest = bassFilter.next(sample)
                sumWithoutBass += rest * rest
                if (++count == samplesPerStep) {
                    powers.add((sum / count).toFloat())
                    powersWithoutBass.add((sumWithoutBass / count).toFloat())
                    sum = 0.0
                    sumWithoutBass = 0.0
                    count = 0
                }
            }
        }

        fun finish() = Loudness(startMs, powers.toFloatArray(), powersWithoutBass.toFloatArray())
    }

    private companion object {
        const val STEP_MS = 100
        const val SMOOTH_STEPS = 10
        const val SHARE_SAMPLES = 8
    }
}

/**
 * Volumes of both songs during a blend. A plain crossfade only keeps the level when both songs are
 * equally loud at that moment, but endings and beginnings are often quiet. There, this fades the
 * old song out later and the new one in sooner, so that together they stay as loud as the songs are.
 */
object BlendVolumes {
    private const val MAX_BOOST = 4.0
    private const val MAX_CUT = 0.5

    class Volumes(
        val playing: Float,
        val next: Float,
    )

    /**
     * @param progress 0 at the start of the blend, 1 at its end
     * @param playingNow power of the old song at this moment, [playingUsual] its power in general
     */
    fun at(
        progress: Double,
        playingNow: Double,
        playingUsual: Double,
        nextNow: Double,
        nextUsual: Double,
    ): Volumes {
        val angle = progress.coerceIn(0.0, 1.0) * PI / 2
        val out = cos(angle).coerceAtLeast(0.0)
        val into = sin(angle)

        fun volumes(factor: Double) = Volumes((out * factor).coerceAtMost(1.0).toFloat(), (into * factor).coerceAtMost(1.0).toFloat())
        if (playingUsual <= 0 || nextUsual <= 0) return volumes(1.0)

        fun power(factor: Double) =
            volumes(factor).let { it.playing * it.playing * playingNow + it.next * it.next * nextNow }
        val wanted = playingUsual.pow(1 - progress.coerceIn(0.0, 1.0)) * nextUsual.pow(progress.coerceIn(0.0, 1.0))
        val plain = power(1.0)
        if (plain > wanted) {
            // Fully counts only in the middle, so the volume doesn't jump at either end.
            return volumes(sqrt(wanted / plain).coerceAtLeast(MAX_CUT).pow(2 * out * into))
        }
        var low = 1.0
        var high = MAX_BOOST
        repeat(12) {
            val middle = (low + high) / 2
            if (power(middle) < wanted) low = middle else high = middle
        }
        return volumes(low)
    }
}
