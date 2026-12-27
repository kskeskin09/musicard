/**
 * Musicard (C) 2026, based on Metrolist
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.playback.karaoke

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteOrder
import java.nio.ShortBuffer
import java.nio.channels.FileChannel
import java.util.concurrent.atomic.AtomicIntegerArray

/**
 * A decoded song and its separated voice, kept in two temporary files (16-bit stereo). The voice
 * is filled in piece by piece, so the parts that are ready can already be played.
 */
class KaraokeTrack(
    val songId: String,
    val sampleRate: Int,
    val frames: Int,
    val model: KaraokeModel,
    private val mixFile: File,
    private val vocalsFile: File,
) {
    /** How much is separated in one go, in samples at the model's own rate. */
    private val pieceFrames = model.shape.pieceFrames

    private val mix = map(mixFile, FileChannel.MapMode.READ_ONLY)
    private val vocals = map(vocalsFile, FileChannel.MapMode.READ_WRITE)

    val pieces: Int = pieceAt(frames - 1) + 1
    private val ready = AtomicIntegerArray(pieces)

    /** How far the live audio is ahead of the files, in samples. Found and used by the player only. */
    var liveOffset: Int? = null

    val readyPieces: Int
        get() = (0 until pieces).count { ready.get(it) != 0 }

    val isComplete: Boolean
        get() = readyPieces == pieces

    /** The piece that [frame] belongs to. Pieces are what the model separates in one go. */
    fun pieceAt(frame: Int): Int =
        (frame.toLong() * MdxVocalSeparator.SAMPLE_RATE / sampleRate / pieceFrames).toInt()

    fun pieceStart(piece: Int): Int {
        val numerator = piece.toLong() * pieceFrames * sampleRate
        return ((numerator + MdxVocalSeparator.SAMPLE_RATE - 1) / MdxVocalSeparator.SAMPLE_RATE)
            .coerceAtMost(frames.toLong())
            .toInt()
    }

    fun isPieceReady(piece: Int): Boolean = ready.get(piece) != 0

    fun markReady(piece: Int) = ready.set(piece, 1)

    /** Whether the voice is known for [count] frames from [from]. Outside the song there is none. */
    fun isReady(
        from: Int,
        count: Int,
    ): Boolean {
        val first = from.coerceAtLeast(0)
        val last = (from + count - 1).coerceAtMost(frames - 1)
        if (last < first) return false
        return (pieceAt(first)..pieceAt(last)).all(::isPieceReady)
    }

    fun readMix(
        from: Int,
        left: FloatArray,
        right: FloatArray,
        count: Int = left.size,
    ) = read(mix, from, left, right, count)

    fun readVocals(
        from: Int,
        left: FloatArray,
        right: FloatArray,
        count: Int = left.size,
    ) = read(vocals, from, left, right, count)

    fun writeVocals(
        frame: Int,
        left: Float,
        right: Float,
    ) {
        vocals.put(2 * frame, toShort(left))
        vocals.put(2 * frame + 1, toShort(right))
    }

    fun delete() {
        mixFile.delete()
        vocalsFile.delete()
    }

    private fun read(
        source: ShortBuffer,
        from: Int,
        left: FloatArray,
        right: FloatArray,
        count: Int,
    ) {
        for (i in 0 until count) {
            val frame = from + i
            if (frame in 0 until frames) {
                left[i] = source.get(2 * frame) * SHORT_TO_FLOAT
                right[i] = source.get(2 * frame + 1) * SHORT_TO_FLOAT
            } else {
                left[i] = 0f
                right[i] = 0f
            }
        }
    }

    private fun map(
        file: File,
        mode: FileChannel.MapMode,
    ): ShortBuffer {
        val writable = mode == FileChannel.MapMode.READ_WRITE
        return RandomAccessFile(file, if (writable) "rw" else "r").use {
            val bytes = frames * BYTES_PER_FRAME
            if (writable) it.setLength(bytes)
            it.channel
                .map(mode, 0, bytes)
                .order(ByteOrder.LITTLE_ENDIAN)
                .asShortBuffer()
        }
    }

    companion object {
        const val BYTES_PER_FRAME = 4L
        const val SHORT_TO_FLOAT = 1f / 32_768f

        fun toShort(sample: Float): Short = (sample * 32_768f).coerceIn(-32_768f, 32_767f).toInt().toShort()
    }
}
