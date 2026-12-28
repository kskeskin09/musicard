/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.ui.screens.wrapped

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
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
    /**
     * Wrap shows from December 1 to December 31 for everyone, test builds included (Kerem's
     * rule), and is gone on January 1. Its saved playlist stays.
     */
    fun isSeason(today: LocalDate = LocalDate.now()): Boolean = today.monthValue == 12

    fun isAvailable(today: LocalDate = LocalDate.now()): Boolean = isSeason(today)

    fun year(today: LocalDate = LocalDate.now()): Int = today.year

    /** Home's card is slim once this year's Wrap was opened, and full size again next December. */
    fun isCardSlim(
        openedYear: Int,
        today: LocalDate = LocalDate.now(),
    ): Boolean = openedYear == year(today)

    /** Wrap counts plays from January 1 up to (not including) December 1, when it opens. */
    fun periodEnd(year: Int): LocalDateTime = LocalDateTime.of(year, 12, 1, 0, 0)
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
    val repository: WrapRepository,
) : ViewModel() {
    val state: StateFlow<WrapUiState> = repository.state

    private val _playlistState = MutableStateFlow(WrapPlaylistState.IDLE)
    val playlistState: StateFlow<WrapPlaylistState> = _playlistState

    // The playlist is made once per year and never rebuilt, so songs the user removes from it stay removed.
    private val playlistKey = stringPreferencesKey("wrapPlaylistId${WrapAvailability.year()}")

    init {
        repository.prepare()
        viewModelScope.launch(Dispatchers.IO) {
            val savedId = context.dataStore.data.first()[playlistKey]
            if (savedId != null && database.playlist(savedId).first() != null) {
                _playlistState.value = WrapPlaylistState.SAVED
            }
        }
    }

    val openedYear: StateFlow<Int?> = repository.openedYear

    val hasPlays: StateFlow<Boolean?> = repository.hasPlays

    suspend fun songsByIds(ids: List<String>) = database.getSongsByIds(ids)

    /**
     * Saves the year's top 100 as a playlist, most played first. When the user is signed in to
     * YouTube Music it is created in their account as well (Kerem chose this).
     */
    fun savePlaylist(
        name: String,
        syncWithYouTube: Boolean,
    ) {
        val ready = state.value as? WrapUiState.Ready ?: return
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

}
