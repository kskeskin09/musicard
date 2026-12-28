/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.ui.screens.wrapped

import android.content.Context
import com.metrolist.innertube.YouTube
import com.metrolist.music.constants.WrapOpenedYearKey
import com.metrolist.music.db.MusicDatabase
import com.metrolist.music.playback.DownloadUtil
import com.metrolist.music.utils.dataStore
import com.metrolist.music.utils.safeDataStoreEdit
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import timber.log.Timber
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Prepares Wrap in the background as soon as the app opens while Wrap is on: works out the
 * numbers, looks up genres and the songs' most replayed moments, and downloads the card songs so
 * the cards play straight away. Once Wrap is over, the downloads are removed again.
 */
@Singleton
class WrapRepository
@Inject
constructor(
    @ApplicationContext private val context: Context,
    private val database: MusicDatabase,
    private val downloadUtil: DownloadUtil,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    private val startsFile = File(context.filesDir, "wrap_starts.json")
    private val starts = HashMap<String, Deferred<Long>>()

    private val _state = MutableStateFlow<WrapUiState>(WrapUiState.Loading)
    val state: StateFlow<WrapUiState> = _state

    /** The last year whose Wrap was opened, 0 if none was, or null until it has been read. */
    val openedYear: StateFlow<Int?> =
        context.dataStore.data
            .map { it[WrapOpenedYearKey] ?: 0 }
            .stateIn(scope, SharingStarted.Eagerly, null)

    /**
     * Whether anything was played in the months this year's Wrap covers, or null until it has been
     * read. Without a single play there is nothing to show, so Home leaves the card out.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    val hasPlays: StateFlow<Boolean?> =
        flow { emit(WrapAvailability.year()) }
            .flatMapLatest { year -> database.hasPlays(periodStart(year), WrapAvailability.periodEnd(year).toEpochMillis()) }
            .stateIn(scope, SharingStarted.WhileSubscribed(5_000), null)

    fun markOpened(year: Int) {
        if (openedYear.value == year) return
        scope.launch { context.safeDataStoreEdit { it[WrapOpenedYearKey] = year } }
    }

    /** The year the current [state] was worked out for; Wrap comes back every December. */
    private var preparedYear = 0

    fun onAppStart() {
        if (WrapAvailability.isAvailable()) {
            prepare()
        } else {
            // Wrap is over for this year: clear what it kept, so next December starts fresh with
            // that year's songs. The Wrap playlists stay (Kerem's rule).
            downloadUtil.removeWrapDownloads()
            scope.launch { clearYearCaches() }
        }
    }

    private suspend fun clearYearCaches() {
        mutex.withLock {
            synchronized(this) { starts.clear() }
            synchronized(startsLock) { runCatching { startsFile.delete() } }
            runCatching { File(context.filesDir, "wrap_genres.json").delete() }
            _state.value = WrapUiState.Loading
            preparedYear = 0
        }
    }

    fun prepare() {
        scope.launch {
            mutex.withLock {
                val year = WrapAvailability.year()
                // An app left open from one December to the next works the new year out again.
                if (preparedYear != 0 && preparedYear != year) _state.value = WrapUiState.Loading
                if (_state.value !is WrapUiState.Loading) return@withLock
                preparedYear = year
                val result = runCatching { load() }.onFailure { Timber.tag(TAG).e(it, "Wrap failed to load") }
                val ready = result.getOrNull() ?: WrapUiState.Empty
                _state.value = ready
                if (ready is WrapUiState.Ready) {
                    val songs = ready.songs.values + ready.stats.topSongs.take(5).map { it.song }
                    songs.forEach { startOf(it) }
                    downloadUtil.downloadForWrap(songs.map { it.id }.distinct())
                }
            }
        }
    }

    /** Where a card song starts: a moment before its most replayed part, or about a third in. */
    @Synchronized
    fun startOf(song: WrapSong): Deferred<Long> =
        starts.getOrPut(song.id) {
            scope.async {
                savedStarts()[song.id]?.let { return@async it }
                val replayed = withTimeoutOrNull(5_000) { YouTube.mostReplayedStartMs(song.id).getOrNull() }
                val durationMs = song.durationSec * 1000L
                val start =
                    when {
                        replayed != null && (durationMs <= 0 || replayed < durationMs - 10_000) ->
                            (replayed - 2_000).coerceAtLeast(0)
                        durationMs > 60_000 -> durationMs * 35 / 100
                        else -> 0L
                    }
                if (replayed != null) saveStart(song.id, start)
                start
            }
        }

    private val startsLock = Any()

    private fun savedStarts(): Map<String, Long> =
        synchronized(startsLock) {
            runCatching {
                if (!startsFile.exists()) {
                    emptyMap()
                } else {
                    (Json.parseToJsonElement(startsFile.readText()) as JsonObject)
                        .mapValues { it.value.jsonPrimitive.content.toLong() }
                }
            }.getOrDefault(emptyMap())
        }

    private fun saveStart(
        id: String,
        start: Long,
    ) {
        synchronized(startsLock) {
            val all = savedStarts() + (id to start)
            runCatching { startsFile.writeText(buildJsonObject { all.forEach { (k, v) -> put(k, v) } }.toString()) }
        }
    }

    private suspend fun load(): WrapUiState {
        val today = LocalDate.now()
        val year = WrapAvailability.year(today)
        val from = periodStart(year)
        // Wrap covers January 1 to November 30. Plays from December 1 on still count everywhere
        // else in the app, but not here.
        val to = WrapAvailability.periodEnd(year).toEpochMillis()
        val rows = database.wrapEvents(from, to)
        if (rows.isEmpty()) return WrapUiState.Empty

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
        val lastDay = minOf(today, WrapAvailability.periodEnd(year).toLocalDate().minusDays(1))

        fun compute(genres: Map<String, String>) =
            WrapCalculator.calculate(year, plays, songs, firstPlayed, liked, genres, lastDay)

        val base = compute(emptyMap())
        if (base.isEmpty) return WrapUiState.Empty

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
        return WrapUiState.Ready(stats, pages, WrapSongPicker.assign(stats, pages))
    }

    private fun periodStart(year: Int) = LocalDateTime.of(year, 1, 1, 0, 0).toEpochMillis()

    private fun LocalDateTime.toEpochMillis() = atZone(ZoneOffset.UTC).toInstant().toEpochMilli()

    private fun Long.toLocalDateTime() = LocalDateTime.ofInstant(Instant.ofEpochMilli(this), ZoneOffset.UTC)

    private companion object {
        const val TAG = "WrapRepository"
    }
}
