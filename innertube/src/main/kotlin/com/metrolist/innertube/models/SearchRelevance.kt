package com.metrolist.innertube.models

import java.text.Normalizer
import java.util.Locale

/**
 * Builds the single result list of the "All" search view. YouTube's own order is kept: it knows how
 * popular a song is, and finds songs by their lyrics or by a title in another alphabet, which
 * comparing words can't. On top of that:
 * - podcasts, episodes and profiles go to the end,
 * - the user's own songs that match the query move up,
 * - when enough items match well, artists, playlists and similar that share no word with the query
 *   are left out.
 */
object SearchRelevance {
    private val combiningMarks = Regex("""\p{M}+""")
    private val nonAlnum = Regex("""[^\p{L}\p{N}]+""")
    private val spaces = Regex("""\s+""")

    // "can't" must read as "cant", not "can t", or typing "cant" would not match it.
    private val apostrophes = Regex("""['’`´]""")

    fun normalize(text: String): String =
        Normalizer
            .normalize(text.lowercase(Locale.ROOT), Normalizer.Form.NFD)
            .replace(combiningMarks, "")
            .replace('ı', 'i')
            .replace(apostrophes, "")
            .replace(nonAlnum, " ")
            .trim()
            .replace(spaces, " ")

    private fun tokens(text: String): List<String> = normalize(text).split(' ').filter { it.isNotEmpty() }

    private fun artistText(item: YTItem): String =
        when (item) {
            is SongItem -> item.artists.joinToString(" ") { it.name }
            is AlbumItem -> item.artists.orEmpty().joinToString(" ") { it.name }
            is PlaylistItem -> item.author?.name.orEmpty()
            is PodcastItem -> item.author?.name.orEmpty()
            is EpisodeItem -> item.author?.name.orEmpty()
            is ArtistItem -> ""
        }

    /** 1 for the same word, 0.8 when a typed word is the start of a longer one ("tark" → "tarkan"). */
    private fun wordMatch(
        typed: String,
        words: List<String>,
    ): Double =
        when {
            typed in words -> 1.0
            typed.length >= 2 && words.any { it.startsWith(typed) } -> 0.8
            else -> 0.0
        }

    /** Share of the typed words found in the item's name or artist, from 0 to 1. */
    fun coverage(
        query: String,
        item: YTItem,
    ): Double {
        val typed = tokens(query).distinct()
        if (typed.isEmpty()) return 0.0
        val words = tokens(item.title) + tokens(artistText(item))
        return typed.sumOf { wordMatch(it, words) } / typed.size
    }

    /** True when every typed word is in the item's name or artist (or starts a word there). */
    fun matchesAllWords(
        query: String,
        item: YTItem,
    ): Boolean {
        val typed = tokens(query).distinct()
        if (typed.isEmpty()) return false
        val words = tokens(item.title) + tokens(artistText(item))
        return typed.all { wordMatch(it, words) > 0.0 }
    }

    private fun isMusic(item: YTItem): Boolean =
        when (item) {
            is SongItem -> !item.isEpisode
            is ArtistItem -> !item.isProfile
            is AlbumItem -> true
            is PlaylistItem -> !item.isPodcast
            is PodcastItem, is EpisodeItem -> false
        }

    private fun hasOfficialSong(items: List<YTItem>): Boolean = items.any { it is SongItem && !it.isVideoSong && !it.isEpisode }

    /** Takes from [first] and [second] in turns, [first] starting. */
    fun <T> interleave(
        first: List<T>,
        second: List<T>,
    ): List<T> =
        buildList(first.size + second.size) {
            for (i in 0 until maxOf(first.size, second.size)) {
                first.getOrNull(i)?.let(::add)
                second.getOrNull(i)?.let(::add)
            }
        }

    /**
     * [summary]: YouTube's results for the query, in its order. [music]: results of the songs and
     * videos searches, in their order. They follow the summary, or are mixed into it when YouTube
     * left the official songs out of the summary.
     *
     * [alsoMatches]: YouTube's spelling fix of the query, if any; matching either text counts.
     * [knownIds]: songs in the user's library or listening history.
     */
    fun rank(
        query: String,
        summary: List<YTItem>,
        music: List<YTItem> = emptyList(),
        minGoodMatches: Int = 5,
        alsoMatches: String? = null,
        knownIds: Set<String> = emptySet(),
    ): List<YTItem> {
        val queries = listOfNotNull(query, alsoMatches?.takeIf { it.isNotBlank() })
        val merged = if (!hasOfficialSong(summary) && hasOfficialSong(music)) interleave(music, summary) else summary + music
        val unique = merged.distinctBy { it.id }
        val coverages = unique.associate { item -> item.id to queries.maxOf { coverage(it, item) } }
        val dropUnrelated = coverages.values.count { it >= 0.5 } >= minGoodMatches
        // A song YouTube itself lists for the query is there for a reason (lyrics, another alphabet).
        val listedSongs = summary.filter { it is SongItem && !it.isEpisode }.mapTo(HashSet()) { it.id }
        val (musicItems, others) =
            unique
                .filter { !dropUnrelated || coverages.getValue(it.id) > 0.0 || it.id in listedSongs }
                .partition(::isMusic)
        return musicItems
            .withIndex()
            .sortedBy { (index, item) ->
                when {
                    item.id !in knownIds -> index
                    queries.any { isCloseMatch(it, item) } -> -1
                    coverages.getValue(item.id) >= 0.5 -> index - KNOWN_BOOST
                    else -> index
                }
            }.map { it.value } + others
    }

    /** How many places a matching song the user already has or has listened to moves up. */
    private const val KNOWN_BOOST = 5

    /**
     * True when every word of [title] was typed, ignoring punctuation and case: "THANATOS -IF I CAN'T
     * BE YOURS-" for "thanatos if i cant be yours". With [ignoreExtras], "(Live)", "[Official Video]"
     * and similar extras do not count as words.
     */
    fun titleWithinQuery(
        query: String,
        title: String,
        ignoreExtras: Boolean = false,
    ): Boolean {
        val typed = tokens(query).toSet()
        val titleWords =
            if (ignoreExtras) {
                OfficialSongMatcher.normalize(title.replace(apostrophes, "")).split(' ').filter { it.isNotEmpty() }
            } else {
                tokens(title)
            }
        return typed.isNotEmpty() && titleWords.isNotEmpty() && titleWords.all { it in typed }
    }

    /**
     * True when [item] is (almost) exactly what was typed: its name is made of typed words only and
     * every typed word is in its name or artist. Used to bring the user's own songs into the results
     * when YouTube leaves them out, so it is deliberately strict: "tarkan" alone matches no song.
     */
    fun isCloseMatch(
        query: String,
        item: YTItem,
    ): Boolean {
        if (!titleWithinQuery(query, item.title, ignoreExtras = true)) return false
        val words = (tokens(item.title) + tokens(artistText(item))).toSet()
        return tokens(query).all { it in words }
    }

    /**
     * The large "Top result" card. YouTube's pick stays, except when:
     * - one of the user's own songs ([knownIds]) is exactly what was typed and YouTube's pick is not
     *   (another mix, a cover, a re-upload),
     * - YouTube's pick shares no word with a long query while another result is exactly what was typed
     *   (e.g. "thanatos if i cant be yours" → a song that only shares the album).
     */
    fun pickTop(
        query: String,
        youtubeTop: YTItem?,
        ranked: List<YTItem>,
        alsoMatches: String? = null,
        knownIds: Set<String> = emptySet(),
    ): YTItem? {
        if (youtubeTop == null) return ranked.firstOrNull()
        if (youtubeTop.id !in knownIds && !titleWithinQuery(query, youtubeTop.title)) {
            ranked.firstOrNull { it.id in knownIds && it is SongItem && isCloseMatch(query, it) }?.let { return it }
        }
        val unrelated = listOfNotNull(query, alsoMatches).all { coverage(it, youtubeTop) == 0.0 }
        if (unrelated && tokens(query).size >= MIN_WORDS_TO_REPLACE_TOP) {
            ranked.firstOrNull { isCloseMatch(query, it) }?.let { return it }
        }
        return youtubeTop
    }

    private const val MIN_WORDS_TO_REPLACE_TOP = 3
}
