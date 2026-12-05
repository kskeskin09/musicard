/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.ui.screens.wrapped

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.metrolist.music.BuildConfig
import com.metrolist.music.db.MusicDatabase
import com.metrolist.music.db.entities.PlaylistEntity
import com.metrolist.music.utils.SyncUtils
import com.metrolist.music.utils.dataStore
import com.metrolist.music.utils.safeDataStoreEdit
import androidx.datastore.preferences.core.stringPreferencesKey
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import javax.inject.Inject

object WrapAvailability {
    /** Test builds (nightly and PR builds carry a commit in their version name) always show Wrap. */
    val isTestBuild: Boolean get() = BuildConfig.VERSION_NAME != BuildConfig.BASE_VERSION_NAME

    fun isSeason(today: LocalDate = LocalDate.now()): Boolean =
        (today.monthValue == 12 && today.dayOfMonth >= 15) || (today.monthValue == 1 && today.dayOfMonth == 1)

    fun isAvailable(today: LocalDate = LocalDate.now()): Boolean = isTestBuild || isSeason(today)

    /** On January 1st Wrap still shows the year that just ended. */
    fun year(today: LocalDate = LocalDate.now()): Int = if (today.monthValue == 1) today.year - 1 else today.year
}

sealed interface WrapUiState {
    data object Loading : WrapUiState

    data object Empty : WrapUiState

    data class Ready(
        val stats: WrapStats,
        val pages: List<WrapPage>,
        val songs: Map<WrapPage, WrapSong>,
    ) : WrapUiState
}

enum class WrapPlaylistState { IDLE, SAVING, SAVED }

@HiltViewModel
class WrapViewModel
@Inject
constructor(
    @ApplicationContext private val context: Context,
    private val database: MusicDatabase,
    private val syncUtils: SyncUtils,
) : ViewModel() {
    private val _state = MutableStateFlow<WrapUiState>(WrapUiState.Loading)
    val state: StateFlow<WrapUiState> = _state

    private val _playlistState = MutableStateFlow(WrapPlaylistState.IDLE)
    val playlistState: StateFlow<WrapPlaylistState> = _playlistState

    // The playlist is made once per year and never rebuilt, so songs the user removes from it stay removed.
    private val playlistKey = stringPreferencesKey("wrapPlaylistId${WrapAvailability.year()}")

    init {
        viewModelScope.launch { _state.value = load() }
        viewModelScope.launch(Dispatchers.IO) {
            val savedId = context.dataStore.data.first()[playlistKey]
            if (savedId != null && database.playlist(savedId).first() != null) {
                _playlistState.value = WrapPlaylistState.SAVED
            }
        }
    }

    suspend fun songsByIds(ids: List<String>) = database.getSongsByIds(ids)

    private suspend fun load(): WrapUiState =
        withContext(Dispatchers.IO) {
            val today = LocalDate.now()
            val year = WrapAvailability.year(today)
            val from = LocalDateTime.of(year, 1, 1, 0, 0).toEpochMillis()
            val to = LocalDateTime.of(year + 1, 1, 1, 0, 0).toEpochMillis()
            val rows = database.wrapEvents(from, to)
            if (rows.isEmpty()) return@withContext WrapUiState.Empty

            val songs = HashMap<String, WrapSongInput>()
            rows.map { it.songId }.distinct().chunked(500).forEach { ids ->
                database.getSongsByIds(ids).forEach { song ->
                    songs[song.id] =
                        WrapSongInput(
                            song =
                                WrapSong(
                                    id = song.id,
                                    title = song.song.title,
                                    artistNames = song.artists.joinToString { it.name },
                                    thumbnailUrl = song.song.thumbnailUrl,
                                    durationSec = song.song.duration,
                                ),
                            artists = song.artists.map { WrapArtistRef(it.id, it.name, it.thumbnailUrl) },
                            albumId = song.album?.id ?: song.song.albumId,
                            albumTitle = song.album?.title ?: song.song.albumName,
                            albumThumbnailUrl = song.album?.thumbnailUrl,
                        )
                }
            }
            val plays = rows.map { WrapPlay(it.songId, it.timestamp.toLocalDateTime(), it.playTime) }
            val firstPlayed = database.wrapFirstPlays().associate { it.songId to it.firstPlayed.toLocalDateTime() }
            val liked = database.wrapLikedCount(from, to)

            fun compute(genres: Map<String, String>) =
                WrapCalculator.calculate(year, plays, songs, firstPlayed, liked, genres, today)

            val base = compute(emptyMap())
            if (base.isEmpty) return@withContext WrapUiState.Empty

            val topArtists =
                plays
                    .flatMap { play -> songs[play.songId]?.artists.orEmpty().map { it to play.playMs } }
                    .groupBy({ it.first.id }, { it })
                    .map { (_, list) -> list.first().first to list.sumOf { it.second } }
                    .sortedByDescending { it.second }
                    .take(25)
                    .map { it.first }
            val genres = withTimeoutOrNull(20_000) { WrapGenres(context).genres(topArtists) }.orEmpty()
            val stats = if (genres.isEmpty()) base else compute(genres)
            val pages = WrapSongPicker.pages(stats)
            WrapUiState.Ready(stats, pages, WrapSongPicker.assign(stats, pages))
        }

    /**
     * Saves the year's top 100 as a playlist, most played first. When the user is signed in to
     * YouTube Music it is created in their account as well (Kerem chose this).
     */
    fun savePlaylist(
        name: String,
        syncWithYouTube: Boolean,
    ) {
        val ready = _state.value as? WrapUiState.Ready ?: return
        if (_playlistState.value != WrapPlaylistState.IDLE) return
        _playlistState.value = WrapPlaylistState.SAVING
        val songIds = ready.stats.topSongs.map { it.song.id }
        syncUtils.createPlaylist(
            playlist =
                PlaylistEntity(
                    name = name,
                    bookmarkedAt = LocalDateTime.now(),
                    isEditable = true,
                    thumbnailUrl = ready.stats.topSongs.firstOrNull()?.song?.thumbnailUrl,
                ),
            syncWithYouTube = syncWithYouTube,
        ) { playlistId, remoteCreated ->
            viewModelScope.launch(Dispatchers.IO) {
                context.safeDataStoreEdit { it[playlistKey] = playlistId }
                val playlist = database.playlist(playlistId).first()
                if (playlist != null) {
                    database.addSongsToPlaylist(playlist, songIds.map { it to null })
                    playlist.playlist.browseId?.takeIf { remoteCreated }?.let { browseId ->
                        syncUtils.scheduleAddToPlaylist(browseId, playlistId, songIds)
                    }
                }
                _playlistState.value = WrapPlaylistState.SAVED
            }
        }
    }

    private fun LocalDateTime.toEpochMillis() = atZone(ZoneOffset.UTC).toInstant().toEpochMilli()

    private fun Long.toLocalDateTime() = LocalDateTime.ofInstant(Instant.ofEpochMilli(this), ZoneOffset.UTC)
}
