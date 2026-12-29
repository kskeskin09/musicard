/**
 * Musicard (C) 2026, based on Metrolist
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.playback.dj

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Takes out the bass of a song during a blend, as two songs' bass at once sounds muddy. It follows
 * the position in the song, not the clock, as sound is processed well before it is heard.
 */
@OptIn(UnstableApi::class)
class BassCutAudioProcessor : BaseAudioProcessor() {
    private class SongCut(
        val songId: String,
        val cut: BassCut,
    )

    @Volatile private var songCut: SongCut? = null

    private var filters = emptyList<BassFilter>()
    private var bufferSong: String? = null
    private var bufferTimeUs = 0L
    private var song: String? = null
    private var startUs = C.TIME_UNSET
    private var frames = 0L

    /** Leaves all other songs untouched, and with null this one too. */
    fun setCut(
        songId: String,
        cut: BassCut?,
    ) {
        songCut = cut?.let { SongCut(songId, it) }
    }

    /** Tells which part of which song the next sound is. Called on the playback thread. */
    fun onSongPosition(
        songId: String?,
        timeUs: Long,
    ) {
        bufferSong = songId
        bufferTimeUs = timeUs
    }

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat = inputAudioFormat

    override fun onFlush(streamMetadata: AudioProcessor.StreamMetadata) {
        filters = emptyList()
        startUs = C.TIME_UNSET
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        if (!inputBuffer.hasRemaining()) return
        val output = replaceOutputBuffer(inputBuffer.remaining())
        inputBuffer.order(ByteOrder.nativeOrder())
        locate()
        val isFloat = inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT
        val isKnownFormat = isFloat || inputAudioFormat.encoding == C.ENCODING_PCM_16BIT
        val cut = songCut?.takeIf { it.songId == song && isKnownFormat }?.cut
        val count = inputBuffer.remaining() / inputAudioFormat.bytesPerFrame
        if (cut == null) {
            filters = emptyList()
            output.put(inputBuffer)
        } else {
            if (filters.isEmpty()) filters = List(inputAudioFormat.channelCount) { BassFilter(inputAudioFormat.sampleRate) }
            repeat(count) { frame ->
                val share = cut.at((startUs + (frames + frame) * C.MICROS_PER_SECOND / inputAudioFormat.sampleRate) / 1000.0).toFloat()
                for (filter in filters) {
                    if (isFloat) {
                        output.putFloat(filter.apply(inputBuffer.getFloat(), share))
                    } else {
                        val sample = inputBuffer.getShort().toFloat()
                        output.putShort(filter.apply(sample, share).roundToInt().coerceIn(-32_768, 32_767).toShort())
                    }
                }
            }
        }
        frames += count
        output.flip()
    }

    /** Without any cut the sample comes out exactly as it was. */
    private fun BassFilter.apply(
        sample: Float,
        share: Float,
    ): Float = sample + share * (next(sample) - sample)

    /** Works out where in the song the sound is, after a jump or when another song begins. */
    private fun locate() {
        val here = startUs + frames * C.MICROS_PER_SECOND / inputAudioFormat.sampleRate
        if (startUs != C.TIME_UNSET && song == bufferSong && abs(here - bufferTimeUs) < MAX_DRIFT_US) return
        song = bufferSong
        startUs = bufferTimeUs
        frames = 0
    }

    private companion object {
        /** A buffer may be handed over in parts and karaoke holds some sound back. */
        const val MAX_DRIFT_US = 200_000L
    }
}
