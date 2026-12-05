/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.db.entities

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * The genre a played song is tagged with. Like lyrics, it is kept on its own and never removed
 * when the song leaves the library, so stats keep their genres. A blank genre means "looked up,
 * nothing found", so the song is not asked again.
 */
@Entity(tableName = "song_genre")
data class SongGenre(
    @PrimaryKey val songId: String,
    val genre: String,
    val artistId: String? = null,
    val updatedAt: Long = System.currentTimeMillis(),
)

/** Answer for one artist, so every song of that artist is tagged with a single lookup. */
@Entity(tableName = "artist_genre")
data class ArtistGenre(
    @PrimaryKey val artistId: String,
    val genre: String,
    val checkedAt: Long = System.currentTimeMillis(),
)

/** A counted song that has no genre yet, with its main (first) artist. */
data class PendingGenreSong(
    val songId: String,
    val artistId: String,
    val artistName: String,
)

/** One line of the Stats "Top genres" list. */
data class GenreStat(
    val genre: String,
    val timeListened: Long,
    val plays: Int,
    val songCount: Int,
)
