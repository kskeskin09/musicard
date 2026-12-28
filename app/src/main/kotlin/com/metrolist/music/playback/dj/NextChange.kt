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

        /** The last part of the song has no room for a bar of the next one. */
        data object NoRoom : Reason

        /** The song is already past the moment, mostly because the user jumped ahead. */
        data object MomentOver : Reason

        /** The songs weren't loaded far enough before the change. */
        data object NotLoaded : Reason

        /** The end of the playing song isn't stored and could not be loaded for measuring. */
        data object EndNotLoaded : Reason

        /** The same for the start of the next song. */
        data object StartNotLoaded : Reason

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
         * @param reachableFromMs earliest moment in the playing song that can still be reached
         * @param triedLoading whether missing parts were loaded, so waiting for them has no use
         */
        fun of(
            ending: SongBeatReader.Reading?,
            beginning: SongBeatReader.Reading?,
            durationMs: Double,
            blendMs: Double,
            reachableFromMs: Double,
            triedLoading: Boolean = false,
        ): ChangePlan {
            if (ending == null || beginning == null) {
                if (!triedLoading) return ChangePlan(NextChange.Checking)
                return normal(if (ending == null) NextChange.Reason.EndNotLoaded else NextChange.Reason.StartNotLoaded)
            }
            ending.error?.let { return normal(NextChange.Reason.Unreadable(it)) }
            beginning.error?.let { return normal(NextChange.Reason.Unreadable(it)) }
            val outGrid = ending.grid ?: return normal(NextChange.Reason.NoBeatAtEnd)
            val inGrid = beginning.grid ?: return normal(NextChange.Reason.NoBeatAtStart)
            if (DjTransition.tempoRatio(outGrid.bpm, inGrid.bpm) == null) {
                return normal(NextChange.Reason.TemposApart(outGrid.bpm.roundToInt(), inGrid.bpm.roundToInt()))
            }
            val transition =
                DjTransition.plan(outGrid, durationMs, inGrid, blendMs)
                    ?: return normal(NextChange.Reason.NoRoom)
            if (transition.outMs < reachableFromMs) return normal(NextChange.Reason.MomentOver)
            return ChangePlan(NextChange.Blend(transition.outMs.toLong()), transition)
        }

        private fun normal(reason: NextChange.Reason) = ChangePlan(NextChange.Normal(reason))
    }
}
