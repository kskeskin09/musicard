/**
 * Musicard (C) 2026, based on Metrolist
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.playback.dj

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt

class BassCutAudioProcessorTest {
    private val processor =
        BassCutAudioProcessor().apply {
            configure(AudioProcessor.AudioFormat(RATE, 2, C.ENCODING_PCM_16BIT))
            flush(AudioProcessor.StreamMetadata.DEFAULT)
        }

    private fun tone(hz: Double) = ShortArray(RATE * 4 * 2) { (sin(2 * PI * hz * (it / 2) / RATE) * 10_000).toInt().toShort() }

    /** Plays four seconds of [songId] from [fromMs] on. */
    private fun play(
        samples: ShortArray,
        songId: String = "song",
        fromMs: Long = 0,
    ): ShortArray {
        val result = ArrayList<Short>()
        for (from in samples.indices step CHUNK) {
            val chunk = ByteBuffer.allocateDirect(CHUNK * 2).order(ByteOrder.nativeOrder())
            for (i in from until minOf(from + CHUNK, samples.size)) chunk.putShort(samples[i])
            chunk.flip()
            processor.onSongPosition(songId, fromMs * 1000 + from / 2 * 1_000_000L / RATE)
            processor.queueInput(chunk)
            val output = processor.output
            while (output.hasRemaining()) result.add(output.getShort())
        }
        return result.toShortArray()
    }

    private fun ShortArray.decibelsAt(second: Double): Double {
        val from = (second * RATE).toInt() * 2
        return 20 * log10(sqrt((from until from + RATE / 5).sumOf { this[it].toDouble() * this[it] } / (RATE / 5)) / 7_071)
    }

    @Test
    fun leavesTheSoundAloneWithoutACut() {
        val sound = tone(60.0)
        assertArrayEquals(sound, play(sound))
        processor.setCut("another", BassCut(0.0, 1.0, before = 1.0, after = 1.0))
        assertArrayEquals(sound, play(sound))
    }

    @Test
    fun followsThePositionInTheSong() {
        processor.setCut("song", BassCut(102_000.0, 102_500.0, before = 0.0, after = 1.0))
        val bass = play(tone(60.0), fromMs = 100_000)
        assertEquals(0.0, bass.decibelsAt(1.8), 0.1)
        assertTrue(bass.decibelsAt(2.7) < -30)
        // The same moment after a jump.
        assertTrue(play(tone(60.0), fromMs = 103_000).decibelsAt(0.5) < -30)
    }

    @Test
    fun keepsTheRestOfTheSound() {
        processor.setCut("song", BassCut(0.0, 1.0, before = 1.0, after = 1.0))
        assertEquals(0.0, play(tone(1_000.0)).decibelsAt(2.0), 0.1)
    }

    private companion object {
        const val RATE = 44_100
        const val CHUNK = 2_048
    }
}
