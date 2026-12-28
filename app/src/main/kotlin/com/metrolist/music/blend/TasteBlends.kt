/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.blend

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import timber.log.Timber
import java.io.File

/** Why a song is in a shared taste playlist. */
@Serializable
enum class BlendSource { BOTH, ME, FRIEND, SUGGESTED }

@Serializable
data class BlendSong(
    val id: String,
    val title: String,
    val artistNames: String,
    val thumbnailUrl: String? = null,
    val durationSec: Int = 0,
)

@Serializable
data class BlendArtist(
    val name: String,
    val thumbnailUrl: String? = null,
    /** The song of theirs I played most, for the card's music. */
    val song: BlendSong? = null,
    val myRank: Int,
    val friendRank: Int,
)

@Serializable
data class BlendGenre(
    val name: String,
    val mine: Int,
    val friend: Int,
)

/** What a shared taste playlist knows besides its songs: who it is with and how the tastes match. */
@Serializable
data class TasteBlend(
    val playlistId: String,
    val friendId: Int,
    val friendName: String,
    val myName: String,
    val percent: Int,
    val sharedSongCount: Int,
    val sharedArtistCount: Int,
    val sharedGenreCount: Int,
    /** The song both rank highest; null when no song is in both lists. */
    val unitingSong: BlendSong? = null,
    val unitingSongMyRank: Int = 0,
    val unitingSongFriendRank: Int = 0,
    val sharedSongs: List<BlendSong> = emptyList(),
    val artists: List<BlendArtist> = emptyList(),
    val genres: List<BlendGenre> = emptyList(),
    val myDayParts: List<Int> = emptyList(),
    val friendDayParts: List<Int> = emptyList(),
    val sharedDayPart: Int? = null,
    /** The friend's favourites that I don't have in mine, and the other way round. */
    val fromFriend: List<BlendSong> = emptyList(),
    val fromMe: List<BlendSong> = emptyList(),
    val sources: Map<String, BlendSource> = emptyMap(),
    val myAvatar: TasteAvatar? = null,
    val friendAvatar: TasteAvatar? = null,
)

/** The shared taste playlists on this phone, by playlist id. Kept in one small file. */
object TasteBlends {
    const val FILENAME = "taste_blends.json"
    private val json = Json { ignoreUnknownKeys = true }
    private val blends = MutableStateFlow<Map<String, TasteBlend>>(emptyMap())

    @Volatile
    private var loaded = false

    private fun load(context: Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            blends.value =
                try {
                    val file = File(context.filesDir, FILENAME)
                    if (file.exists()) json.decodeFromString(file.readText()) else emptyMap()
                } catch (e: Exception) {
                    Timber.tag("TasteBlends").w(e, "Could not read shared taste playlists")
                    emptyMap()
                }
            loaded = true
        }
    }

    fun all(context: Context): StateFlow<Map<String, TasteBlend>> {
        load(context)
        return blends
    }

    fun withFriend(
        context: Context,
        friendId: Int,
    ): TasteBlend? = all(context).value.values.firstOrNull { it.friendId == friendId }

    fun save(
        context: Context,
        blend: TasteBlend,
    ) = change(context) { all ->
        // One playlist per friend: a deleted one leaves its entry behind until the next save.
        all.filterValues { it.friendId != blend.friendId } + (blend.playlistId to blend)
    }

    fun remove(
        context: Context,
        playlistId: String,
    ) {
        if (playlistId in all(context).value) change(context) { it - playlistId }
    }

    private fun change(
        context: Context,
        transform: (Map<String, TasteBlend>) -> Map<String, TasteBlend>,
    ) {
        load(context)
        synchronized(this) {
            blends.value = transform(blends.value)
            // Written next to the file and then swapped in, so a crash can't leave half a file.
            val target = File(context.filesDir, FILENAME)
            val temp = File(context.filesDir, "$FILENAME.tmp")
            temp.writeText(json.encodeToString(blends.value))
            temp.renameTo(target)
        }
    }
}
