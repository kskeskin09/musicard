/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.playback.queues

import androidx.media3.common.MediaItem
import com.metrolist.innertube.YouTube
import com.metrolist.innertube.models.WatchEndpoint
import com.metrolist.innertube.pages.NextResult
import com.metrolist.music.extensions.toMediaItem
import com.metrolist.music.models.MediaMetadata
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.withContext

class YouTubeQueue(
    private var endpoint: WatchEndpoint,
    override val preloadItem: MediaMetadata? = null,
) : Queue {
    override val radioSongId: String? =
        endpoint.playlistId.let { list ->
            when {
                list == null -> endpoint.videoId
                list.startsWith("RDAMVM") -> list.removePrefix("RDAMVM")
                else -> null
            }
        }

    // A playlist opened this way goes on with YouTube Music's automix after its last song.
    override val suggestedSongIds = HashSet<String>()
    private val ownSongIds = HashSet<String>()
    private var inAutomix = false

    private var continuation: String? = null
    private var retryCount = 0
    private val maxRetries = 3

    private class EmptyRadioQueueException : IllegalStateException()

    override suspend fun getInitialStatus(): Queue.Status {
        return withContext(IO) {
            var lastException: Throwable? = null

            if (endpoint.videoId != null && endpoint.playlistId == null) {
                // A single song: ask the way YouTube Music itself does, so its own autoplay
                // ("Up next" automix) follows the song. Older plain radio is the fallback.
                autoplayFor(endpoint)?.let { return@withContext it }
                endpoint = WatchEndpoint(
                    videoId = endpoint.videoId,
                    playlistId = "RDAMVM${endpoint.videoId}"
                )
            }

            val isRadioRequest =
                endpoint.playlistId?.startsWith("RDAMVM") == true ||
                (endpoint.videoId != null && endpoint.playlistId == null)

            for (attempt in 0..maxRetries) {
                try {
                    val nextResult = YouTube.next(endpoint, continuation).getOrThrow()
                    trackSuggestions(nextResult)
                    
                    var items = nextResult.items
                    val relEndpoint = nextResult.relatedEndpoint
                    
                    if (isRadioRequest && continuation == null && items.size <= 1) {
                        if (endpoint.playlistId?.startsWith("RDAMVM") == true) {
                            throw EmptyRadioQueueException()
                        } else if (relEndpoint != null) {
                            val relatedPage = YouTube.related(relEndpoint).getOrNull()
                            if (relatedPage != null && relatedPage.songs.isNotEmpty()) {
                                val relatedSongs = relatedPage.songs.filter { it.id != endpoint.videoId }
                                items = items + relatedSongs
                            }
                        }
                    }

                    endpoint = nextResult.endpoint
                    continuation = nextResult.continuation
                    retryCount = 0
                    return@withContext distinctStatus(nextResult.title, items, nextResult.currentIndex ?: 0)
                } catch (e: Exception) {
                    lastException = e
                    if (
                        e is EmptyRadioQueueException &&
                        endpoint.playlistId?.startsWith("RDAMVM") == true &&
                        endpoint.videoId != null
                    ) {
                        endpoint = WatchEndpoint(videoId = endpoint.videoId)
                        // It will loop again and try with just videoId
                    }
                }
            }
            throw lastException ?: Exception("Failed to get initial status")
        }
    }

    private fun trackSuggestions(result: NextResult) {
        // In a song's radio every song is a suggestion; there is no list to tell them apart from.
        if (radioSongId != null) return
        val ownCount = if (inAutomix) 0 else result.automixStart ?: result.items.size
        if (result.automixStart != null) inAutomix = true
        result.items.take(ownCount).forEach { ownSongIds.add(it.id) }
        result.items.drop(ownCount).forEach { if (it.id !in ownSongIds) suggestedSongIds.add(it.id) }
    }

    /**
     * YouTube Music's autoplay for one song: the song's watch page names an automix playlist
     * (with its own params), which [YouTube.next] follows. Null when there is none, or it is empty.
     */
    private suspend fun autoplayFor(song: WatchEndpoint): Queue.Status? {
        val result =
            try {
                YouTube.next(song).getOrThrow()
            } catch (e: Exception) {
                return null
            }
        if (result.items.distinctBy { it.id }.size <= 1) return null
        endpoint = result.endpoint
        continuation = result.continuation
        retryCount = 0
        return distinctStatus(result.title, result.items, result.currentIndex ?: 0)
    }

    /** Drops repeats (the automix can start with the tapped song again), keeping the selected one. */
    private fun distinctStatus(
        title: String?,
        items: List<com.metrolist.innertube.models.SongItem>,
        index: Int,
    ): Queue.Status {
        val selectedId = items.getOrNull(index)?.id
        val unique = items.distinctBy { it.id }
        return Queue.Status(
            title = title,
            items = unique.map { it.toMediaItem() },
            mediaItemIndex = unique.indexOfFirst { it.id == selectedId }.coerceAtLeast(0),
        )
    }

    override fun hasNextPage(): Boolean = continuation != null

    override suspend fun nextPage(): List<MediaItem> {
        return withContext(IO) {
            var lastException: Throwable? = null

            for (attempt in 0..maxRetries) {
                try {
                    val nextResult = YouTube.next(endpoint, continuation).getOrThrow()
                    trackSuggestions(nextResult)
                    endpoint = nextResult.endpoint
                    continuation = nextResult.continuation
                    retryCount = 0
                    return@withContext nextResult.items.map { it.toMediaItem() }
                } catch (e: Exception) {
                    lastException = e
                    retryCount++
                    if (retryCount >= maxRetries) {
                        continuation = null // Stop trying to load more
                    }
                }
            }
            throw lastException ?: Exception("Failed to get next page")
        }
    }

    companion object {
        /**
         * Creates a radio queue based on a song.
         * Explicitly requests the RDAMVM playlist to trigger automotive/radio mixing.
         */
        fun radio(song: MediaMetadata): YouTubeQueue {
            return YouTubeQueue(
                WatchEndpoint(
                    videoId = song.id,
                    playlistId = "RDAMVM${song.id}"
                ),
                song
            )
        }
    }
}
