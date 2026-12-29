/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.playback.dj

import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaFormat
import android.net.Uri
import android.util.LruCache
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.ByteArrayDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.exoplayer.MediaExtractorCompat
import androidx.media3.extractor.ExtractorsFactory
import timber.log.Timber
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Finds the beats at the start and the end of songs.
 *
 * @param storedSongs opens a stored song by its media id and fails on parts that are missing
 * @param songs the same, but loads the missing parts. Only used where the caller allows it
 */
@OptIn(UnstableApi::class)
class SongBeatReader(
    private val storedSongs: DataSource.Factory,
    private val songs: DataSource.Factory,
    private val extractors: ExtractorsFactory,
    private val tempos: SongTempos,
) {
    /**
     * What was found in a song; [grid] is null when it has no steady beat, or when the phone could
     * not decode it, which [error] tells.
     */
    class Reading(
        val grid: BeatGrid?,
        val error: String? = null,
    )

    private val beginnings = LruCache<String, Reading>(REMEMBERED_SONGS)
    private val endings = LruCache<String, Reading>(REMEMBERED_SONGS)

    /**
     * Null when not enough of the song is stored yet, or with [mayLoad] when it could not be
     * loaded. Blocking; call it off the main thread.
     */
    @Synchronized
    fun beginning(
        mediaId: String,
        mayLoad: Boolean = false,
        isActive: () -> Boolean,
    ): Reading? = beginnings[mediaId] ?: read(mediaId, 0, PIECE_MS, mayLoad, isActive)?.also {
            beginnings.put(mediaId, it)
            if (it.error == null) tempos.put(mediaId, SongTempos.Part.BEGINNING, it.grid?.bpm, it.grid?.key)
        }

    /** The same for the end of the song. */
    @Synchronized
    fun ending(
        mediaId: String,
        durationMs: Long,
        mayLoad: Boolean = false,
        isActive: () -> Boolean,
    ): Reading? =
        endings[mediaId]
            ?: read(mediaId, (durationMs - PIECE_MS).coerceAtLeast(0), durationMs, mayLoad, isActive)
                ?.also {
                    endings.put(mediaId, it)
                    if (it.error == null) tempos.put(mediaId, SongTempos.Part.ENDING, it.grid?.bpm, it.grid?.key)
                }

    /**
     * Finds the tempo in the first bytes of a song that is not stored, and remembers it. Blocking;
     * call it off the main thread.
     */
    fun tempoOf(
        mediaId: String,
        firstBytes: ByteArray,
        isActive: () -> Boolean,
    ) {
        val reading = decode(mediaId, { ByteArrayDataSource(firstBytes) }, 0, SHORT_PIECE_MS, isActive) ?: return
        tempos.put(mediaId, SongTempos.Part.BEGINNING, reading.grid?.bpm, reading.grid?.key)
    }

    private fun read(
        mediaId: String,
        fromMs: Long,
        toMs: Long,
        mayLoad: Boolean,
        isActive: () -> Boolean,
    ): Reading? =
        try {
            decode(mediaId, if (mayLoad) songs else storedSongs, fromMs, toMs, isActive)
        } catch (e: IOException) {
            // A part that isn't stored yet, or a failed connection.
            Timber.tag(TAG).d(e, "Could not read the beats of $mediaId")
            null
        } catch (e: Exception) {
            Timber.tag(TAG).w(e, "Could not decode $mediaId")
            if (isActive()) Reading(grid = null, error = e.javaClass.simpleName) else null
        }

    private fun decode(
        mediaId: String,
        source: DataSource.Factory,
        fromMs: Long,
        toMs: Long,
        isActive: () -> Boolean,
    ): Reading? {
        // Songs are stored under their media id. Without this key the extractor looks for them by
        // address, and after a jump that is the server YouTube redirected to, so nothing is found.
        val song = ResolvingDataSource.Factory(source) { it.buildUpon().setKey(mediaId).build() }
        val extractor = MediaExtractorCompat(extractors, song)
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(Uri.parse(mediaId), 0)
            val track =
                (0 until extractor.trackCount).firstOrNull {
                    extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
                } ?: return null
            val format = extractor.getTrackFormat(track)
            extractor.selectTrack(track)
            extractor.seekTo(fromMs * 1000, MediaExtractorCompat.SEEK_TO_PREVIOUS_SYNC)

            codec = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
            codec.configure(format, null, null, 0)
            codec.start()
            // A short song ends before the wanted piece does.
            val songEndMs = if (format.containsKey(MediaFormat.KEY_DURATION)) format.getLong(MediaFormat.KEY_DURATION) / 1000 else toMs
            return analyze(extractor, codec, if (songEndMs > 0) minOf(toMs, songEndMs) else toMs, isActive)
        } finally {
            codec?.release()
            extractor.release()
        }
    }

    private fun analyze(
        extractor: MediaExtractorCompat,
        codec: MediaCodec,
        toMs: Long,
        isActive: () -> Boolean,
    ): Reading? {
        val info = MediaCodec.BufferInfo()
        var analyzer: BeatAnalyzer? = null
        var meter: Loudness.Meter? = null
        var keyFinder: SongKey.Finder? = null
        var startMs = 0.0
        var reachedMs = 0L
        var inputDone = false
        var waits = 0
        while (true) {
            if (!isActive()) return null
            var fed = false
            if (!inputDone) {
                val index = codec.dequeueInputBuffer(CODEC_TIMEOUT_US)
                if (index >= 0) {
                    fed = true
                    val size = extractor.readSampleData(codec.getInputBuffer(index)!!, 0)
                    if (size < 0 || extractor.sampleTime > toMs * 1000) {
                        codec.queueInputBuffer(index, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        inputDone = true
                    } else {
                        codec.queueInputBuffer(index, 0, size, extractor.sampleTime, 0)
                        extractor.advance()
                    }
                }
            }

            val index = codec.dequeueOutputBuffer(info, CODEC_TIMEOUT_US)
            if (index < 0) {
                if (fed || index != MediaCodec.INFO_TRY_AGAIN_LATER) {
                    waits = 0
                } else if (++waits > MAX_WAITS) {
                    return Reading(grid = null, error = "decoder stopped")
                }
                continue
            }
            waits = 0
            if (info.size > 0) {
                val format = codec.outputFormat
                val channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                val pcm16 =
                    !format.containsKey(MediaFormat.KEY_PCM_ENCODING) ||
                        format.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_16BIT
                if (!pcm16) return Reading(grid = null, error = "PCM")
                val samples = mono(codec.getOutputBuffer(index)!!, info, channels)
                val target =
                    analyzer ?: BeatAnalyzer(format.getInteger(MediaFormat.KEY_SAMPLE_RATE)).also {
                        analyzer = it
                        startMs = info.presentationTimeUs / 1000.0
                        meter = Loudness.Meter(format.getInteger(MediaFormat.KEY_SAMPLE_RATE), startMs)
                        keyFinder = SongKey.Finder(format.getInteger(MediaFormat.KEY_SAMPLE_RATE))
                    }
                target.add(samples)
                meter?.add(samples)
                keyFinder?.add(samples)
                reachedMs = info.presentationTimeUs / 1000
            }
            codec.releaseOutputBuffer(index, false)
            if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
        }
        if (reachedMs < toMs - MAX_MISSING_MS) return null
        return Reading(analyzer?.finish(startMs)?.copy(loudness = meter?.finish(), key = keyFinder?.finish()))
    }

    private fun mono(
        buffer: ByteBuffer,
        info: MediaCodec.BufferInfo,
        channels: Int,
    ): FloatArray {
        val samples =
            buffer
                .duplicate()
                .apply {
                    position(info.offset)
                    limit(info.offset + info.size)
                }.order(ByteOrder.nativeOrder())
                .asShortBuffer()
        return FloatArray(samples.remaining() / channels) { frame ->
            var sum = 0
            for (channel in 0 until channels) sum += samples[frame * channels + channel]
            sum / (32_768f * channels)
        }
    }

    companion object {
        /** How much of the start and the end of a song is looked at. */
        private const val PIECE_MS = 45_000L

        /** Enough to tell just the tempo, to spare data. */
        const val SHORT_PIECE_MS = 30_000L

        private const val TAG = "SongBeatReader"
        private const val REMEMBERED_SONGS = 16
        private const val MAX_MISSING_MS = 2_000L
        private const val CODEC_TIMEOUT_US = 5_000L
        private const val MAX_WAITS = 200
    }
}
