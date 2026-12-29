/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.playback.dj

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ShuffleOrder.DefaultShuffleOrder
import com.metrolist.music.playback.dj.SongTempos.Part
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import timber.log.Timber

/**
 * Tempo shuffle: sorts the songs still to come so that as many as possible fit the tempo of the
 * one before them. Tempos that aren't known yet are looked up one song at a time, for a limited
 * number of songs ahead, and the queue is sorted again as they come in.
 *
 * @param loadStart fetches the first part of a song in a light quality. Blocking.
 * @param songsAhead how many of the songs to come should have a known tempo
 * @param mayFetch whether [loadStart] may be used right now; stored songs are always looked at
 * @param isPinned songs the user put next themselves; they stay where they are
 * @param isSuggestion songs that only play after the queue's own songs
 */
@OptIn(UnstableApi::class)
class TempoShuffler(
    private val scope: CoroutineScope,
    private val player: () -> ExoPlayer,
    private val beats: SongBeatReader,
    private val tempos: SongTempos,
    private val loadStart: (mediaId: String) -> ByteArray,
    private val songsAhead: () -> Int,
    private val mayFetch: () -> Boolean,
    private val isPinned: (mediaId: String) -> Boolean,
    private val isSuggestion: (mediaId: String) -> Boolean,
) {
    private var job: Job? = null

    /** Songs, and whether their tempo was known, at the last sort. Without news the order stays. */
    private var sorted = emptyMap<String, Boolean>()

    /** Songs whose tempo could not be fetched; not tried again until the mode is turned on anew. */
    private val failed = HashSet<String>()

    /** Songs that are not on the phone, so their tempo has to wait until fetching is allowed. */
    private val notStored = HashSet<String>()

    /** Call when the mode is turned on; nothing is looked at before. */
    fun start() {
        sorted = emptyMap()
        failed.clear()
        notStored.clear()
        job?.cancel()
        job = scope.launch { run() }
    }

    fun stop() {
        job?.cancel()
        job = null
    }

    /** Call when another song starts, or when playing starts or stops. */
    fun refresh() {
        job?.cancel()
        // Nothing is loaded or analyzed while the music is paused.
        if (!player().isPlaying) return
        job =
            scope.launch {
                delay(SETTLE_MS)
                run()
            }
    }

    /** Call when the queue changes. Its own sorting ends up here too and must not start it again. */
    fun onQueueChanged() {
        if (upcoming().take(MAX_SORTED).any { it.mediaId !in sorted }) refresh()
    }

    private suspend fun run() {
        val songId = player().currentMediaItem?.mediaId ?: return
        withContext(Dispatchers.IO) { tempos.get(songId, Part.BEGINNING) } // reads the saved file once
        if (tempos.get(songId, Part.BEGINNING) == null) lookUp(songId)
        sort()

        var lookedUp = 0
        var found = 0
        while (player().currentMediaItem?.mediaId == songId) {
            val songs = upcoming().take(MAX_SORTED)
            val settled = songs.count { tempos.get(it.mediaId, Part.BEGINNING) != null || it.mediaId in failed }
            if (!shouldMeasureMore(settled, found, songsAhead())) break
            val unknown =
                songs
                    .firstOrNull {
                        tempos.get(it.mediaId, Part.BEGINNING) == null && it.mediaId !in failed &&
                            (mayFetch() || it.mediaId !in notStored)
                    }
                    ?: break
            lookUp(unknown.mediaId)
            if (tempos.get(unknown.mediaId, Part.BEGINNING) != null) found++
            // Every sort may change the visible queue, so do it often only until a fitting song is next.
            if (++lookedUp % SORT_EVERY == 0 || !nextFits()) sort()
            if (unknown.mediaId !in notStored) delay(LOOKUP_PAUSE_MS)
        }
        sort()

        // Most songs keep one tempo. If this one doesn't, its end is what the next one must fit.
        while (player().currentMediaItem?.mediaId == songId && tempos.get(songId, Part.ENDING) == null) {
            // The playing song may not have been loaded far enough before.
            if (tempos.get(songId, Part.BEGINNING) == null &&
                withContext(Dispatchers.Default) { beats.beginning(songId) { isActive } } != null
            ) {
                sort()
            }
            val duration = player().duration
            val reading = if (duration > 0) withContext(Dispatchers.Default) { beats.ending(songId, duration) { isActive } } else null
            if (reading?.error != null) break
            if (reading == null) delay(ENDING_RETRY_MS)
        }
        if (player().currentMediaItem?.mediaId == songId) sort()
    }

    private suspend fun lookUp(mediaId: String) {
        try {
            val stored = withContext(Dispatchers.Default) { beats.beginning(mediaId) { isActive } }
            if (stored != null) {
                if (stored.error != null) failed.add(mediaId)
                return
            }
            if (!mayFetch()) {
                notStored.add(mediaId)
                return
            }
            notStored.remove(mediaId)
            val start = runInterruptible(Dispatchers.IO) { loadStart(mediaId) }
            withContext(Dispatchers.Default) { beats.tempoOf(mediaId, start) { isActive } }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Timber.tag(TAG).d(e, "Could not look up the tempo of $mediaId")
        }
        if (tempos.get(mediaId, Part.BEGINNING) == null) failed.add(mediaId)
    }

    private fun currentTempo(): SongTempos.Tempo? {
        val songId = player().currentMediaItem?.mediaId ?: return null
        return tempos.get(songId, Part.ENDING) ?: tempos.get(songId, Part.BEGINNING)
    }

    private fun fits(
        bpm: Double?,
        song: Upcoming,
    ): Boolean {
        val next = tempos.get(song.mediaId, Part.BEGINNING)?.bpm
        return bpm != null && next != null && DjTransition.tempoRatio(bpm, next) != null
    }

    private fun nextFits(): Boolean = upcoming().firstOrNull()?.let { fits(currentTempo()?.bpm, it) } ?: true

    private suspend fun sort() {
        val all = upcoming()
        val songs = all.take(MAX_SORTED)
        val known = songs.associate { it.mediaId to (tempos.get(it.mediaId, Part.BEGINNING) != null) }
        val tempo = currentTempo()
        val bpm = tempo?.bpm
        val pinned = songs.takeWhile { isPinned(it.mediaId) }
        val hasNews = known.any { (id, isKnown) -> sorted[id] == null || (isKnown && sorted[id] == false) }
        val canImproveNext = pinned.isEmpty() && !nextFits() && songs.any { fits(bpm, it) }
        sorted = known
        if (!hasNews && !canImproveNext) return

        // A next song that already fits stays, and so does any next song once the end is near.
        val player = player()
        val isEndNear = player.duration > 0 && player.currentPosition > DjTransition.earliestStartMs(player.duration.toDouble()) - NEXT_LOCKED_MS
        val fixed = pinned.ifEmpty { songs.take(1).filter { isEndNear || fits(bpm, it) } }
        val (suggested, own) = songs.drop(fixed.size).partition { isSuggestion(it.mediaId) }
        val order =
            withContext(Dispatchers.Default) {
                val result = ArrayList(fixed)
                for (part in listOf(own, suggested)) {
                    val before = result.lastOrNull()?.let { tempos.get(it.mediaId, Part.BEGINNING) } ?: tempo
                    tempoOrder(before, part.map { tempos.get(it.mediaId, Part.BEGINNING) }).mapTo(result) { part[it] }
                }
                result
            }
        // Leave it for the next round when the queue changed meanwhile.
        if (upcoming() == all) apply(order + all.drop(songs.size))
    }

    private data class Upcoming(
        val uid: Any,
        val mediaId: String,
    )

    /** The songs after the current one in shuffle order. */
    private fun upcoming(): List<Upcoming> {
        val player = player()
        if (!player.shuffleModeEnabled) return emptyList()
        val timeline = player.currentTimeline
        val order = playOrder(timeline)
        val window = Timeline.Window()
        return order.drop(order.indexOf(player.currentMediaItemIndex) + 1).map {
            timeline.getWindow(it, window)
            Upcoming(window.uid, window.mediaItem.mediaId)
        }
    }

    private fun apply(songs: List<Upcoming>) {
        val player = player()
        val timeline = player.currentTimeline
        val order = playOrder(timeline)
        val played = order.take(order.indexOf(player.currentMediaItemIndex) + 1)
        val window = Timeline.Window()
        val indexByUid = order.associateBy { timeline.getWindow(it, window).uid }
        val sortedOrder = played + songs.mapNotNull { indexByUid[it.uid] }
        if (sortedOrder.size != timeline.windowCount || sortedOrder == order) return
        Timber.tag(TAG).d("Sorted ${songs.size} songs by tempo")
        player.setShuffleOrder(DefaultShuffleOrder(sortedOrder.toIntArray(), System.currentTimeMillis()))
    }

    private fun playOrder(timeline: Timeline): List<Int> {
        val order = ArrayList<Int>(timeline.windowCount)
        var index = timeline.getFirstWindowIndex(true)
        while (index != C.INDEX_UNSET && order.size < timeline.windowCount) {
            order.add(index)
            index = timeline.getNextWindowIndex(index, Player.REPEAT_MODE_OFF, true)
        }
        return order
    }

    private companion object {
        const val TAG = "TempoShuffler"
        const val SETTLE_MS = 1_500L
        const val LOOKUP_PAUSE_MS = 500L
        const val ENDING_RETRY_MS = 5_000L
        const val NEXT_LOCKED_MS = 15_000L
        const val SORT_EVERY = 10
        const val MAX_SORTED = 300
    }
}

/**
 * Songs that fit nothing gather at the end of the queue. So that they can't use up the whole
 * number, at least one new song is measured during every song.
 *
 * @param settled songs to come that need no measuring anymore
 * @param found songs measured since the playing song started
 */
internal fun shouldMeasureMore(
    settled: Int,
    found: Int,
    songsAhead: Int,
): Boolean = settled < songsAhead || found < 1
