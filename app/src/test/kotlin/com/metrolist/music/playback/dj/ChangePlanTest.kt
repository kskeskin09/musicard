package com.metrolist.music.playback.dj

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ChangePlanTest {
    private fun ending(bpm: Double) =
        SongBeatReader.Reading(BeatGrid(60_000 / bpm, 150_200.0, 1, 150_000.0, 194_000.0, List(200) { 1f }))

    private fun beginning(bpm: Double) = SongBeatReader.Reading(BeatGrid(60_000 / bpm, 90.0, 2, 300.0, 45_000.0))

    private fun plan(
        ending: SongBeatReader.Reading?,
        beginning: SongBeatReader.Reading?,
        reachableFromMs: Double = 0.0,
        triedLoading: Boolean = false,
    ) = ChangePlan.of(ending, beginning, 195_000.0, 8_000.0, reachableFromMs, triedLoading)

    @Test
    fun blendsSongsOfTheSameTempo() {
        val plan = plan(ending(120.0), beginning(125.0))
        assertEquals(NextChange.Blend(plan.transition!!.outMs.toLong()), plan.change)
    }

    @Test
    fun aMomentThatWasSkippedIsNotReplacedByALaterOne() {
        val moment = plan(ending(120.0), beginning(120.0)).transition!!.outMs
        assertNotNull(plan(ending(120.0), beginning(120.0), reachableFromMs = moment).transition)
        val late = plan(ending(120.0), beginning(120.0), reachableFromMs = moment + 1)
        assertNull(late.transition)
        assertEquals(NextChange.Normal(NextChange.Reason.MomentOver), late.change)
    }

    @Test
    fun tellsWhyThereIsNoBlend() {
        val noBeat = SongBeatReader.Reading(null)
        fun reason(plan: ChangePlan) = (plan.change as NextChange.Normal).reason.also { assertNull(plan.transition) }

        assertEquals(NextChange.Checking, plan(ending(120.0), null).change)
        assertEquals(NextChange.Checking, plan(null, beginning(120.0)).change)
        assertEquals(NextChange.Reason.EndNotLoaded, reason(plan(null, null, triedLoading = true)))
        assertEquals(NextChange.Reason.StartNotLoaded, reason(plan(ending(120.0), null, triedLoading = true)))
        assertEquals(NextChange.Reason.TemposApart(98, 124), reason(plan(ending(98.0), beginning(124.0))))
        assertEquals(NextChange.Reason.NoBeatAtEnd, reason(plan(noBeat, beginning(120.0))))
        assertEquals(NextChange.Reason.NoBeatAtStart, reason(plan(ending(120.0), noBeat)))
        assertEquals(
            NextChange.Reason.Unreadable("CodecException"),
            reason(plan(ending(120.0), SongBeatReader.Reading(null, "CodecException"))),
        )
    }
}
