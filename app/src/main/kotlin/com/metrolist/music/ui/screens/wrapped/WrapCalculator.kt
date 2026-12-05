/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.ui.screens.wrapped

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime

data class WrapSong(
    val id: String,
    val title: String,
    val artistNames: String,
    val thumbnailUrl: String?,
    val durationSec: Int,
)

data class WrapArtistRef(
    val id: String,
    val name: String,
    val thumbnailUrl: String?,
)

/** What Wrap needs to know about a song that was played. */
data class WrapSongInput(
    val song: WrapSong,
    val artists: List<WrapArtistRef>,
    val albumId: String?,
    val albumTitle: String?,
    val albumThumbnailUrl: String?,
)

data class WrapPlay(
    val songId: String,
    val time: LocalDateTime,
    val playMs: Long,
)

data class RankedSong(
    val song: WrapSong,
    val plays: Int,
    val ms: Long,
)

data class RankedArtist(
    val artist: WrapArtistRef,
    val ms: Long,
    val distinctSongs: Int,
    val songs: List<RankedSong>,
)

data class RankedAlbum(
    val id: String,
    val title: String,
    val artistName: String,
    val thumbnailUrl: String?,
    val ms: Long,
    val songs: List<RankedSong>,
)

data class GenreShare(
    val name: String,
    val percent: Int,
)

data class WrapStreak(
    val days: Int,
    val start: LocalDate?,
    val end: LocalDate?,
)

enum class WrapSeason(val months: Set<Int>) {
    WINTER(setOf(12, 1, 2)),
    SPRING(setOf(3, 4, 5)),
    SUMMER(setOf(6, 7, 8)),
    AUTUMN(setOf(9, 10, 11)),
}

enum class ListenerTrait(val emoji: String, val isTime: Boolean) {
    NIGHT_OWL("🦉", true),
    EARLY_BIRD("🌅", true),
    WEEKENDER("🎉", true),
    EXPLORER("🧭", false),
    LOYAL_FAN("💜", false),
    REPEATER("🔁", false),
    MARATHONER("🏃", false),
    STEADY("📅", false),
    GENRE_TRAVELER("🌍", false),
    MUSIC_LOVER("🎧", false),
}

/**
 * A trait and how strongly it shows. [score] is the measured value divided by the trait's
 * threshold, so 1.0 means "just made it". [value] is the measured number shown to the user.
 */
data class TraitResult(
    val trait: ListenerTrait,
    val score: Double,
    val value: Double,
)

/** The listener type: one trait, or a time-of-day trait combined with another ([combined]). */
data class ListenerProfile(
    val primary: TraitResult,
    val secondary: TraitResult?,
    val combined: Boolean,
)

data class WrapStats(
    val year: Int,
    val totalMs: Long,
    val plays: Int,
    val distinctSongs: Int,
    val distinctArtists: Int,
    val averageDailyMs: Long,
    val firstDataDay: LocalDate?,
    val topDay: LocalDate?,
    val topDayMs: Long,
    val topSongs: List<RankedSong>,
    val topArtists: List<RankedArtist>,
    val topAlbums: List<RankedAlbum>,
    val hourMs: List<Long>,
    val weekdayMs: List<Long>,
    val peakHourStart: Int?,
    val peakHourSongs: List<RankedSong>,
    val favoriteWeekday: DayOfWeek?,
    val monthMs: List<Long>,
    val peakMonth: Int?,
    val peakMonthSongs: List<RankedSong>,
    val longestStreak: WrapStreak,
    val seasonSongs: Map<WrapSeason, RankedSong>,
    val newSongs: Int,
    val newArtists: Int,
    val newSongPercent: Int,
    val newSongsRanked: List<RankedSong>,
    val discoveryFirstPlayed: LocalDate?,
    val firstSong: WrapSong?,
    val firstSongTime: LocalDateTime?,
    val likedCount: Int,
    val genres: List<GenreShare>,
    val genreCount: Int,
    val topGenreSongs: List<RankedSong>,
    val traits: List<TraitResult>,
    val listener: ListenerProfile,
    val listenerSongs: List<RankedSong>,
) {
    val isEmpty: Boolean get() = plays == 0
}

object WrapCalculator {
    private val NIGHT_HOURS = setOf(22, 23, 0, 1, 2, 3)
    private val EARLY_HOURS = setOf(5, 6, 7, 8, 9)
    private val WEEKEND = setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY)

    const val NIGHT_SHARE = 0.35
    const val EARLY_SHARE = 0.30
    const val WEEKEND_RATIO = 2.0
    const val EXPLORER_SHARE = 0.50
    const val EXPLORER_MIN_NEW = 100
    const val LOYAL_SHARE = 0.50
    const val REPEATER_SHARE = 0.40
    const val MARATHON_HOURS = 6.0
    const val STEADY_DAYS = 60
    const val TRAVELER_MIN_GENRES = 8
    const val TRAVELER_MAX_SHARE = 0.30

    /**
     * @param plays every play of [year], any order.
     * @param firstPlayed the first play ever of each song (also from earlier years).
     * @param genresByArtist the genre of each artist id, where known.
     * @param today the last day counted for the daily average.
     */
    fun calculate(
        year: Int,
        plays: List<WrapPlay>,
        songs: Map<String, WrapSongInput>,
        firstPlayed: Map<String, LocalDateTime>,
        likedCount: Int,
        genresByArtist: Map<String, String>,
        today: LocalDate,
    ): WrapStats {
        val valid = plays.filter { it.songId in songs && it.time.year == year }.sortedBy { it.time }
        val totalMs = valid.sumOf { it.playMs }

        fun rank(subset: List<WrapPlay>): List<RankedSong> =
            subset
                .groupBy { it.songId }
                .map { (id, list) -> RankedSong(songs.getValue(id).song, list.size, list.sumOf { it.playMs }) }
                .sortedWith(compareByDescending<RankedSong> { it.plays }.thenByDescending { it.ms })

        val topSongsAll = rank(valid)

        // Artists: every artist of a song gets the song's time, as the Stats screen does.
        val artistMs = HashMap<String, Long>()
        val artistRefs = HashMap<String, WrapArtistRef>()
        val artistPlays = HashMap<String, MutableList<WrapPlay>>()
        for (play in valid) {
            for (artist in songs.getValue(play.songId).artists) {
                artistMs[artist.id] = (artistMs[artist.id] ?: 0L) + play.playMs
                artistRefs.putIfAbsent(artist.id, artist)
                artistPlays.getOrPut(artist.id) { mutableListOf() }.add(play)
            }
        }
        val artistsRanked = artistMs.entries.sortedByDescending { it.value }
        val topArtists =
            artistsRanked.take(5).map { (id, ms) ->
                val ranked = rank(artistPlays.getValue(id))
                RankedArtist(artistRefs.getValue(id), ms, ranked.size, ranked)
            }

        val albumPlays = valid.groupBy { songs.getValue(it.songId).albumId }.filterKeys { it != null }
        val topAlbums =
            albumPlays.entries
                .map { (id, list) -> id!! to list }
                .sortedByDescending { (_, list) -> list.sumOf { it.playMs } }
                .take(5)
                .map { (id, list) ->
                    val ranked = rank(list)
                    val first = songs.getValue(ranked.first().song.id)
                    RankedAlbum(
                        id = id,
                        title = first.albumTitle ?: first.song.title,
                        artistName = first.artists.firstOrNull()?.name ?: first.song.artistNames,
                        thumbnailUrl = first.albumThumbnailUrl ?: first.song.thumbnailUrl,
                        ms = list.sumOf { it.playMs },
                        songs = ranked,
                    )
                }

        val hourMs = LongArray(24)
        val weekdayMs = LongArray(7)
        val monthMs = LongArray(12)
        val dayMs = HashMap<LocalDate, Long>()
        for (play in valid) {
            hourMs[play.time.hour] += play.playMs
            weekdayMs[play.time.dayOfWeek.value - 1] += play.playMs
            monthMs[play.time.monthValue - 1] += play.playMs
            val day = play.time.toLocalDate()
            dayMs[day] = (dayMs[day] ?: 0L) + play.playMs
        }

        val peakHourStart =
            if (valid.isEmpty()) null else (0 until 24).maxByOrNull { hourMs[it] + hourMs[(it + 1) % 24] }
        val peakHourSongs =
            peakHourStart?.let { start ->
                val hours = setOf(start, (start + 1) % 24)
                rank(valid.filter { it.time.hour in hours })
            } ?: emptyList()
        val favoriteWeekday =
            if (valid.isEmpty()) null else DayOfWeek.of((0 until 7).maxBy { weekdayMs[it] } + 1)
        val peakMonth = if (valid.isEmpty()) null else (0 until 12).maxBy { monthMs[it] } + 1
        val peakMonthSongs = peakMonth?.let { m -> rank(valid.filter { it.time.monthValue == m }) } ?: emptyList()

        val seasonSongs =
            WrapSeason.entries
                .mapNotNull { season ->
                    rank(valid.filter { it.time.monthValue in season.months }).firstOrNull()?.let { season to it }
                }.toMap()

        val firstDataDay = valid.firstOrNull()?.time?.toLocalDate()
        val lastCountedDay = minOf(today, LocalDate.of(year, 12, 31))
        val countedDays =
            firstDataDay?.let { (lastCountedDay.toEpochDay() - it.toEpochDay() + 1).coerceAtLeast(1) } ?: 1
        val averageDailyMs = totalMs / countedDays

        val topDay = dayMs.maxByOrNull { it.value }

        val longestStreak = longestStreak(dayMs.keys)

        val yearStart = LocalDateTime.of(year, 1, 1, 0, 0)
        val newSongIds =
            topSongsAll.map { it.song.id }.filter { id -> firstPlayed[id]?.let { !it.isBefore(yearStart) } ?: true }.toSet()
        val newSongsRanked = topSongsAll.filter { it.song.id in newSongIds }
        val artistFirst = HashMap<String, LocalDateTime>()
        for ((id, input) in songs) {
            val first = firstPlayed[id] ?: continue
            for (artist in input.artists) {
                val current = artistFirst[artist.id]
                if (current == null || first.isBefore(current)) artistFirst[artist.id] = first
            }
        }
        val newArtists = artistMs.keys.count { id -> artistFirst[id]?.let { !it.isBefore(yearStart) } ?: true }
        val newSongPercent = if (topSongsAll.isEmpty()) 0 else newSongIds.size * 100 / topSongsAll.size
        val discoveryFirstPlayed = newSongsRanked.firstOrNull()?.let { firstPlayed[it.song.id]?.toLocalDate() }

        // Genres: weighted by listening time of the top artists that have a known genre.
        val genreWeights = HashMap<String, Long>()
        for ((id, ms) in artistsRanked.take(25)) {
            val genre = genresByArtist[id]?.takeIf { it.isNotBlank() } ?: continue
            genreWeights[genre] = (genreWeights[genre] ?: 0L) + ms
        }
        val genreTotal = genreWeights.values.sum()
        val genresSorted = genreWeights.entries.sortedByDescending { it.value }
        val genres =
            if (genreTotal == 0L) {
                emptyList()
            } else {
                genresSorted.take(5).map { GenreShare(it.key, (it.value * 100 / genreTotal).toInt()) }
            }
        val topGenreSongs =
            genresSorted.firstOrNull()?.key?.let { topGenre ->
                rank(valid.filter { play -> songs.getValue(play.songId).artists.any { genresByArtist[it.id] == topGenre } })
            } ?: emptyList()
        val maxGenreShare = if (genreTotal == 0L) 1.0 else genresSorted.first().value.toDouble() / genreTotal

        // Listener traits.
        val total = totalMs.toDouble().coerceAtLeast(1.0)
        val nightShare = NIGHT_HOURS.sumOf { hourMs[it] } / total
        val earlyShare = EARLY_HOURS.sumOf { hourMs[it] } / total
        val weekendMs = WEEKEND.sumOf { weekdayMs[it.value - 1] }
        val weekdayTotal = totalMs - weekendMs
        val weekendRatio =
            if (weekdayTotal <= 0L) (if (weekendMs > 0) 99.0 else 0.0) else weekendMs.toDouble() / weekdayTotal
        val newShare = if (topSongsAll.isEmpty()) 0.0 else newSongIds.size.toDouble() / topSongsAll.size
        val loyalShare = (artistsRanked.firstOrNull()?.value ?: 0L) / total
        val repeatShare = if (valid.isEmpty()) 0.0 else topSongsAll.take(10).sumOf { it.plays }.toDouble() / valid.size
        val dailyHours = averageDailyMs / 3_600_000.0

        val traits =
            if (valid.isEmpty()) {
                emptyList()
            } else {
                buildList {
                    add(TraitResult(ListenerTrait.NIGHT_OWL, nightShare / NIGHT_SHARE, nightShare))
                    add(TraitResult(ListenerTrait.EARLY_BIRD, earlyShare / EARLY_SHARE, earlyShare))
                    add(TraitResult(ListenerTrait.WEEKENDER, weekendRatio / WEEKEND_RATIO, weekendRatio))
                    add(
                        TraitResult(
                            ListenerTrait.EXPLORER,
                            if (newSongIds.size >= EXPLORER_MIN_NEW) newShare / EXPLORER_SHARE else 0.0,
                            newShare,
                        ),
                    )
                    add(TraitResult(ListenerTrait.LOYAL_FAN, loyalShare / LOYAL_SHARE, loyalShare))
                    add(TraitResult(ListenerTrait.REPEATER, repeatShare / REPEATER_SHARE, repeatShare))
                    add(TraitResult(ListenerTrait.MARATHONER, dailyHours / MARATHON_HOURS, dailyHours))
                    add(
                        TraitResult(
                            ListenerTrait.STEADY,
                            longestStreak.days.toDouble() / STEADY_DAYS,
                            longestStreak.days.toDouble(),
                        ),
                    )
                    if (genresSorted.size >= TRAVELER_MIN_GENRES && maxGenreShare <= TRAVELER_MAX_SHARE) {
                        add(
                            TraitResult(
                                ListenerTrait.GENRE_TRAVELER,
                                1.0 + (TRAVELER_MAX_SHARE - maxGenreShare),
                                genresSorted.size.toDouble(),
                            ),
                        )
                    }
                }.filter { it.score >= 1.0 }.sortedByDescending { it.score }
            }
        val listener = listenerProfile(traits)

        val listenerSongs =
            when (listener.primary.trait) {
                ListenerTrait.NIGHT_OWL -> rank(valid.filter { it.time.hour in NIGHT_HOURS })
                ListenerTrait.EARLY_BIRD -> rank(valid.filter { it.time.hour in EARLY_HOURS })
                ListenerTrait.WEEKENDER -> rank(valid.filter { it.time.dayOfWeek in WEEKEND })
                ListenerTrait.EXPLORER -> newSongsRanked
                ListenerTrait.LOYAL_FAN -> topArtists.firstOrNull()?.songs ?: emptyList()
                ListenerTrait.GENRE_TRAVELER -> topGenreSongs
                else -> topSongsAll
            }

        return WrapStats(
            year = year,
            totalMs = totalMs,
            plays = valid.size,
            distinctSongs = topSongsAll.size,
            distinctArtists = artistMs.size,
            averageDailyMs = averageDailyMs,
            firstDataDay = firstDataDay,
            topDay = topDay?.key,
            topDayMs = topDay?.value ?: 0L,
            topSongs = topSongsAll.take(100),
            topArtists = topArtists,
            topAlbums = topAlbums,
            hourMs = hourMs.toList(),
            weekdayMs = weekdayMs.toList(),
            peakHourStart = peakHourStart,
            peakHourSongs = peakHourSongs,
            favoriteWeekday = favoriteWeekday,
            monthMs = monthMs.toList(),
            peakMonth = peakMonth,
            peakMonthSongs = peakMonthSongs,
            longestStreak = longestStreak,
            seasonSongs = seasonSongs,
            newSongs = newSongIds.size,
            newArtists = newArtists,
            newSongPercent = newSongPercent,
            newSongsRanked = newSongsRanked,
            discoveryFirstPlayed = discoveryFirstPlayed,
            firstSong = valid.firstOrNull()?.let { songs.getValue(it.songId).song },
            firstSongTime = valid.firstOrNull()?.time,
            likedCount = likedCount,
            genres = genres,
            genreCount = genresSorted.size,
            topGenreSongs = topGenreSongs,
            traits = traits,
            listener = listener,
            listenerSongs = listenerSongs,
        )
    }

    fun listenerProfile(qualifying: List<TraitResult>): ListenerProfile {
        if (qualifying.isEmpty()) {
            return ListenerProfile(TraitResult(ListenerTrait.MUSIC_LOVER, 1.0, 0.0), null, combined = false)
        }
        val bestTime = qualifying.firstOrNull { it.trait.isTime }
        val bestCore = qualifying.firstOrNull { !it.trait.isTime }
        if (bestTime != null && bestCore != null) {
            return ListenerProfile(bestTime, bestCore, combined = true)
        }
        return ListenerProfile(qualifying[0], qualifying.getOrNull(1), combined = false)
    }

    fun longestStreak(days: Collection<LocalDate>): WrapStreak {
        if (days.isEmpty()) return WrapStreak(0, null, null)
        val sorted = days.toSortedSet().toList()
        var bestLen = 1
        var bestStart = sorted[0]
        var bestEnd = sorted[0]
        var runStart = sorted[0]
        var runLen = 1
        for (i in 1 until sorted.size) {
            if (sorted[i].toEpochDay() == sorted[i - 1].toEpochDay() + 1) {
                runLen++
            } else {
                runStart = sorted[i]
                runLen = 1
            }
            if (runLen > bestLen) {
                bestLen = runLen
                bestStart = runStart
                bestEnd = sorted[i]
            }
        }
        return WrapStreak(bestLen, bestStart, bestEnd)
    }
}

enum class WrapPage {
    INTRO,
    MINUTES,
    TOP_SONGS,
    GENRES,
    TOP_ARTIST,
    ALBUMS,
    HOURS,
    MONTHS,
    DISCOVERIES,
    LISTENER,
    SUMMARY,
}

object WrapSongPicker {
    /** The cards that have something to show, in the order they appear. */
    fun pages(stats: WrapStats): List<WrapPage> =
        WrapPage.entries.filter { page ->
            when (page) {
                WrapPage.GENRES -> stats.genres.isNotEmpty()
                WrapPage.TOP_ARTIST -> stats.topArtists.isNotEmpty()
                WrapPage.ALBUMS -> stats.topAlbums.isNotEmpty()
                else -> true
            }
        }

    /**
     * Picks a different song for every card. The top songs card and the top artist card choose
     * first; the rest follow in card order. When a card's own pick is already taken, it moves to
     * its next candidate, and in the end to the next unused song of the year's top list. The intro
     * card has no song.
     */
    fun assign(
        stats: WrapStats,
        pages: List<WrapPage>,
    ): Map<WrapPage, WrapSong> {
        val used = HashSet<String>()
        val result = LinkedHashMap<WrapPage, WrapSong>()
        val priority = listOf(WrapPage.TOP_SONGS, WrapPage.TOP_ARTIST)
        val order = priority.filter { it in pages } + pages.filter { it !in priority && it != WrapPage.INTRO }
        for (page in order) {
            val candidates =
                when (page) {
                    WrapPage.TOP_SONGS -> stats.topSongs
                    WrapPage.TOP_ARTIST -> stats.topArtists.firstOrNull()?.songs.orEmpty()
                    WrapPage.MINUTES -> stats.topSongs.drop(1)
                    WrapPage.GENRES -> stats.topGenreSongs
                    WrapPage.ALBUMS -> stats.topAlbums.firstOrNull()?.songs.orEmpty()
                    WrapPage.HOURS -> stats.peakHourSongs
                    WrapPage.MONTHS -> stats.peakMonthSongs
                    WrapPage.DISCOVERIES -> stats.newSongsRanked
                    WrapPage.LISTENER -> stats.listenerSongs
                    else -> emptyList()
                } + stats.topSongs
            candidates.firstOrNull { it.song.id !in used }?.let {
                used += it.song.id
                result[page] = it.song
            }
        }
        return result
    }
}
