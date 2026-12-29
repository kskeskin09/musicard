/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.playback.dj

import com.metrolist.music.playback.dj.SongTempos.Tempo
import kotlin.random.Random

/**
 * Finds an order in which as many songs as possible fit the tempo of the one before them. The ones
 * that fit nothing come last, and songs with a still unknown tempo wait behind the first run.
 *
 * Finding the very best order is not feasible for a long queue, so several random walks are tried
 * and the one with the most fitting pairs wins. That also makes every shuffle different.
 *
 * Among orders with equally many fitting tempos, the one with more fitting keys wins.
 *
 * @param start tempo of the song before the first one
 * @param songs the tempos of the songs to sort, null where unknown
 * @return indices into [songs]
 */
internal fun tempoOrder(
    start: Tempo?,
    songs: List<Tempo?>,
    random: Random = Random,
): List<Int> {
    val known = songs.indices.filter { songs[it]?.bpm != null }
    val unknown = songs.indices.filter { songs[it] == null }
    val beatless = songs.indices.filter { songs[it] != null && songs[it]?.bpm == null }
    if (known.isEmpty()) return unknown + beatless

    val graph = TempoGraph(start, known.map { songs[it]!! })
    val best =
        (0 until ATTEMPTS)
            .map { graph.walk(random, carefulness = it.toFloat() / (ATTEMPTS - 1), mindsKeys = it % 2 == 0) }
            .maxWith(compareBy({ it.fittingPairs }, { it.firstRun }, { it.fittingKeys }))
    val order = best.order.map { known[it] }
    return order.take(best.firstRun) + unknown + order.drop(best.firstRun) + beatless
}

private class Walk(
    val order: List<Int>,
    val fittingPairs: Int,
    val firstRun: Int,
    val fittingKeys: Int,
)

private class TempoGraph(
    private val start: Tempo?,
    private val songs: List<Tempo>,
) {
    private val size = songs.size
    private val fits = Array(size) { a -> BooleanArray(size) { b -> a != b && tempoFits(songs[a], songs[b]) } }
    private val fitsStart = BooleanArray(size) { tempoFits(start, songs[it]) }

    private fun tempoFits(
        a: Tempo?,
        b: Tempo,
    ) = a?.bpm != null && b.bpm != null && DjTransition.tempoRatio(a.bpm, b.bpm) != null

    private fun keyFits(
        a: Tempo?,
        b: Tempo,
    ) = a?.key != null && b.key != null && a.key.fits(b.key)

    /** Songs that can reach each other through fitting songs share a group number. */
    private val group = groups()

    /**
     * @param carefulness how often the song with the fewest other options is taken, from 0 to 1
     * @param mindsKeys whether songs in a fitting key go first
     */
    fun walk(
        random: Random,
        carefulness: Float,
        mindsKeys: Boolean,
    ): Walk {
        val left = (0 until size).toMutableSet()
        val options = IntArray(size) { song -> fits[song].count { it } }
        val leftInGroup = IntArray(size)
        for (song in 0 until size) leftInGroup[group[song]]++

        val order = ArrayList<Int>(size)
        var fittingPairs = 0
        var fittingKeys = 0
        var firstRun = -1
        while (left.isNotEmpty()) {
            val previous = order.lastOrNull()
            val before = if (previous == null) start else songs[previous]
            val inTempo = left.filter { if (previous == null) fitsStart[it] else fits[previous][it] }
            val inKey = inTempo.filter { keyFits(before, songs[it]) }
            val fitting = if (mindsKeys && inKey.isNotEmpty()) inKey else inTempo
            val next =
                if (fitting.isNotEmpty()) {
                    fittingPairs++
                    if (random.nextFloat() < carefulness) fewestOptions(fitting, options, random) else fitting.random(random)
                } else {
                    if (firstRun < 0) firstRun = order.size
                    // A break is needed anyway: go on where most songs still fit each other.
                    val most = left.maxOf { leftInGroup[group[it]] }
                    fewestOptions(left.filter { leftInGroup[group[it]] == most }, options, random)
                }
            if (next in inKey) fittingKeys++
            order.add(next)
            left.remove(next)
            leftInGroup[group[next]]--
            for (song in left) if (fits[song][next]) options[song]--
        }
        return Walk(order, fittingPairs, if (firstRun < 0) size else firstRun, fittingKeys)
    }

    private fun fewestOptions(
        songs: List<Int>,
        options: IntArray,
        random: Random,
    ): Int {
        val fewest = songs.minOf { options[it] }
        return songs.filter { options[it] == fewest }.random(random)
    }

    private fun groups(): IntArray {
        val group = IntArray(size) { -1 }
        for (first in 0 until size) {
            if (group[first] >= 0) continue
            val queue = ArrayDeque(listOf(first))
            group[first] = first
            while (queue.isNotEmpty()) {
                val song = queue.removeFirst()
                for (other in 0 until size) {
                    if (group[other] < 0 && (fits[song][other] || fits[other][song])) {
                        group[other] = first
                        queue.add(other)
                    }
                }
            }
        }
        return group
    }
}

private const val ATTEMPTS = 24
