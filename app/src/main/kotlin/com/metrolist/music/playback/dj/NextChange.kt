/**
 * Musicard (C) 2026, based on Metrolist
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.playback.dj

import kotlin.math.roundToInt

/** How tempo shuffle will go from the playing song to the next one. */
sealed interface NextChange {
    /** The beats of both songs aren't known yet. */
    data object Checking : NextChange

    /** The songs blend, starting at [atMs] in the playing one. */
    data class Blend(
        val atMs: Long,
    ) : NextChange

    /** The next song simply follows. */
    data class Normal(
        val reason: Reason,
    ) : NextChange

    sealed interface Reason {
        data class TemposApart(
            val playingBpm: Int,
            val nextBpm: Int,
        ) : Reason

        data object NoBeatAtEnd : Reason

        data object NoBeatAtStart : Reason

        /** The last part of the song is over, or has no room for a bar of the next one. */
        data object NoRoom : Reason

        /** The songs weren't loaded far enough before the change. */
        data object NotLoaded : Reason

        data class Unreadable(
            val error: String,
        ) : Reason

        /** The next song wasn't ready to play at the planned moment. */
        data object NotReady : Reason

        /** The queue, the speed or something else changed at the planned moment. */
        data object Interrupted : Reason
    }
}

/** What to do with two songs: the plan of their blend, and how to tell the user. */
class ChangePlan(
    val change: NextChange,
    val transition: DjTransition? = null,
) {
    companion object {
        /**
         * @param ending what was found at the end of the playing song; null when it can't be read yet
         * @param beginning the same for the start of the next song
         * @param notBeforeMs earliest moment in the playing song that can still be reached
         */
        fun of(
            ending: SongBeatReader.Reading?,
            beginning: SongBeatReader.Reading?,
            durationMs: Double,
            blendMs: Double,
            notBeforeMs: Double,
        ): ChangePlan {
            if (ending == null || beginning == null) return ChangePlan(NextChange.Checking)
            ending.error?.let { return normal(NextChange.Reason.Unreadable(it)) }
            beginning.error?.let { return normal(NextChange.Reason.Unreadable(it)) }
            val outGrid = ending.grid ?: return normal(NextChange.Reason.NoBeatAtEnd)
            val inGrid = beginning.grid ?: return normal(NextChange.Reason.NoBeatAtStart)
            if (DjTransition.tempoRatio(outGrid.bpm, inGrid.bpm) == null) {
                return normal(NextChange.Reason.TemposApart(outGrid.bpm.roundToInt(), inGrid.bpm.roundToInt()))
            }
            val transition =
                DjTransition.plan(outGrid, durationMs, inGrid, blendMs, notBeforeMs)
                    ?: return normal(NextChange.Reason.NoRoom)
            return ChangePlan(NextChange.Blend(transition.outMs.toLong()), transition)
        }

        private fun normal(reason: NextChange.Reason) = ChangePlan(NextChange.Normal(reason))
    }
}
