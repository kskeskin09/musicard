/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.blend

import android.content.Context
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.metrolist.innertube.YouTube
import com.metrolist.innertube.models.SongItem
import com.metrolist.innertube.models.WatchEndpoint
import com.metrolist.innertube.utils.parseCookieString
import com.metrolist.music.constants.AccountNameKey
import com.metrolist.music.constants.HideExplicitKey
import com.metrolist.music.constants.HideVideoSongsKey
import com.metrolist.music.constants.InnerTubeCookieKey
import com.metrolist.music.constants.ListenTogetherUsernameKey
import com.metrolist.music.db.MusicDatabase
import com.metrolist.music.db.entities.PlaylistEntity
import com.metrolist.music.db.entities.PlaylistSongMap
import com.metrolist.music.db.entities.Song
import com.metrolist.music.models.toMediaMetadata
import com.metrolist.music.utils.dataStore
import com.metrolist.music.utils.safeDataStoreEdit
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Makes the user's taste code and builds shared taste playlists from a friend's code. Everything
 * is worked out on the phone; the codes travel straight from one friend to the other.
 */
@Singleton
class TasteBlendRepository
@Inject
constructor(
    @ApplicationContext private val context: Context,
    private val database: MusicDatabase,
) {
    sealed interface Result {
        data class Done(val playlistId: String) : Result

        data object NotACode : Result

        data object OwnCode : Result

        data object NoHistory : Result

        /** The friend's songs could not be loaded. */
        data object Offline : Result
    }

    /** One song of mine; several versions of the same song count as one. */
    private class OwnSong(
        val key: Int,
        val song: Song,
    )

    private class OwnTaste(
        val songs: List<OwnSong>,
        val artistNames: Map<Int, String>,
        val artistKeys: List<Int>,
        val dayParts: List<Int>,
        val genres: List<TasteGenre>,
        val genreNames: Map<Int, String>,
        val playedIds: Set<String>,
    ) {
        val songsByKey = songs.associateBy { it.key }
    }

    /** The username shown to the friend: the YouTube account's while signed in, otherwise the one
     * typed in the profile. Blank when there is none yet. */
    suspend fun myName(): String {
        val prefs = context.dataStore.data.first()
        val signedIn = "SAPISID" in parseCookieString(prefs[InnerTubeCookieKey].orEmpty())
        val typed = prefs[ListenTogetherUsernameKey].orEmpty()
        if (!signedIn) return typed.trim()
        val account =
            prefs[AccountNameKey]?.ifBlank { null }
                ?: withTimeoutOrNull(ACCOUNT_TIMEOUT_MS) { YouTube.accountInfo().getOrNull()?.name }
        return account.orEmpty().ifBlank { typed }.trim()
    }

    /** My code, or null without enough history or a name. It stays the same for the whole day, so
     * two friends who scan each other's codes compare the same two lists. */
    suspend fun myProfile(): TasteProfile? =
        withContext(Dispatchers.IO) {
            val name = myName()
            if (name.isBlank()) return@withContext null
            val prefs = context.dataStore.data.first()
            val today = LocalDate.now().toEpochDay()
            prefs[CODE_KEY]
                ?.takeIf { prefs[CODE_DAY_KEY] == today }
                ?.let(TasteCode::decode)
                // A code made before the genres were looked up is worth making again.
                ?.takeIf { it.name == TasteCode.shortName(name) && it.genres.isNotEmpty() }
                ?.let { return@withContext it }

            val own = loadOwnTaste() ?: return@withContext null
            val id = prefs[ID_KEY] ?: kotlin.random.Random.nextInt()
            val top = own.songs.take(TasteCode.MAX_SONGS)
            val code =
                TasteCode.encode(
                    TasteProfile(
                        id = id,
                        name = name,
                        dayParts = own.dayParts,
                        genres = own.genres,
                        songIds = top.take(TasteCode.MAX_SONG_IDS).map { it.song.id },
                        songKeys = top.map { it.key },
                        artistKeys = own.artistKeys.take(TasteCode.MAX_ARTISTS),
                    ),
                )
            context.safeDataStoreEdit {
                it[ID_KEY] = id
                it[CODE_KEY] = code
                it[CODE_DAY_KEY] = today
            }
            TasteCode.decode(code)
        }

    /** My profile picture as a friend gets it, or null when there is none or it can't be loaded. */
    suspend fun myAvatar(): TasteAvatar? = withTimeoutOrNull(ACCOUNT_TIMEOUT_MS) { TasteAvatar.mine(context) }

    /** Reads a friend's code and makes the shared playlist, or refreshes the one with that friend. */
    suspend fun blend(text: String): Result =
        withContext(Dispatchers.IO) {
            val friend = TasteCode.parse(text) ?: return@withContext Result.NotACode
            val me = myProfile() ?: return@withContext Result.NoHistory
            if (friend.id == me.id) return@withContext Result.OwnCode
            val own = loadOwnTaste() ?: return@withContext Result.NoHistory
            val friendItems =
                if (friend.songIds.isEmpty()) {
                    emptyList()
                } else {
                    YouTube.queue(friend.songIds).getOrNull() ?: return@withContext Result.Offline
                }

            val match = TasteMatcher.match(me, friend)
            val friendKeys = friend.songKeys.toSet()
            val friendArtists = friend.artistKeys.toSet()
            val myKeys = me.songKeys.toSet()
            val myArtists = me.artistKeys.toSet()

            val both = match.songs.mapNotNull { shared -> own.songsByKey[shared.key]?.let { shared to it.song } }
            // Songs by artists the other one also listens to come first.
            val mine =
                own.songs
                    .take(TasteCode.MAX_SONGS)
                    .filter { it.key !in friendKeys }
                    .map { it.song }
                    .sortedByDescending { song -> song.artists.any { TasteCode.artistKey(it.name) in friendArtists } }
            val theirs =
                friendItems
                    .filter { TasteCode.songKey(it.title, it.artists.firstOrNull()?.name.orEmpty()) !in myKeys }
                    .distinctBy { it.id }
                    .sortedByDescending { item -> item.artists.any { TasteCode.artistKey(it.name) in myArtists } }

            val seeds =
                (both.take(3).map { it.second.id } + listOfNotNull(mine.firstOrNull()?.id, theirs.firstOrNull()?.id))
                    .distinct()
                    .take(4)
            val taken = own.playedIds + friend.songIds
            val suggestions = suggestions(seeds, taken, myKeys + friendKeys)

            val order =
                TasteMatcher.arrange(
                    both = both.take(MAX_BOTH).map { Entry(it.second.id, BlendSource.BOTH, null) },
                    mine = mine.take(MAX_EACH).map { Entry(it.id, BlendSource.ME, null) },
                    friend = theirs.take(MAX_EACH).map { Entry(it.id, BlendSource.FRIEND, it) },
                    suggested = suggestions.map { Entry(it.id, BlendSource.SUGGESTED, it) },
                    limit = PLAYLIST_SIZE,
                ).distinctBy { it.id }

            val previous = TasteBlends.withFriend(context, friend.id)
            // A photo that didn't come through this time doesn't take the earlier one away.
            val friendAvatar = friend.avatar?.let { if (it.isComplete) it else previous?.friendAvatar }
            val existing = previous?.let { database.playlist(it.playlistId).first()?.playlist }
            val defaultName = "${me.name} + ${friend.name}"
            val playlist =
                existing?.copy(
                    // A name the user gave the playlist stays.
                    name = if (existing.name == "${previous.myName} + ${previous.friendName}") defaultName else existing.name,
                    lastUpdateTime = LocalDateTime.now(),
                ) ?: PlaylistEntity(name = defaultName, bookmarkedAt = LocalDateTime.now(), isEditable = true)

            database.withTransaction {
                if (existing == null) insert(playlist) else update(playlist)
                clearPlaylist(playlist.id)
                order.forEachIndexed { position, entry ->
                    entry.item?.let { insert(it.toMediaMetadata()) }
                    insert(PlaylistSongMap(playlistId = playlist.id, songId = entry.id, position = position))
                }
            }

            val uniting = match.songs.firstOrNull()?.takeIf { it.key in own.songsByKey }
            TasteBlends.save(
                context,
                TasteBlend(
                    playlistId = playlist.id,
                    friendId = friend.id,
                    friendName = friend.name,
                    myName = me.name,
                    percent = match.percent,
                    sharedSongCount = match.songs.size,
                    sharedArtistCount = match.artists.size,
                    sharedGenreCount = match.genres.size,
                    unitingSong = uniting?.let { own.songsByKey.getValue(it.key).song.toBlendSong() },
                    unitingSongMyRank = uniting?.first ?: 0,
                    unitingSongFriendRank = uniting?.second ?: 0,
                    sharedSongs = both.take(5).map { it.second.toBlendSong() },
                    artists = match.artists.take(5).mapNotNull { sharedArtist(it, own) },
                    genres = match.genres.take(5).mapNotNull { g -> own.genreNames[g.key]?.let { BlendGenre(it, g.first, g.second) } },
                    myDayParts = me.dayParts,
                    friendDayParts = friend.dayParts,
                    sharedDayPart = match.dayPart,
                    fromFriend = theirs.take(3).map { it.toBlendSong() },
                    fromMe = mine.take(3).map { it.toBlendSong() },
                    sources = order.associate { it.id to it.source },
                    myAvatar = myAvatar() ?: previous?.myAvatar,
                    friendAvatar = friendAvatar,
                ),
            )
            Result.Done(playlist.id)
        }

    private class Entry(
        val id: String,
        val source: BlendSource,
        val item: SongItem?,
    )

    private fun sharedArtist(
        shared: SharedRank,
        own: OwnTaste,
    ): BlendArtist? {
        val name = own.artistNames[shared.key] ?: return null
        val song = own.songs.firstOrNull { s -> s.song.artists.any { TasteCode.artistKey(it.name) == shared.key } }?.song
        val artist = song?.artists?.firstOrNull { TasteCode.artistKey(it.name) == shared.key }
        return BlendArtist(
            name = name,
            thumbnailUrl = artist?.thumbnailUrl ?: song?.song?.thumbnailUrl,
            song = song?.toBlendSong(),
            myRank = shared.first,
            friendRank = shared.second,
        )
    }

    /** Songs neither has among their favourites, taken in turn from the radios of [seeds]. */
    private suspend fun suggestions(
        seeds: List<String>,
        takenIds: Set<String>,
        takenKeys: Set<Int>,
    ): List<SongItem> =
        coroutineScope {
            val prefs = context.dataStore.data.first()
            val hideExplicit = prefs[HideExplicitKey] ?: false
            val hideVideos = prefs[HideVideoSongsKey] ?: false
            val radios =
                seeds
                    .map { seed ->
                        async {
                            YouTube
                                .next(WatchEndpoint(videoId = seed, playlistId = "RDAMVM$seed"))
                                .getOrNull()
                                ?.items
                                .orEmpty()
                        }
                    }.awaitAll()
            val seen = HashSet(takenKeys)
            val result = ArrayList<SongItem>()
            for (index in 0 until (radios.maxOfOrNull { it.size } ?: 0)) {
                for (radio in radios) {
                    val item = radio.getOrNull(index) ?: continue
                    if (item.id in takenIds || item.isEpisode) continue
                    if ((hideExplicit && item.explicit) || (hideVideos && item.isVideoSong)) continue
                    if (seen.add(TasteCode.songKey(item.title, item.artists.firstOrNull()?.name.orEmpty()))) result += item
                }
            }
            result
        }

    private suspend fun loadOwnTaste(): OwnTaste? {
        val now = LocalDateTime.now()
        return loadOwnTaste(now.minusDays(PERIOD_DAYS), now)?.takeIf { it.songs.size >= ENOUGH_SONGS }
            // A new or quiet listener: take everything there is.
            ?: loadOwnTaste(LocalDateTime.of(2000, 1, 1, 0, 0), now)?.takeIf { it.songs.size >= MIN_SONGS }
    }

    private suspend fun loadOwnTaste(
        from: LocalDateTime,
        now: LocalDateTime,
    ): OwnTaste? {
        val rows = database.wrapEvents(from.toEpochMillis(), now.plusMinutes(1).toEpochMillis())
        if (rows.isEmpty()) return null
        val songs =
            rows
                .map { it.songId }
                .distinct()
                .chunked(500)
                .flatMap { database.getSongsByIds(it) }
                .filter { TasteCode.isShareable(it.id) && !it.song.isEpisode && !it.song.isLocal && it.artists.isNotEmpty() }
                .associateBy { it.id }
        val plays = rows.filter { it.songId in songs }.groupBy { it.songId }

        val ranked =
            plays.keys
                .groupBy { id -> songs.getValue(id).let { TasteCode.songKey(it.song.title, it.artists.first().name) } }
                .map { (key, ids) ->
                    val all = ids.flatMap { plays.getValue(it) }
                    Triple(OwnSong(key, songs.getValue(ids.maxBy { plays.getValue(it).size })), all.size, all.sumOf { it.playTime })
                }.sortedWith(compareByDescending<Triple<OwnSong, Int, Long>> { it.second }.thenByDescending { it.third })
                .map { it.first }

        val artistMs = HashMap<Int, Long>()
        val artistNames = HashMap<Int, String>()
        val dayPartMs = LongArray(4)
        for ((id, list) in plays) {
            val ms = list.sumOf { it.playTime }
            for (artist in songs.getValue(id).artists.distinctBy { it.id }) {
                val key = TasteCode.artistKey(artist.name)
                artistNames.putIfAbsent(key, artist.name)
                artistMs.merge(key, ms, Long::plus)
            }
            list.forEach { dayPartMs[Instant.ofEpochMilli(it.timestamp).atOffset(ZoneOffset.UTC).hour / 6] += it.playTime }
        }
        val totalMs = dayPartMs.sum().coerceAtLeast(1)
        val genres = database.mostPlayedGenres(from, now).first()
        val genreMs = genres.sumOf { it.timeListened }.coerceAtLeast(1)
        return OwnTaste(
            songs = ranked,
            artistNames = artistNames,
            artistKeys = artistMs.entries.sortedByDescending { it.value }.map { it.key },
            dayParts = dayPartMs.map { (it * 100 / totalMs).toInt() },
            genres =
                genres
                    .take(TasteCode.MAX_GENRES)
                    .map { TasteGenre(TasteCode.genreKey(it.genre), (it.timeListened * 100 / genreMs).toInt()) }
                    .filter { it.percent > 0 },
            genreNames = genres.associate { TasteCode.genreKey(it.genre) to it.genre },
            playedIds = plays.keys,
        )
    }

    private fun Song.toBlendSong() =
        BlendSong(id, song.title, orderedArtists.joinToString { it.name }, song.thumbnailUrl, song.duration)

    private fun SongItem.toBlendSong() = BlendSong(id, title, artists.joinToString { it.name }, thumbnail, duration ?: 0)

    private fun LocalDateTime.toEpochMillis() = toInstant(ZoneOffset.UTC).toEpochMilli()

    private companion object {
        const val ACCOUNT_TIMEOUT_MS = 3_000L
        const val PERIOD_DAYS = 180L
        const val ENOUGH_SONGS = 20
        const val MIN_SONGS = 5
        const val PLAYLIST_SIZE = 50
        const val MAX_BOTH = 15
        const val MAX_EACH = 12
        val ID_KEY = intPreferencesKey("tasteCodeId")
        val CODE_KEY = stringPreferencesKey("tasteCode")
        val CODE_DAY_KEY = longPreferencesKey("tasteCodeDay")
    }
}
