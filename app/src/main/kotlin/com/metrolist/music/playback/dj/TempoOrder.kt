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
 * @param startBpm tempo of the song before the first one, null when it has none
 * @param songs the tempos of the songs to sort, null where unknown
 * @return indices into [songs]
 */
internal fun tempoOrder(
    startBpm: Double?,
    songs: List<Tempo?>,
    random: Random = Random,
): List<Int> {
    val known = songs.indices.filter { songs[it]?.bpm != null }
    val unknown = songs.indices.filter { songs[it] == null }
    val beatless = songs.indices.filter { songs[it] != null && songs[it]?.bpm == null }
    if (known.isEmpty()) return unknown + beatless

    val graph = TempoGraph(startBpm, known.map { songs[it]!!.bpm!! })
    val best =
        (0 until ATTEMPTS)
            .map { graph.walk(random, carefulness = it.toFloat() / (ATTEMPTS - 1)) }
            .maxWith(compareBy({ it.fittingPairs }, { it.firstRun }))
    val order = best.order.map { known[it] }
    return order.take(best.firstRun) + unknown + order.drop(best.firstRun) + beatless
}

private class Walk(
    val order: List<Int>,
    val fittingPairs: Int,
    val firstRun: Int,
)

private class TempoGraph(
    startBpm: Double?,
    bpms: List<Double>,
) {
    private val size = bpms.size
    private val fits = Array(size) { a -> BooleanArray(size) { b -> a != b && DjTransition.tempoRatio(bpms[a], bpms[b]) != null } }
    private val fitsStart = BooleanArray(size) { startBpm != null && DjTransition.tempoRatio(startBpm, bpms[it]) != null }

    /** Songs that can reach each other through fitting songs share a group number. */
    private val group = groups()

    /** @param carefulness how often the song with the fewest other options is taken, from 0 to 1 */
    fun walk(
        random: Random,
        carefulness: Float,
    ): Walk {
        val left = (0 until size).toMutableSet()
        val options = IntArray(size) { song -> fits[song].count { it } }
        val leftInGroup = IntArray(size)
        for (song in 0 until size) leftInGroup[group[song]]++

        val order = ArrayList<Int>(size)
        var fittingPairs = 0
        var firstRun = -1
        while (left.isNotEmpty()) {
            val previous = order.lastOrNull()
            val fitting = left.filter { if (previous == null) fitsStart[it] else fits[previous][it] }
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
            order.add(next)
            left.remove(next)
            leftInGroup[group[next]]--
            for (song in left) if (fits[song][next]) options[song]--
        }
        return Walk(order, fittingPairs, if (firstRun < 0) size else firstRun)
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
