/**
 * Musicard (C) 2026, based on Metrolist
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.playback.karaoke

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.Random
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.sin

class KaraokeTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val random = Random(1)

    @Test
    fun `fft matches the definition and can be undone`() {
        for (size in listOf(64, 96, 120)) {
            val re = FloatArray(size) { random.nextFloat() - 0.5f }
            val im = FloatArray(size) { random.nextFloat() - 0.5f }
            val expectedRe = FloatArray(size)
            val expectedIm = FloatArray(size)
            for (k in 0 until size) {
                var sumRe = 0.0
                var sumIm = 0.0
                for (n in 0 until size) {
                    val angle = -2 * PI * k * n / size
                    sumRe += re[n] * cos(angle) - im[n] * sin(angle)
                    sumIm += re[n] * sin(angle) + im[n] * cos(angle)
                }
                expectedRe[k] = sumRe.toFloat()
                expectedIm[k] = sumIm.toFloat()
            }
            val re2 = re.copyOf()
            val im2 = im.copyOf()
            val fft = Fft(size)
            fft.forward(re2, im2)
            assertArrayEquals(expectedRe, re2, 1e-3f)
            assertArrayEquals(expectedIm, im2, 1e-3f)
            fft.inverse(re2, im2)
            assertArrayEquals(re, re2, 1e-5f)
            assertArrayEquals(im, im2, 1e-5f)
        }
    }

    @Test
    fun `sound is untouched while karaoke is off`() {
        val sound = noise(20_000)
        assertArrayEquals(sound, play(sound, level = { null }))
    }

    @Test
    fun `keeping the whole voice keeps the sound, with no sample lost or added`() {
        val sound = noise(50_001)
        assertClose(sound, play(sound, level = { 1f }))
    }

    @Test
    fun `turning karaoke on and off in the middle loses nothing`() {
        // The whole voice is kept, so the sound has to stay the same.
        val sound = ShortArray(2 * 80_000)
        for (i in 0 until 80_000) {
            val sample = (8_000 * sin(i * 0.05)).toInt().toShort()
            sound[2 * i] = sample
            sound[2 * i + 1] = (-sample).toShort()
        }
        var frame = 0
        assertClose(sound, play(sound, level = { if (frame in 20_000..50_000) 1f else null }, onFrame = { frame = it }))
    }

    @Test
    fun `voice in the middle goes and instruments on one side stay`() {
        val frames = 96_000
        val sound = ShortArray(2 * frames)
        for (i in 0 until frames) {
            val voice = 6_000 * sin(2 * PI * 440 * i / RATE)
            val guitar = 6_000 * sin(2 * PI * 1_000 * i / RATE)
            sound[2 * i] = (voice + guitar).toInt().toShort()
            sound[2 * i + 1] = voice.toInt().toShort()
        }
        val result = play(sound, level = { 0f })
        assertTrue(loudness(result, 0, 440.0) < loudness(sound, 0, 440.0) - 30)
        assertEquals(loudness(sound, 0, 1_000.0), loudness(result, 0, 1_000.0) - MAKE_UP_DB, 0.5)
    }

    @Test
    fun `echo spread around the voice is lowered too`() {
        val frames = 96_000
        val sound = ShortArray(2 * frames)
        for (i in 0 until frames) {
            sound[2 * i] = (6_000 * sin(2 * PI * 440 * i / RATE)).toInt().toShort()
            sound[2 * i + 1] = (6_000 * cos(2 * PI * 440 * i / RATE)).toInt().toShort()
        }
        val result = play(sound, level = { 0f })
        for (channel in 0..1) assertTrue(loudness(result, channel, 440.0) < loudness(sound, channel, 440.0) - 5)
    }

    @Test
    fun `separated song is used where it is ready, also when the player cut its start`() {
        val cut = 1_105
        val song = noise(400_000)
        val track = track(song)
        // A "voice" that no estimate could find: the whole left channel.
        for (piece in 0 until 1) {
            for (frame in track.pieceStart(piece) until track.pieceStart(piece + 1)) {
                track.writeVocals(frame, song[2 * frame] / 32_768f, 0f)
            }
            track.markReady(piece)
        }
        val live = song.copyOfRange(2 * cut, song.size)
        val result = play(live, level = { 0f }, track = track)

        assertEquals(cut, track.liveOffset)
        for (frame in 20_000 until 200_000) {
            assertEquals(0, result[2 * frame].toInt())
            assertEquals(live[2 * frame + 1].toDouble(), result[2 * frame + 1].toDouble(), 2.0)
        }
        // The second piece isn't ready, so the estimate takes over.
        val end = track.pieceStart(1) - cut
        assertTrue((end + 10_000 until end + 20_000).any { result[2 * it].toInt() != 0 })
    }

    @Test
    fun `a different song is never mixed in`() {
        val sound = noise(100_000)
        val track = track(noise(100_000))
        (0 until track.pieces).forEach(track::markReady)
        play(sound, level = { 0f }, track = track)
        assertEquals(null, track.liveOffset)
    }

    @Test
    fun `separator gives back what the model lets through`() {
        for ((rate, model) in listOf(44_100 to KaraokeModel.LARGE, 48_000 to KaraokeModel.LARGE, 48_000 to KaraokeModel.SMALL)) {
            val frames = rate * 28
            val sound = ShortArray(2 * frames)
            for (i in 0 until frames) {
                sound[2 * i] = (9_000 * sin(2 * PI * 440 * i / rate)).toInt().toShort()
                sound[2 * i + 1] = (5_000 * sin(2 * PI * 3_000 * i / rate)).toInt().toShort()
            }
            val track = track(sound, rate, model)
            val separator = MdxVocalSeparator(HalfModel(model.shape))
            for (piece in track.pieces - 1 downTo 0) separator.separate(track, piece)
            assertTrue(track.isComplete)

            val left = FloatArray(frames)
            val right = FloatArray(frames)
            track.readVocals(0, left, right)
            // The very ends ring a little, as the tones begin and stop at once there.
            for (i in 200 until frames - 200) {
                assertEquals(sound[2 * i] / 65_536f, left[i], 2e-3f)
                assertEquals(sound[2 * i + 1] / 65_536f, right[i], 2e-3f)
            }
        }
    }

    /** Halves the sound (less the loudness correction for the real model). */
    private class HalfModel(
        override val shape: MdxShape,
    ) : VocalModel {
        override fun run(
            input: FloatBuffer,
            output: FloatBuffer,
        ) {
            for (i in 0 until input.capacity()) output.put(i, input.get(i) * 0.5f / 1.021f)
        }

        override fun close() = Unit
    }

    private fun noise(frames: Int) = ShortArray(2 * frames) { (random.nextGaussian() * 4_000).toInt().toShort() }

    private fun track(
        sound: ShortArray,
        rate: Int = RATE,
        model: KaraokeModel = KaraokeModel.LARGE,
    ): KaraokeTrack {
        val mix = folder.newFile()
        mix.writeBytes(bytes(sound).array())
        return KaraokeTrack("song", rate, sound.size / 2, model, mix, File(folder.root, "vocals${random.nextInt()}"))
    }

    private fun bytes(sound: ShortArray): ByteBuffer =
        ByteBuffer.allocate(sound.size * 2).order(ByteOrder.LITTLE_ENDIAN).also { it.asShortBuffer().put(sound) }

    /** Sends [sound] through the processor in pieces of changing size, like the player does. */
    private fun play(
        sound: ShortArray,
        level: () -> Float?,
        track: KaraokeTrack? = null,
        onFrame: (Int) -> Unit = {},
    ): ShortArray {
        val processor = KaraokeAudioProcessor(level) { track }
        processor.configure(AudioProcessor.AudioFormat(RATE, 2, C.ENCODING_PCM_16BIT))
        processor.flush(AudioProcessor.StreamMetadata.DEFAULT)
        val result = ArrayList<Short>(sound.size)

        fun drain() {
            val output = processor.output.order(ByteOrder.nativeOrder())
            while (output.hasRemaining()) result.add(output.getShort())
        }
        var frame = 0
        while (frame < sound.size / 2) {
            onFrame(frame)
            val count = minOf(1 + random.nextInt(2_000), sound.size / 2 - frame)
            val input = ByteBuffer.allocateDirect(count * 4).order(ByteOrder.nativeOrder())
            for (i in 2 * frame until 2 * (frame + count)) input.putShort(sound[i])
            input.flip()
            processor.onSongPosition("song", frame * 1_000_000L / RATE)
            processor.queueInput(input)
            assertEquals(0, input.remaining())
            drain()
            frame += count
        }
        processor.queueEndOfStream()
        while (!processor.isEnded) drain()
        return result.toShortArray()
    }

    private fun assertClose(
        expected: ShortArray,
        actual: ShortArray,
    ) {
        assertEquals(expected.size, actual.size)
        for (i in expected.indices) assertEquals("at $i", expected[i].toDouble(), actual[i].toDouble(), 2.0)
    }

    private fun loudness(
        sound: ShortArray,
        channel: Int,
        hertz: Double,
    ): Double {
        var re = 0.0
        var im = 0.0
        for (i in 10_000 until sound.size / 2 - 10_000) {
            re += sound[2 * i + channel] * cos(2 * PI * hertz * i / RATE)
            im += sound[2 * i + channel] * sin(2 * PI * hertz * i / RATE)
        }
        return 10 * log10(re * re + im * im)
    }

    private companion object {
        const val RATE = 48_000

        /** What stays is made 1.2 times louder when the voice is fully off. */
        const val MAKE_UP_DB = 1.6
    }
}
