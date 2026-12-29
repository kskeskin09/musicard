/**
 * Musicard (C) 2026, based on Metrolist
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.playback.dj

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin

class SongKeyTest {
    /** Plays the chords, each a list of semitones above C, for two seconds each. */
    private fun keyOf(vararg chords: List<Int>): SongKey? {
        val rate = 44_100
        val finder = SongKey.Finder(rate)
        repeat(3) {
            for (chord in chords) {
                finder.add(
                    FloatArray(rate * 2) { i ->
                        chord.sumOf { note -> sin(2 * PI * 261.6256 * 2.0.pow(note / 12.0) * i / rate) }.toFloat() * 0.1f
                    },
                )
            }
        }
        return finder.finish()
    }

    @Test
    fun findsTheKey() {
        val cMajor = arrayOf(listOf(0, 4, 7), listOf(5, 9, 12), listOf(7, 11, 14), listOf(0, 4, 7))
        assertEquals(SongKey(0), keyOf(*cMajor))
        // Two semitones up is D major, two steps around the circle.
        assertEquals(SongKey(2), keyOf(*cMajor.map { chord -> chord.map { it + 2 } }.toTypedArray()))
        // A minor has the notes of C major.
        assertEquals(SongKey(0), keyOf(listOf(-3, 0, 4), listOf(2, 5, 9), listOf(4, 7, 11), listOf(-3, 0, 4)))
    }

    @Test
    fun silenceHasNoKey() {
        assertNull(SongKey.Finder(44_100).also { it.add(FloatArray(441_000)) }.finish())
    }

    @Test
    fun neighboursFit() {
        assertTrue(SongKey(0).fits(SongKey(0)))
        assertTrue(SongKey(0).fits(SongKey(11)))
        assertTrue(SongKey(4).fits(SongKey(5)))
        assertFalse(SongKey(0).fits(SongKey(2)))
        assertFalse(SongKey(1).fits(SongKey(7)))
    }
}
