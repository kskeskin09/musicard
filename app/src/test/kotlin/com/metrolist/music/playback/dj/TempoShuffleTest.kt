package com.metrolist.music.playback.dj

import com.metrolist.music.playback.dj.SongTempos.Part
import com.metrolist.music.playback.dj.SongTempos.Tempo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import kotlin.random.Random

class TempoShuffleTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun remembersTemposAcrossRestarts() {
        val file = folder.root.resolve("tempos.txt")
        SongTempos(file).apply {
            put("-abc_123", Part.BEGINNING, 121.98)
            put("-abc_123", Part.ENDING, 124.5)
            put("noBeat", Part.BEGINNING, null)
        }
        file.appendText("half a li")

        val reopened = SongTempos(file)
        assertEquals(Tempo(121.98), reopened.get("-abc_123", Part.BEGINNING))
        assertEquals(Tempo(124.5), reopened.get("-abc_123", Part.ENDING))
        assertEquals(Tempo(null), reopened.get("noBeat", Part.BEGINNING))
        assertNull(reopened.get("noBeat", Part.ENDING))
    }

    @Test
    fun remembersKeysAndAddsThemToOlderFindings() {
        val file = folder.root.resolve("tempos.txt")
        file.writeText("old\tBEGINNING\t120.0\n")
        SongTempos(file).apply {
            put("old", Part.BEGINNING, 120.0, SongKey(3))
            put("new", Part.BEGINNING, 100.0, SongKey(11))
        }
        val reopened = SongTempos(file)
        assertEquals(Tempo(120.0, SongKey(3)), reopened.get("old", Part.BEGINNING))
        assertEquals(Tempo(100.0, SongKey(11)), reopened.get("new", Part.BEGINNING))
    }

    @Test
    fun prefersFittingKeysButNeverOverTempos() {
        val songs = List(40) { Tempo(80 + Random(it).nextDouble() * 60, SongKey(it % 12)) }
        val start = Tempo(110.0, SongKey(0))

        fun order(songs: List<Tempo>) = tempoOrder(start, songs, Random(5)).map { songs[it] }

        fun fittingKeys(order: List<Tempo>) = (listOf(start) + order).zipWithNext().count { (a, b) -> a.key!!.fits(b.key!!) }
        val withKeys = order(songs)
        val keyOf = songs.associate { it.bpm to it.key }
        val withoutKeys = order(songs.map { Tempo(it.bpm) }).map { Tempo(it.bpm, keyOf[it.bpm]) }
        assertTrue(fittingPairs(110.0, withKeys.map { it.bpm!! }) >= fittingPairs(110.0, withoutKeys.map { it.bpm!! }))
        assertTrue(fittingKeys(withKeys) > fittingKeys(withoutKeys))
    }

    @Test
    fun knowsWhichTemposFit() {
        assertNotNull(DjTransition.tempoRatio(120.0, 126.0))
        assertNotNull(DjTransition.tempoRatio(85.0, 172.0))
        assertNull(DjTransition.tempoRatio(120.0, 100.0))
    }

    private fun fittingPairs(
        start: Double,
        tempos: List<Double>,
    ) = (listOf(start) + tempos).zipWithNext().count { (a, b) -> DjTransition.tempoRatio(a, b) != null }

    @Test
    fun linksAsManySongsAsPossible() {
        val tempos = List(120) { 80 + Random(it).nextDouble() * 60 }
        val order = tempoOrder(Tempo(110.0), tempos.map { Tempo(it) }, Random(3))
        assertEquals(tempos.indices.toSet(), order.toSet())
        assertEquals(tempos.size, order.size)
        assertTrue(fittingPairs(110.0, order.map { tempos[it] }) >= 118)
        assertTrue(fittingPairs(110.0, tempos) < 60)
    }

    @Test
    fun measuresOnlySoManySongsAhead() {
        assertTrue(shouldMeasureMore(settled = 29, found = 29, songsAhead = 30))
        assertFalse(shouldMeasureMore(settled = 30, found = 30, songsAhead = 30))
        // Misfits never stop it for good: one new song during every song.
        assertTrue(shouldMeasureMore(settled = 30, found = 0, songsAhead = 30))
        assertFalse(shouldMeasureMore(settled = 30, found = 1, songsAhead = 30))
    }

    @Test
    fun putsMisfitsLast() {
        val tempos = listOf(Tempo(150.0), Tempo(null), Tempo(121.0), Tempo(100.0), null, Tempo(126.0), Tempo(118.0), Tempo(103.0))
        val order = tempoOrder(Tempo(120.0), tempos, Random(1))
        assertEquals(setOf(2, 5, 6), order.take(3).toSet())
        // Then the unknown one, the pair that fits each other, and the ones that fit nothing.
        assertEquals(4, order[3])
        assertEquals(setOf(3, 7), order.subList(4, 6).toSet())
        assertEquals(listOf(0, 1), order.takeLast(2))
    }

    @Test
    fun givesADifferentOrderEachTime() {
        val tempos = List(30) { Tempo(115.0 + it % 10) }
        assertNotEquals(tempoOrder(Tempo(120.0), tempos, Random(1)), tempoOrder(Tempo(120.0), tempos, Random(2)))
    }

    @Test
    fun sortsALongQueueQuickly() {
        val tempos = List(300) { Tempo(70 + Random(it).nextDouble() * 110) }
        val started = System.nanoTime()
        tempoOrder(Tempo(120.0), tempos)
        assertTrue(System.nanoTime() - started < 3_000_000_000)
    }
}
