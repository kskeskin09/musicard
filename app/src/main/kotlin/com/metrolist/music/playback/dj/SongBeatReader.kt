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
import androidx.media3.exoplayer.MediaExtractorCompat
import androidx.media3.extractor.ExtractorsFactory
import timber.log.Timber
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Finds the beats at the start and the end of songs. It never uses the network itself: it reads
 * what the player has already stored, or bytes handed to it.
 *
 * @param storedSongs opens a stored song by its media id and fails on parts that are missing
 */
@OptIn(UnstableApi::class)
class SongBeatReader(
    private val storedSongs: DataSource.Factory,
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

    /** Null when not enough of the song is stored yet. Blocking; call it off the main thread. */
    @Synchronized
    fun beginning(
        mediaId: String,
        isActive: () -> Boolean,
    ): Reading? = beginnings[mediaId] ?: read(mediaId, 0, PIECE_MS, isActive)?.also {
            beginnings.put(mediaId, it)
            if (it.error == null) tempos.put(mediaId, SongTempos.Part.BEGINNING, it.grid?.bpm)
        }

    /** Null when the end of the song is not stored yet. Blocking; call it off the main thread. */
    @Synchronized
    fun ending(
        mediaId: String,
        durationMs: Long,
        isActive: () -> Boolean,
    ): Reading? =
        endings[mediaId]
            ?: read(mediaId, (durationMs - PIECE_MS).coerceAtLeast(0), durationMs, isActive)
                ?.also {
                    endings.put(mediaId, it)
                    if (it.error == null) tempos.put(mediaId, SongTempos.Part.ENDING, it.grid?.bpm)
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
        tempos.put(mediaId, SongTempos.Part.BEGINNING, reading.grid?.bpm)
    }

    private fun read(
        mediaId: String,
        fromMs: Long,
        toMs: Long,
        isActive: () -> Boolean,
    ): Reading? =
        try {
            decode(mediaId, storedSongs, fromMs, toMs, isActive)
        } catch (e: IOException) {
            // A part that isn't stored yet.
            Timber.tag(TAG).d(e, "Could not read the beats of $mediaId")
            null
        } catch (e: Exception) {
            Timber.tag(TAG).w(e, "Could not decode $mediaId")
            Reading(grid = null, error = e.javaClass.simpleName)
        }

    private fun decode(
        mediaId: String,
        source: DataSource.Factory,
        fromMs: Long,
        toMs: Long,
        isActive: () -> Boolean,
    ): Reading? {
        val extractor = MediaExtractorCompat(extractors, source)
        var codec: MediaCodec? = null
        try {
            // The stored data is looked up by this uri, which is the media id.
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
            return analyze(extractor, codec, toMs, isActive)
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
        var startMs = 0.0
        var reachedMs = 0L
        var inputDone = false
        var waits = 0
        while (true) {
            if (!isActive()) return null
            if (!inputDone) {
                val index = codec.dequeueInputBuffer(CODEC_TIMEOUT_US)
                if (index >= 0) {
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
                if (inputDone && index == MediaCodec.INFO_TRY_AGAIN_LATER && ++waits > MAX_WAITS) return null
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
                val target =
                    analyzer ?: BeatAnalyzer(format.getInteger(MediaFormat.KEY_SAMPLE_RATE)).also {
                        analyzer = it
                        startMs = info.presentationTimeUs / 1000.0
                    }
                target.add(mono(codec.getOutputBuffer(index)!!, info, channels))
                reachedMs = info.presentationTimeUs / 1000
            }
            codec.releaseOutputBuffer(index, false)
            if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
        }
        if (reachedMs < toMs - MAX_MISSING_MS) return null
        return Reading(analyzer?.finish(startMs))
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
