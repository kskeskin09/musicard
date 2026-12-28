/**
 * Musicard (C) 2026, based on Metrolist
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.playback.karaoke

import android.app.ActivityManager
import android.content.Context
import android.os.Process
import android.os.SystemClock
import androidx.core.content.edit
import androidx.core.content.getSystemService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File
import java.io.IOException
import java.util.concurrent.Executors
import kotlin.coroutines.coroutineContext

/**
 * Separates the voice of the playing song with the AI model, starting where the song is, and then
 * gets the next songs ready. Only a few songs are kept, in temporary files.
 */
class KaraokePreparer(
    private val context: Context,
    private val decoder: SongDecoder,
    /** Position of the playing song in milliseconds. */
    private val position: suspend () -> Long,
    /** The songs to get ready after the playing one, in the order they will play. */
    private val nextSongs: suspend () -> List<String>,
) {
    // The graphics chip can only be used from the thread that set it up.
    private val executor =
        Executors.newSingleThreadExecutor {
            // Behind everything the user sees and hears. The model's own threads take this over.
            Thread(
                {
                    Process.setThreadPriority(Process.THREAD_PRIORITY_DEFAULT + 5 * Process.THREAD_PRIORITY_LESS_FAVORABLE)
                    it.run()
                },
                "karaoke",
            )
        }
    private val dispatcher = executor.asCoroutineDispatcher()
    private val folder = File(context.cacheDir, "karaoke")
    private val order = ArrayDeque<String>()
    private val preferences = context.getSharedPreferences("karaoke_model", Context.MODE_PRIVATE)
    private var isFolderClean = false
    private var keptSongs = KEPT_SONGS
    private var playingSong: String? = null

    /** Prepares the playing song. Returns whether it makes sense to go on with the songs after it. */
    suspend fun prepare(
        songId: String,
        model: KaraokeModel,
    ): Boolean =
        withContext(dispatcher) {
            playingSong = songId
            var problem: Karaoke.Problem? = null
            try {
                problem = prepareWithRetries(songId, model, isPlaying = true)
                if (problem != null) Karaoke.preparation.value = Karaoke.Preparation(songId, 0f, problem)
            } finally {
                if (problem == null) Karaoke.preparation.value = null
            }
            problem.concernsOnlyOneSong()
        }

    /** Prepares the songs after the playing one, [songId]. Returns when there is nothing left to do. */
    suspend fun prepareNext(
        songId: String,
        model: KaraokeModel,
    ) = withContext(dispatcher) {
        val tried = mutableSetOf(songId)
        while (true) {
            // Asked again each time, as the queue may have changed in the meantime.
            val songs = nextSongs()
            keptSongs = maxOf(KEPT_SONGS, songs.size + 2)
            val next = songs.firstOrNull(tried::add) ?: break
            if (!prepareWithRetries(next, model, isPlaying = false).concernsOnlyOneSong()) break
        }
    }

    private fun Karaoke.Problem?.concernsOnlyOneSong() =
        this == null || this == Karaoke.Problem.SONG || this == Karaoke.Problem.TOO_LONG

    /** Drops all separated songs. Whatever is still running has to be cancelled first. */
    fun release() {
        executor.execute {
            Karaoke.tracks.values.forEach(KaraokeTrack::delete)
            Karaoke.tracks.clear()
        }
        executor.shutdown()
    }

    /** Returns what went wrong, or null. */
    private suspend fun prepareWithRetries(
        songId: String,
        model: KaraokeModel,
        isPlaying: Boolean,
    ): Karaoke.Problem? {
        if (isPlaying) Karaoke.preparation.value = Karaoke.Preparation(songId, 0f)
        repeat(ATTEMPTS) { attempt ->
            // The song may still be loading on a weak connection.
            if (attempt > 0) delay(RETRY_MS)
            val track =
                try {
                    Karaoke.tracks[songId]?.takeIf { it.model == model }
                        ?: decode(songId, model, isPlaying)
                        ?: return Karaoke.Problem.TOO_LONG
                } catch (e: CancellationException) {
                    throw e
                } catch (e: NoRoomException) {
                    return e.problem
                } catch (e: Exception) {
                    Timber.tag(TAG).w(e, "Could not read $songId")
                    return@repeat
                }
            remember(track)
            return try {
                if (!track.isComplete) separate(track, isPlaying)
                null
            } catch (e: CancellationException) {
                throw e
            } catch (e: NoRoomException) {
                e.problem
            } catch (e: OutOfMemoryError) {
                Karaoke.Problem.MEMORY
            } catch (e: Exception) {
                Timber.tag(TAG).w(e, "Could not separate $songId")
                Karaoke.Problem.MODEL
            }
        }
        return Karaoke.Problem.SONG
    }

    private suspend fun decode(
        songId: String,
        model: KaraokeModel,
        isPlaying: Boolean,
    ): KaraokeTrack? {
        if (!isFolderClean) {
            // Left over from the last time the app ran.
            folder.deleteRecursively()
            isFolderClean = true
        }
        folder.mkdirs()
        if (folder.usableSpace < MIN_FREE_BYTES) throw NoRoomException(Karaoke.Problem.STORAGE)
        val mix = File.createTempFile("mix", null, folder)
        val vocals = File.createTempFile("vocals", null, folder)
        try {
            val job = coroutineContext
            val result =
                decoder.decode(songId, mix) {
                    job.ensureActive()
                    if (isPlaying) Karaoke.preparation.value = Karaoke.Preparation(songId, it * DECODING_SHARE)
                }
            if (result != null) return KaraokeTrack(songId, result.sampleRate, result.frames, model, mix, vocals)
        } catch (e: Exception) {
            mix.delete()
            vocals.delete()
            throw e
        }
        mix.delete()
        vocals.delete()
        return null
    }

    private fun remember(track: KaraokeTrack) {
        val old = Karaoke.tracks.put(track.songId, track)
        if (old !== track) old?.delete()
        order.remove(track.songId)
        order.addLast(track.songId)
        while (order.size > keptSongs) {
            // The queue may have changed many times since the playing song was prepared.
            val oldest = order.first { it != playingSong }
            order.remove(oldest)
            Karaoke.tracks.remove(oldest)?.delete()
        }
    }

    private suspend fun separate(
        track: KaraokeTrack,
        isPlaying: Boolean,
    ) {
        if (gpuCrashes < MAX_GPU_CRASHES) {
            // Counted first: if the graphics driver takes the whole app down, this is all that is left.
            preferences.edit(commit = true) { putInt(GPU_CRASHES, gpuCrashes + 1) }
            try {
                val model = LiteRtVocalModel(track.model.file(context), track.model.shape, onGpu = true)
                separateWith(model, track, isPlaying) {
                    preferences.edit { putInt(GPU_CRASHES, 0) }
                }
                return
            } catch (e: CancellationException) {
                preferences.edit { putInt(GPU_CRASHES, 0) }
                throw e
            } catch (e: Exception) {
                preferences.edit { putInt(GPU_CRASHES, MAX_GPU_CRASHES) }
                Timber.tag(TAG).w(e, "The graphics chip can't run the model")
            }
        }
        val memory = ActivityManager.MemoryInfo()
        context.getSystemService<ActivityManager>()?.getMemoryInfo(memory)
        if (memory.availMem < track.model.freeMemory) throw NoRoomException(Karaoke.Problem.MEMORY)
        separateWith(LiteRtVocalModel(track.model.file(context), track.model.shape, onGpu = false), track, isPlaying) {}
    }

    private suspend fun separateWith(
        model: VocalModel,
        track: KaraokeTrack,
        isPlaying: Boolean,
        onFirstPiece: () -> Unit,
    ) = model.use {
        val separator = MdxVocalSeparator(model)
        var pieceMs = 0L
        var isFirst = true
        while (true) {
            coroutineContext.ensureActive()
            if (isPlaying) {
                val separated = track.readyPieces.toFloat() / track.pieces
                Karaoke.preparation.value =
                    Karaoke.Preparation(track.songId, DECODING_SHARE + (1f - DECODING_SHARE) * separated)
            }
            // Skips what will have been played by the time it is done.
            val from = if (isPlaying) position() + pieceMs else 0
            val piece = nextPiece(track, from) ?: break
            val start = SystemClock.elapsedRealtime()
            separator.separate(track, piece)
            pieceMs = SystemClock.elapsedRealtime() - start
            Timber.tag(TAG).d("Piece $piece of ${track.pieces} took $pieceMs ms")
            if (isFirst) onFirstPiece()
            isFirst = false
        }
    }

    private fun nextPiece(
        track: KaraokeTrack,
        fromMs: Long,
    ): Int? {
        val frame = (fromMs * track.sampleRate / 1000).coerceIn(0, track.frames - 1L).toInt()
        val first = track.pieceAt(frame)
        return (first until track.pieces).firstOrNull { !track.isPieceReady(it) }
            ?: (first - 1 downTo 0).firstOrNull { !track.isPieceReady(it) }
    }

    private class NoRoomException(
        val problem: Karaoke.Problem,
    ) : IOException()

    private val gpuCrashes
        get() = preferences.getInt(GPU_CRASHES, 0)

    private companion object {
        const val TAG = "KaraokePreparer"
        const val GPU_CRASHES = "gpuCrashes"
        const val MAX_GPU_CRASHES = 2

        /** At least the song before, the playing one and the next. */
        const val KEPT_SONGS = 3
        const val ATTEMPTS = 3
        const val RETRY_MS = 15_000L

        /** How much of the shown progress is for reading the song, before it is separated. */
        const val DECODING_SHARE = 0.1f
        const val MIN_FREE_BYTES = 500_000_000L
    }
}
