/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.playback.dj

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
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
         * How much faster than normal a song of [nextBpm] has to play to fit one of [playingBpm];
         * null when they are too far apart. Half and double tempo fit too: every second beat of
         * one falls on a beat of the other.
         */
        fun tempoRatio(
            playingBpm: Double,
            nextBpm: Double,
        ): Double? =
            listOf(1.0, 0.5, 2.0)
                .map { playingBpm / nextBpm * it }
                .minBy { abs(ln(it)) }
                .takeIf { abs(it - 1) <= MAX_TEMPO_CHANGE }

        /** The blend lies in the last 10% of the song, but never earlier than 30 seconds before its end. */
        fun earliestStartMs(songDurationMs: Double): Double = maxOf(songDurationMs * 0.9, songDurationMs - 30_000)

        /** Of the moments in that part, any with beats nearly as clear as the clearest will do. */
        private const val CLEAR_ENOUGH = 0.8

        /**
         * @param ending beats near the end of the playing song
         * @param endingDurationMs length of the playing song
         * @param beginning beats at the start of the next song
         * @param blendMs the blend length asked for; it is rounded to whole bars, and shortened when
         *   the last part of the song has no room for it
         * @param notBeforeMs earliest moment to start at, when a part of the song's end is over already
         * @return null when the tempos are too far apart or there is no room at all
         */
        fun plan(
            ending: BeatGrid,
            endingDurationMs: Double,
            beginning: BeatGrid,
            blendMs: Double,
            notBeforeMs: Double = 0.0,
        ): DjTransition? {
            val tempoRatio = tempoRatio(ending.bpm, beginning.bpm) ?: return null
            val isSameTempo = abs(ending.bpm / beginning.bpm - tempoRatio) < 1e-9

            var inBeat = 0
            while (beginning.beatMs(inBeat) < beginning.audibleStartMs) inBeat++

            val earliestMs = maxOf(earliestStartMs(endingDurationMs), notBeforeMs)
            val firstBeat = ceil((earliestMs - ending.firstBeatMs) / ending.periodMs).toInt().coerceAtLeast(0)
            val barMs = ending.periodMs * BeatGrid.BEATS_PER_BAR
            for (bars in (blendMs / barMs).roundToInt().coerceAtLeast(1) downTo 1) {
                val beats = bars * BeatGrid.BEATS_PER_BAR
                val lastBeat = floor((ending.audibleEndMs - ending.firstBeatMs) / ending.periodMs).toInt() - beats
                val moments =
                    (firstBeat..lastBeat).filter {
                        !isSameTempo || ending.beatInBar(it) == beginning.beatInBar(inBeat)
                    }
                if (moments.isEmpty()) continue

                fun clarity(beat: Int) = (beat until beat + beats).sumOf { (ending.strengths.getOrNull(it) ?: 0f).toDouble() }
                val clearest = moments.maxOf(::clarity)
                // The later the better, so as little as possible of the song is lost.
                val outBeat = moments.last { clarity(it) >= clearest * CLEAR_ENOUGH }
                return DjTransition(
                    outMs = ending.beatMs(outBeat),
                    inMs = beginning.beatMs(inBeat),
                    durationMs = bars * barMs,
                    tempoRatio = tempoRatio,
                    beatMs = minOf(ending.periodMs, beginning.periodMs / tempoRatio),
                )
            }
            return null
        }
    }
}
