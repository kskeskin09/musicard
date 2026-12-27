/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.playback.dj

import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.roundToInt

/**
 * A blend in which the next song starts on a beat of the playing one, at the playing one's tempo.
 *
 * @param outMs position in the playing song at which the next one starts
 * @param inMs position in the next song to start from
 * @param durationMs length of the blend, in the playing song's time
 * @param tempoRatio how much faster than normal the next song plays during the blend
 * @param beatMs distance between beats of the busier song, in the playing song's time
 */
data class DjTransition(
    val outMs: Double,
    val inMs: Double,
    val durationMs: Double,
    val tempoRatio: Double,
    val beatMs: Double,
) {
    /** How far the next song's beats are ahead (positive) or behind, in the playing song's time. */
    fun beatErrorMs(
        outPositionMs: Double,
        inPositionMs: Double,
    ): Double {
        val error = startErrorMs(outPositionMs, inPositionMs)
        return error - (error / beatMs).roundToInt() * beatMs
    }

    /** Same, but measured from the planned start instead of the nearest beat. */
    fun startErrorMs(
        outPositionMs: Double,
        inPositionMs: Double,
    ): Double = (inPositionMs - inMs) / tempoRatio - (outPositionMs - outMs)

    companion object {
        /** More than this and the stretched song sounds wrong. */
        const val MAX_TEMPO_CHANGE = 0.08

        /**
         * @param ending beats near the end of the playing song
         * @param beginning beats at the start of the next song
         * @param fadeMs the blend length asked for; it is rounded to whole bars
         * @return null when the tempos are too far apart
         */
        fun plan(
            ending: BeatGrid,
            beginning: BeatGrid,
            fadeMs: Double,
        ): DjTransition? {
            // Half and double tempo fit too: every second beat of one falls on a beat of the other.
            val fold = listOf(1.0, 0.5, 2.0).minBy { abs(ln(ending.bpm / beginning.bpm * it)) }
            val tempoRatio = ending.bpm / beginning.bpm * fold
            if (abs(tempoRatio - 1) > MAX_TEMPO_CHANGE) return null

            var inBeat = 0
            while (beginning.beatMs(inBeat) < beginning.audibleStartMs) inBeat++

            val bars = (fadeMs / (ending.periodMs * BeatGrid.BEATS_PER_BAR)).roundToInt().coerceAtLeast(1)
            val durationMs = bars * BeatGrid.BEATS_PER_BAR * ending.periodMs
            var outBeat = ((ending.audibleEndMs - durationMs - ending.firstBeatMs) / ending.periodMs).toInt()
            if (fold == 1.0) {
                while (ending.beatInBar(outBeat) != beginning.beatInBar(inBeat)) outBeat--
            }
            if (outBeat < 0) return null

            return DjTransition(
                outMs = ending.beatMs(outBeat),
                inMs = beginning.beatMs(inBeat),
                durationMs = durationMs,
                tempoRatio = tempoRatio,
                beatMs = minOf(ending.periodMs, beginning.periodMs / tempoRatio),
            )
        }
    }
}
