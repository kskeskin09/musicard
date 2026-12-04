/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.utils

import android.content.Context
import androidx.media3.exoplayer.offline.DownloadService
import com.metrolist.innertube.YouTube
import com.metrolist.innertube.utils.parseCookieString
import com.metrolist.music.constants.InnerTubeCookieKey
import com.metrolist.music.db.MusicDatabase
import com.metrolist.music.playback.ExoDownloadService
import android.widget.Toast
import com.metrolist.music.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import timber.log.Timber

/**
 * Musicard "Remove from library": takes a song out of everything that keeps it in the library:
 * the user's own playlists (made in Musicard, editable on YouTube Music, or generated ones such
 * as the Wrap Top 100; the gap is not refilled), Liked songs, Downloads and the library itself.
 * Listening history, play counts and stats are left untouched.
 */
object LibraryRemoval {
    // Outlives the song menu, which closes as soon as the removal is confirmed.
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun remove(
        context: Context,
        database: MusicDatabase,
        syncUtils: SyncUtils,
        songId: String,
    ) {
        val appContext = context.applicationContext
        scope.launch {
            runCatching { removeSongFromLibrary(appContext, database, syncUtils, songId) }
                .onFailure { Timber.e(it, "Remove from library failed for $songId") }
            withContext(Dispatchers.Main) {
                Toast.makeText(appContext, R.string.removed_from_library, Toast.LENGTH_SHORT).show()
            }
        }
    }

    suspend fun removeSongFromLibrary(
        context: Context,
        database: MusicDatabase,
        syncUtils: SyncUtils,
        songId: String,
    ) = withContext(Dispatchers.IO) {
        val song = database.song(songId).first()?.song ?: return@withContext

        // 1. Own playlists. Descending positions so earlier entries keep their place.
        val maps = database.ownPlaylistSongMaps(songId)
        val remote = maps.mapNotNull { map ->
            database.playlistBrowseId(map.playlistId)?.let { browseId -> Triple(browseId, map.playlistId, map.setVideoId) }
        }
        database.withTransaction {
            maps.forEach { map ->
                move(map.playlistId, map.position, Int.MAX_VALUE)
                delete(map.copy(position = Int.MAX_VALUE))
            }
            // 2. Liked + library. Unlike first so the "liked keeps it in the library" rule doesn't fire.
            update(song.copy(liked = false, likedDate = null, inLibrary = null))
        }
        remote.forEach { (browseId, playlistId, setVideoId) ->
            syncUtils.scheduleRemoveFromPlaylist(browseId, songId, playlistId) { setVideoId }
        }

        // 3. Downloads (also stops a download that is still running).
        withContext(Dispatchers.Main) {
            DownloadService.sendRemoveDownload(context, ExoDownloadService::class.java, songId, false)
        }

        // 4. YouTube Music account, so the next sync doesn't bring it back.
        if (song.liked) syncUtils.likeSong(song.copy(liked = false, likedDate = null))
        val cookie = context.dataStore.data.map { it[InnerTubeCookieKey] }.first()
        val loggedIn = cookie?.let { "SAPISID" in parseCookieString(it) } ?: false
        if (loggedIn && song.inLibrary != null) {
            YouTube.toggleSongLibrary(songId, addToLibrary = false)
                .onFailure { Timber.w(it, "Failed to remove $songId from the YouTube Music library") }
        }
    }
}
