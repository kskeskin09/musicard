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
 * @param playingLoudness how loud the end of the playing song is
 * @param nextLoudness how loud the start of the next song is
 * @param playingBassCut takes the bass out of the playing song when the next one's comes in, null
 *   when they don't get in each other's way. In positions of the playing song
 * @param nextBassCut keeps the next song's bass out until then, in positions of the next song
 */
data class DjTransition(
    val outMs: Double,
    val inMs: Double,
    val durationMs: Double,
    val tempoRatio: Double,
    val beatMs: Double,
    val playingLoudness: Loudness? = null,
    val nextLoudness: Loudness? = null,
    val playingBassCut: BassCut? = null,
    val nextBassCut: BassCut? = null,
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

    /**
     * Volumes of both songs, which together stay as loud as the songs are.
     *
     * @param playingGain how much louder or softer than stored the playing song is played
     */
    fun volumesAt(
        outPositionMs: Double,
        inPositionMs: Double,
        playingGain: Double,
        nextGain: Double,
    ): BlendVolumes.Volumes {
        val playing = playingGain * playingGain
        val next = nextGain * nextGain
        return BlendVolumes.at(
            progress = (outPositionMs - outMs) / durationMs,
            playingNow = (playingLoudness?.at(outPositionMs, playingBassCut?.at(outPositionMs) ?: 0.0) ?: 0.0) * playing,
            playingUsual = (playingLoudness?.usual ?: 0.0) * playing,
            nextNow = (nextLoudness?.at(inPositionMs, nextBassCut?.at(inPositionMs) ?: 0.0) ?: 0.0) * next,
            nextUsual = (nextLoudness?.usual ?: 0.0) * next,
        )
    }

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

        /** In a fading ending, moments with less than this share of the best one's power are too quiet. */
        private const val LOUD_ENOUGH = 0.5

        /** With less than this share of the other song's bass, a song's bass is not in the way. */
        private const val LITTLE_BASS = 0.25

        /**
         * @param ending beats near the end of the playing song
         * @param endingDurationMs length of the playing song
         * @param beginning beats at the start of the next song
         * @param blendMs the blend length asked for; it is rounded to pairs of bars, and shortened
         *   when the last part of the song has no room for it. Songs in clashing keys get half of
         *   it, as their notes sound wrong together
         * @return null when the tempos are too far apart or there is no room at all
         */
        fun plan(
            ending: BeatGrid,
            endingDurationMs: Double,
            beginning: BeatGrid,
            blendMs: Double,
        ): DjTransition? {
            val tempoRatio = tempoRatio(ending.bpm, beginning.bpm) ?: return null
            val isSameTempo = abs(ending.bpm / beginning.bpm - tempoRatio) < 1e-9

            var inBeat = 0
            while (beginning.beatMs(inBeat) < beginning.audibleStartMs) inBeat++

            val firstBeat = ceil((earliestStartMs(endingDurationMs) - ending.firstBeatMs) / ending.periodMs).toInt().coerceAtLeast(0)
            val barMs = ending.periodMs * BeatGrid.BEATS_PER_BAR
            val keysClash = ending.key != null && beginning.key != null && !ending.key.fits(beginning.key)
            val wantedPairs = ((if (keysClash) blendMs / 2 else blendMs) / barMs / 2).roundToInt()
            for (bars in (wantedPairs downTo 1).map { it * 2 } + 1) {
                val beats = bars * BeatGrid.BEATS_PER_BAR
                val lastBeat = floor((ending.audibleEndMs - ending.firstBeatMs) / ending.periodMs).toInt() - beats
                val onTheBar =
                    (firstBeat..lastBeat).filter {
                        !isSameTempo || ending.beatInBar(it) == beginning.beatInBar(inBeat)
                    }
                if (onTheBar.isEmpty()) continue
                val moments = loudEnough(ending, onTheBar, beats)

                fun clarity(beat: Int) = (beat until beat + beats).sumOf { (ending.strengths.getOrNull(it) ?: 0f).toDouble() }
                val clearest = moments.maxOf(::clarity)
                // The later the better, so as little as possible of the song is lost.
                val outBeat = moments.last { clarity(it) >= clearest * CLEAR_ENOUGH }
                val outMs = ending.beatMs(outBeat)
                val inMs = beginning.beatMs(inBeat)
                val durationMs = bars * barMs
                val (playingBassCut, nextBassCut) =
                    if (bars == 1) null to null else bassSwap(ending, beginning, outMs, inMs, durationMs, tempoRatio)
                return DjTransition(
                    outMs = outMs,
                    inMs = inMs,
                    durationMs = durationMs,
                    tempoRatio = tempoRatio,
                    beatMs = minOf(ending.periodMs, beginning.periodMs / tempoRatio),
                    playingLoudness = ending.loudness,
                    nextLoudness = beginning.loudness,
                    playingBassCut = playingBassCut,
                    nextBassCut = nextBassCut,
                )
            }
            return null
        }

        /**
         * The basses of two songs at once sound muddy, so only one plays at a time: they change
         * places within the last beat of the first half. A song keeps its bass where the other one
         * has hardly any, or there would be none at all.
         */
        private fun bassSwap(
            ending: BeatGrid,
            beginning: BeatGrid,
            outMs: Double,
            inMs: Double,
            durationMs: Double,
            tempoRatio: Double,
        ): Pair<BassCut?, BassCut?> {
            val playing = ending.loudness ?: return null to null
            val next = beginning.loudness ?: return null to null
            val half = durationMs / 2
            val halfOfNext = half * tempoRatio
            val playingFirst = playing.bassShare(outMs, outMs + half)
            val playingSecond = playing.bassShare(outMs + half, outMs + durationMs)
            val nextFirst = next.bassShare(inMs, inMs + halfOfNext)
            val nextSecond = next.bassShare(inMs + halfOfNext, inMs + 2 * halfOfNext)
            val beat = ending.periodMs
            return Pair(
                BassCut(outMs + half - beat, outMs + half, before = 0.0, after = 1.0)
                    .takeIf { nextSecond > playingSecond * LITTLE_BASS },
                BassCut(inMs + halfOfNext - beat * tempoRatio, inMs + halfOfNext, before = 1.0, after = 0.0)
                    .takeIf { playingFirst > nextFirst * LITTLE_BASS },
            )
        }

        /** Leaves out the moments at which the playing song has already faded away. */
        private fun loudEnough(
            ending: BeatGrid,
            moments: List<Int>,
            beats: Int,
        ): List<Int> {
            val loudness = ending.loudness ?: return moments
            // The last quarter doesn't matter, as the song is hardly heard by then.
            val quietest = moments.associateWith { beat -> (0..3).minOf { loudness.at(ending.beatMs(beat + beats * it / 4)) } }
            val enough = minOf(quietest.values.max(), loudness.usual) * LOUD_ENOUGH
            return moments.filter { quietest.getValue(it) >= enough }
        }
    }
}
