/**
 * Musicard (C) 2026, based on Metrolist
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.playback.karaoke

import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaFormat
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.exoplayer.MediaExtractorCompat
import androidx.media3.extractor.ExtractorsFactory
import java.io.BufferedOutputStream
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Decodes whole songs to 16-bit stereo files. */
@OptIn(UnstableApi::class)
class SongDecoder(
    private val songs: DataSource.Factory,
    private val extractors: ExtractorsFactory,
) {
    class Result(
        val sampleRate: Int,
        val frames: Int,
    )

    /** Null if the song is too long. Blocking; [onProgress] gets 0..1 and can throw to stop it. */
    fun decode(
        songId: String,
        target: File,
        onProgress: (Float) -> Unit,
    ): Result? {
        // The player's data source finds songs by this key, which the extractor doesn't set.
        val song = ResolvingDataSource.Factory(songs) { it.buildUpon().setKey(songId).build() }
        val extractor = MediaExtractorCompat(extractors, song)
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(Uri.parse(songId), 0)
            val track =
                (0 until extractor.trackCount).firstOrNull {
                    extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
                } ?: throw IOException("No sound in $songId")
            val format = extractor.getTrackFormat(track)
            val durationUs = if (format.containsKey(MediaFormat.KEY_DURATION)) format.getLong(MediaFormat.KEY_DURATION) else 0L
            if (durationUs > MAX_SECONDS * 1_000_000L) return null
            extractor.selectTrack(track)
            codec = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
            codec.configure(format, null, null, 0)
            codec.start()
            return BufferedOutputStream(target.outputStream(), OUTPUT_BUFFER).use {
                write(extractor, codec, it, durationUs, onProgress)
            }
        } finally {
            codec?.release()
            extractor.release()
        }
    }

    private fun write(
        extractor: MediaExtractorCompat,
        codec: MediaCodec,
        output: OutputStream,
        durationUs: Long,
        onProgress: (Float) -> Unit,
    ): Result? {
        val info = MediaCodec.BufferInfo()
        var sampleRate = 0
        var frames = 0
        var inputDone = false
        var waits = 0
        while (true) {
            onProgress(if (durationUs > 0) (info.presentationTimeUs.toFloat() / durationUs).coerceIn(0f, 1f) else 0f)
            if (!inputDone) {
                val index = codec.dequeueInputBuffer(TIMEOUT_US)
                if (index >= 0) {
                    val size = extractor.readSampleData(codec.getInputBuffer(index)!!, 0)
                    if (size < 0) {
                        codec.queueInputBuffer(index, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        inputDone = true
                    } else {
                        codec.queueInputBuffer(index, 0, size, extractor.sampleTime, 0)
                        extractor.advance()
                    }
                }
            }

            val index = codec.dequeueOutputBuffer(info, TIMEOUT_US)
            if (index < 0) {
                if (inputDone && index == MediaCodec.INFO_TRY_AGAIN_LATER && ++waits > MAX_WAITS) {
                    throw IOException("The decoder stopped")
                }
                continue
            }
            waits = 0
            if (info.size > 0) {
                val format = codec.getOutputFormat(index)
                val rate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                if (sampleRate == 0) {
                    sampleRate = rate
                    // Songs don't always start at zero; the position in the file has to match the time.
                    val lead = (info.presentationTimeUs.coerceIn(0, MAX_LEAD_US) * rate / 1_000_000).toInt()
                    output.write(ByteArray(lead * KaraokeTrack.BYTES_PER_FRAME.toInt()))
                    frames = lead
                }
                if (rate != sampleRate || !isPcm16(format)) throw IOException("Unexpected sound format $format")
                val stereo = stereo(codec.getOutputBuffer(index)!!, info, format.getInteger(MediaFormat.KEY_CHANNEL_COUNT))
                output.write(stereo)
                frames += stereo.size / KaraokeTrack.BYTES_PER_FRAME.toInt()
            }
            codec.releaseOutputBuffer(index, false)
            if (frames > MAX_SECONDS * sampleRate) return null
            if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
        }
        if (frames == 0) throw IOException("The song is empty")
        // Songs can come in parts while they aren't stored yet; a later try gets all of it.
        if (frames * 1_000_000.0 / sampleRate < durationUs * MIN_SHARE) throw IOException("Only a part of the song was there")
        return Result(sampleRate, frames)
    }

    private fun isPcm16(format: MediaFormat) =
        !format.containsKey(MediaFormat.KEY_PCM_ENCODING) ||
            format.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_16BIT

    private fun stereo(
        buffer: ByteBuffer,
        info: MediaCodec.BufferInfo,
        channels: Int,
    ): ByteArray {
        val samples =
            buffer
                .duplicate()
                .apply {
                    position(info.offset)
                    limit(info.offset + info.size)
                }.order(ByteOrder.nativeOrder())
                .asShortBuffer()
        val frames = samples.remaining() / channels
        val result = ByteBuffer.allocate(frames * KaraokeTrack.BYTES_PER_FRAME.toInt()).order(ByteOrder.LITTLE_ENDIAN)
        for (frame in 0 until frames) {
            val left = samples[frame * channels]
            result.putShort(left)
            result.putShort(if (channels > 1) samples[frame * channels + 1] else left)
        }
        return result.array()
    }

    private companion object {
        const val MAX_SECONDS = 15 * 60
        const val MIN_SHARE = 0.95
        const val MAX_LEAD_US = 1_000_000L
        const val TIMEOUT_US = 5_000L
        const val MAX_WAITS = 200
        const val OUTPUT_BUFFER = 256 * 1024
    }
}
