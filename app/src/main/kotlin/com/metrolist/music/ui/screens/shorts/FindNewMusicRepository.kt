/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.ui.screens.shorts

import android.content.Context
import com.metrolist.innertube.YouTube
import com.metrolist.innertube.models.SongItem
import com.metrolist.innertube.models.WatchEndpoint
import com.metrolist.music.constants.DEFAULT_PREFETCH_NEXT_LYRICS_COUNT
import com.metrolist.music.constants.HideExplicitKey
import com.metrolist.music.constants.MAX_PREFETCH_NEXT_LYRICS_COUNT
import com.metrolist.music.constants.PrefetchNextLyricsCountKey
import com.metrolist.music.constants.PrefetchNextLyricsKey
import com.metrolist.music.db.MusicDatabase
import com.metrolist.music.db.entities.LyricsEntity
import com.metrolist.music.db.entities.isMarkedNoLyrics
import com.metrolist.music.lyrics.LyricsHelper
import com.metrolist.music.models.MediaMetadata
import com.metrolist.music.models.toMediaMetadata
import com.metrolist.music.playback.MusicService
import com.metrolist.music.utils.dataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import timber.log.Timber
import java.time.LocalDateTime
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The song list behind "Find New Musics" (song shorts in Search). Songs are picked from what
 * YouTube suggests next to the songs the listener plays and likes, and a song already in the
 * library (or liked) is never shown. The list, the song on screen and its position stay here
 * while the app runs, so opening the shorts again continues where they were left.
 *
 * Around the song on screen: the next [AHEAD] songs are stored in the song cache ahead of time,
 * the last [BEHIND] passed songs stay, and older ones are removed from the cache again.
 */
@Singleton
class FindNewMusicRepository
@Inject
constructor(
    @ApplicationContext private val context: Context,
    private val database: MusicDatabase,
    private val lyricsHelper: LyricsHelper,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val loadMutex = Mutex()

    private val _songs = MutableStateFlow<List<MediaMetadata>>(emptyList())
    val songs: StateFlow<List<MediaMetadata>> = _songs

    private val _state = MutableStateFlow(State.IDLE)
    val state: StateFlow<State> = _state

    /** Lyrics text by song id; [LyricsEntity.LYRICS_NOT_FOUND] when a song has none. */
    private val _lyrics = MutableStateFlow<Map<String, String>>(emptyMap())
    val lyrics: StateFlow<Map<String, String>> = _lyrics

    var currentId: String? = null
        private set
    var savedPositionMs: Long = -1L
        private set

    private val starts = HashMap<String, Deferred<Long>>()
    private val shownIds = HashSet<String>()
    private val usedSeeds = HashSet<String>()

    // Songs this feature put in the song cache (they weren't stored before), so it may remove them.
    private val ownCache = HashSet<String>()

    // Songs currently kept around the one on screen.
    private val held = LinkedHashSet<String>()
    private var prefetchJob: Job? = null
    private var lyricsJob: Job? = null

    enum class State { IDLE, LOADING, READY, EMPTY }

    fun ensureLoaded() {
        if (_songs.value.isEmpty()) loadMore()
    }

    fun loadMore() {
        scope.launch {
            loadMutex.withLock {
                if (_songs.value.isEmpty()) _state.value = State.LOADING
                val found = runCatching { findSongs() }.onFailure { Timber.w(it, "Find New Musics failed") }.getOrDefault(emptyList())
                if (found.isNotEmpty()) {
                    _songs.update { it + found }
                    _state.value = State.READY
                } else if (_songs.value.isEmpty()) {
                    _state.value = State.EMPTY
                }
            }
        }
    }

    private suspend fun findSongs(): List<MediaMetadata> {
        val prefs = context.dataStore.data.first()
        val hideExplicit = prefs[HideExplicitKey] ?: false
        val since = LocalDateTime.now().minusWeeks(8)
        val pool =
            (
                database.mostPlayedSongs(fromTimeStamp = since, limit = 40).first() +
                    database.likedSongsByCreateDateAsc().first().takeLast(60) +
                    database.recentEvents(60).first().map { it.song }
            ).distinctBy { it.id }
        if (pool.isEmpty()) return emptyList()
        if (pool.all { it.id in usedSeeds }) usedSeeds.clear()
        val seeds = pool.filter { it.id !in usedSeeds }.shuffled().take(SEEDS_PER_ROUND)
        usedSeeds += seeds.map { it.id }

        val perSeed =
            kotlinx.coroutines.coroutineScope {
                seeds.map { seed ->
                    async {
                        withTimeoutOrNull(10_000) {
                            val next = YouTube.next(WatchEndpoint(videoId = seed.id)).getOrNull()
                            val related =
                                next?.relatedEndpoint?.let { YouTube.related(it).getOrNull()?.songs }.orEmpty()
                            (related.shuffled() + next?.items.orEmpty().drop(1)).filter { it.id != seed.id }
                        }.orEmpty()
                    }
                }.awaitAll()
            }
        // One song from each seed in turn, so a single seed doesn't fill the list.
        val mixed = mutableListOf<SongItem>()
        val longest = perSeed.maxOfOrNull { it.size } ?: 0
        for (i in 0 until longest) perSeed.forEach { list -> list.getOrNull(i)?.let { mixed += it } }

        val seedIds = pool.map { it.id }.toSet()
        val fresh =
            mixed
                .distinctBy { it.id }
                .filter { it.id !in shownIds && it.id !in seedIds }
                .filter { !it.isVideoSong && !(hideExplicit && it.explicit) && it.thumbnail.isNotBlank() }
                .mapNotNull { item ->
                    val known = database.song(item.id).first()?.song
                    when {
                        known == null -> item to 0L
                        known.inLibrary != null || known.liked -> null
                        else -> item to known.totalPlayTime
                    }
                }
                // Songs never played come first.
                .sortedBy { (_, played) -> if (played > 0L) 1 else 0 }
                .take(BATCH_SIZE)
                .map { it.first.toMediaMetadata() }
        shownIds += fresh.map { it.id }
        return fresh
    }

    /** Where a song starts: a moment before its most replayed part, or about a third in. */
    @Synchronized
    fun startOf(song: MediaMetadata): Deferred<Long> =
        starts.getOrPut(song.id) {
            scope.async {
                val replayed = withTimeoutOrNull(5_000) { YouTube.mostReplayedStartMs(song.id).getOrNull() }
                val durationMs = song.duration * 1000L
                when {
                    replayed != null && (durationMs <= 0 || replayed < durationMs - 10_000) -> (replayed - 2_000).coerceAtLeast(0)
                    durationMs > 60_000 -> durationMs * 35 / 100
                    else -> 0L
                }
            }
        }

    fun savePosition(
        id: String?,
        positionMs: Long,
    ) {
        currentId = id
        savedPositionMs = positionMs
    }

    /**
     * The song at [index] is on screen: the next songs are prepared (start points, lyrics, audio
     * stored ahead), songs passed more than [BEHIND] songs ago are let go again (their lyrics, and
     * their audio if this feature stored it), and more songs are found when the list runs low.
     */
    fun onSongShown(
        index: Int,
        service: MusicService?,
    ) {
        val list = _songs.value
        val song = list.getOrNull(index) ?: return
        if (currentId != song.id) {
            currentId = song.id
            savedPositionMs = -1L
        }
        if (list.size - index <= LOAD_MORE_WHEN_LEFT) loadMore()

        val keep = list.subList((index - BEHIND).coerceAtLeast(0), (index + AHEAD + 1).coerceAtMost(list.size)).map { it.id }.toSet()
        val window = list.drop(index).take(AHEAD + 1)
        window.forEach { startOf(it) }
        _lyrics.update { map -> map.filterKeys { it in keep } }
        loadLyrics(window)
        service ?: return
        val released = synchronized(held) { held.filter { it !in keep }.also { held.removeAll(it.toSet()) } }
        window.forEach { s ->
            val first = synchronized(held) { held.add(s.id) }
            if (first && !service.isSongCached(s.id)) synchronized(ownCache) { ownCache += s.id }
        }
        prefetch(service, window.drop(1))
        if (released.isNotEmpty()) scope.launch { released.forEach { forget(service, it) } }
    }

    private fun prefetch(
        service: MusicService,
        upcoming: List<MediaMetadata>,
    ) {
        prefetchJob?.cancel()
        prefetchJob =
            scope.launch {
                for (song in upcoming) {
                    if (!isActive) break
                    if (service.isSongFullyCached(song.id)) continue
                    runCatching { runInterruptible(Dispatchers.IO) { service.prefetchSongToCache(song.id) } }
                        .onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }
                }
            }
    }

    private fun loadLyrics(window: List<MediaMetadata>) {
        lyricsJob?.cancel()
        lyricsJob =
            scope.launch {
                val prefs = context.dataStore.data.first()
                val ahead =
                    if (prefs[PrefetchNextLyricsKey] ?: true) {
                        (prefs[PrefetchNextLyricsCountKey] ?: DEFAULT_PREFETCH_NEXT_LYRICS_COUNT).coerceIn(1, MAX_PREFETCH_NEXT_LYRICS_COUNT)
                    } else {
                        0
                    }
                for (song in window.take(ahead + 1)) {
                    if (!isActive) break
                    if (_lyrics.value.containsKey(song.id)) continue
                    val text =
                        database.lyrics(song.id).first()?.let { if (it.isMarkedNoLyrics()) "" else it.lyrics }
                            ?: runCatching { lyricsHelper.getLyrics(song, cancelOtherJobs = false).lyrics }
                                .getOrElse {
                                    if (it is kotlinx.coroutines.CancellationException) throw it
                                    LyricsEntity.LYRICS_NOT_FOUND
                                }
                    _lyrics.update { it + (song.id to text) }
                }
            }
    }

    /** The shorts were closed: stop storing songs ahead. */
    fun onClosed() {
        prefetchJob?.cancel()
        lyricsJob?.cancel()
    }

    private suspend fun forget(
        service: MusicService,
        id: String,
    ) {
        val own = synchronized(ownCache) { ownCache.remove(id) }
        synchronized(this) { starts.remove(id) }
        if (!own) return
        val song = database.song(id).first()?.song
        // Kept when the listener liked it or added it to the library meanwhile.
        if (song != null && (song.liked || song.inLibrary != null || song.dateDownload != null)) return
        val playingNow = kotlinx.coroutines.withContext(Dispatchers.Main) { service.player.currentMediaItem?.mediaId == id }
        if (playingNow) return
        service.removeSongFromCache(id)
    }

    private companion object {
        const val AHEAD = 5
        const val BEHIND = 3
        const val SEEDS_PER_ROUND = 5
        const val BATCH_SIZE = 20
        const val LOAD_MORE_WHEN_LEFT = 8
    }
}
