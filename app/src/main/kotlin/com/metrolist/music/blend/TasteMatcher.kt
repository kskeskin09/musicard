/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.blend

import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Something both listeners have in their lists, with its place in each (1 = most played). */
data class SharedRank(
    val key: Int,
    val first: Int,
    val second: Int,
)

data class SharedGenre(
    val key: Int,
    val first: Int,
    val second: Int,
)

data class TasteMatch(
    val percent: Int,
    val songs: List<SharedRank>,
    val artists: List<SharedRank>,
    val genres: List<SharedGenre>,
    /** Index of the part of the day both listen in most (night, morning, afternoon, evening). */
    val dayPart: Int?,
)

/**
 * Compares two taste profiles. Swapping the two gives the same result, so both friends see the
 * same percentage when each scans the other's code.
 */
object TasteMatcher {
    private const val ARTIST_WEIGHT = 0.45
    private const val SONG_WEIGHT = 0.25
    private const val GENRE_WEIGHT = 0.25
    private const val TIME_WEIGHT = 0.05

    fun match(
        a: TasteProfile,
        b: TasteProfile,
    ): TasteMatch {
        val songs = shared(a.songKeys, b.songKeys)
        val artists = shared(a.artistKeys, b.artistKeys)
        val genresA = a.genres.associate { it.key to it.percent }
        val genresB = b.genres.associate { it.key to it.percent }
        val genres =
            (genresA.keys intersect genresB.keys)
                .map { SharedGenre(it, genresA.getValue(it), genresB.getValue(it)) }
                .sortedWith(compareByDescending<SharedGenre> { minOf(it.first, it.second) }.thenByDescending { it.first + it.second }.thenBy { it.key })

        var score = 0.0
        var weight = 0.0

        fun add(
            part: Double,
            partWeight: Double,
        ) {
            score += part.coerceIn(0.0, 1.0) * partWeight
            weight += partWeight
        }
        // Even close friends share only a few of their top songs, so a small overlap already
        // counts for a lot: the curve rises quickly and then flattens.
        add(overlap(artists, minOf(a.artistKeys.size, b.artistKeys.size)).pow(0.5), ARTIST_WEIGHT)
        add(overlap(songs, minOf(a.songKeys.size, b.songKeys.size)).pow(0.4), SONG_WEIGHT)
        // Genres are looked up online and can still be missing; then the rest decides.
        if (genresA.isNotEmpty() && genresB.isNotEmpty()) {
            val common = genres.sumOf { minOf(it.first, it.second) }
            val total = minOf(genresA.values.sum(), genresB.values.sum()).coerceAtLeast(1)
            add(common.toDouble() / total, GENRE_WEIGHT)
        }
        val time = List(4) { minOf(a.dayParts.getOrElse(it) { 0 }, b.dayParts.getOrElse(it) { 0 }) }
        add(time.sum() / 100.0, TIME_WEIGHT)

        return TasteMatch(
            percent = (score / weight * 100).roundToInt().coerceIn(1, 100),
            songs = songs,
            artists = artists,
            genres = genres,
            dayPart = time.indices.maxByOrNull { time[it] }?.takeIf { time[it] > 0 },
        )
    }

    /** What is in both lists, the ones both rank high first (3rd and 4th beats 1st and 17th). */
    private fun shared(
        a: List<Int>,
        b: List<Int>,
    ): List<SharedRank> {
        val rankB = b.withIndex().reversed().associate { (i, key) -> key to i + 1 }
        return a
            .withIndex()
            .distinctBy { it.value }
            .mapNotNull { (i, key) -> rankB[key]?.let { SharedRank(key, i + 1, it) } }
            .sortedWith(compareBy({ maxOf(it.first, it.second) }, { it.first + it.second }, { it.key }))
    }

    /** 0 = nothing in common, 1 = the shorter list is fully shared in the same order. */
    private fun overlap(
        shared: List<SharedRank>,
        size: Int,
    ): Double {
        if (size == 0) return 0.0
        fun value(rank: Int) = 1 / sqrt(rank.toDouble())
        return shared.sumOf { value(maxOf(it.first, it.second)) } / (1..size).sumOf(::value)
    }

    /**
     * The order of the shared playlist: songs both listen to, then one from me, one from the
     * friend and one new suggestion in turn. Runs until every list is empty or [limit] is reached.
     */
    fun <T> arrange(
        both: List<T>,
        mine: List<T>,
        friend: List<T>,
        suggested: List<T>,
        limit: Int,
    ): List<T> {
        val queues = listOf(friend, mine, suggested).map { ArrayDeque(it) }
        val result = both.take(limit).toMutableList()
        while (result.size < limit && queues.any { it.isNotEmpty() }) {
            queues.forEach { queue -> if (result.size < limit) queue.removeFirstOrNull()?.let(result::add) }
        }
        return result
    }
}
