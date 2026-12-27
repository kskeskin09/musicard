/**
 * Musicard (C) 2026, based on Metrolist
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.playback.karaoke

import java.nio.FloatBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** The spectrum an MDX-Net model works on: [bins] of an FFT over [window] samples, at [moments] moments. */
data class MdxShape(
    val window: Int,
    val bins: Int,
    val moments: Int,
    /** Whether the four values of a point (left and right, real and imaginary) are stored together. */
    val valuesLast: Boolean,
    /** The lowest bins that the model was trained to get as silence. */
    val silentBins: Int,
) {
    val size = VALUES * bins * moments

    /** Samples the model hears at once, and how many at each end only serve as surroundings. */
    val inputFrames = HOP * (moments - 1)
    val margin = window / 2

    /** Samples that are separated in one go. */
    val pieceFrames = inputFrames - 2 * margin

    fun index(
        value: Int,
        bin: Int,
        moment: Int,
    ) = if (valuesLast) (bin * moments + moment) * VALUES + value else (value * bins + bin) * moments + moment

    companion object {
        const val HOP = 1024
        private const val VALUES = 4
    }
}

/** Turns the spectrum of a piece of music into the spectrum of its voice (see [MdxVocalSeparator]). */
interface VocalModel : AutoCloseable {
    val shape: MdxShape

    /** Both buffers hold values in the order given by [MdxShape.index]. */
    fun run(
        input: FloatBuffer,
        output: FloatBuffer,
    )
}

/** Separates the voice of a song with an MDX-Net model, one piece of several seconds at a time. */
class MdxVocalSeparator(
    private val model: VocalModel,
) {
    private val shape = model.shape
    private val size = shape.window
    private val inputFrames = shape.inputFrames
    private val fft = Fft(size)
    private val window = Fft.hannWindow(size)
    private val re = FloatArray(size)
    private val im = FloatArray(size)
    private val left = FloatArray(inputFrames)
    private val right = FloatArray(inputFrames)
    private val outLeft = FloatArray(inputFrames + size)
    private val outRight = FloatArray(inputFrames + size)
    private val weight = FloatArray(inputFrames + size)
    private val input = floatBuffer(shape.size)
    private val output = floatBuffer(shape.size)

    /** Fills in the voice of one [piece] of [track]. */
    fun separate(
        track: KaraokeTrack,
        piece: Int,
    ) {
        readPiece(track, piece)
        val loudness = loudness()
        toSpectrum()
        input.rewind()
        output.rewind()
        model.run(input, output)
        toSound()
        // Some graphics chips calculate nonsense without saying so. NaN fails this check too.
        check(loudness() <= 4 * loudness + 1f) { "The model gave a broken result" }
        writePiece(track, piece)
        track.markReady(piece)
    }

    private fun readPiece(
        track: KaraokeTrack,
        piece: Int,
    ) {
        val start = piece.toLong() * shape.pieceFrames - shape.margin
        if (track.sampleRate == SAMPLE_RATE) {
            track.readMix(start.toInt(), left, right)
            return
        }
        val resampler = Resampler(track.sampleRate, SAMPLE_RATE)
        val first = resampler.firstSource(start)
        val length = (resampler.firstSource(start + inputFrames) - first).toInt() + Resampler.TAPS
        val sourceLeft = FloatArray(length)
        val sourceRight = FloatArray(length)
        track.readMix(first.toInt(), sourceLeft, sourceRight)
        for (i in 0 until inputFrames) {
            left[i] = resampler.sample(sourceLeft, first, start + i)
            right[i] = resampler.sample(sourceRight, first, start + i)
        }
    }

    private fun writePiece(
        track: KaraokeTrack,
        piece: Int,
    ) {
        val start = piece.toLong() * shape.pieceFrames - shape.margin
        val from = track.pieceStart(piece)
        val to = track.pieceStart(piece + 1)
        if (track.sampleRate == SAMPLE_RATE) {
            for (frame in from until to) {
                val i = (frame - start).toInt()
                track.writeVocals(frame, left[i], right[i])
            }
            return
        }
        val resampler = Resampler(SAMPLE_RATE, track.sampleRate)
        for (frame in from until to) {
            track.writeVocals(
                frame,
                resampler.sample(left, start, frame.toLong()),
                resampler.sample(right, start, frame.toLong()),
            )
        }
    }

    private fun toSpectrum() {
        for (moment in 0 until shape.moments) {
            val start = moment * MdxShape.HOP - size / 2
            for (i in 0 until size) {
                // The edges are continued by mirroring, as the model learned it.
                var at = start + i
                if (at < 0) at = -at
                if (at >= inputFrames) at = 2 * (inputFrames - 1) - at
                re[i] = left[at] * window[i]
                im[i] = right[at] * window[i]
            }
            fft.forward(re, im)
            for (bin in 0 until shape.bins) {
                val mirror = if (bin == 0) 0 else size - bin
                val keep = if (bin < shape.silentBins) 0f else 0.5f
                input.put(shape.index(0, bin, moment), keep * (re[bin] + re[mirror]))
                input.put(shape.index(1, bin, moment), keep * (im[bin] - im[mirror]))
                input.put(shape.index(2, bin, moment), keep * (im[bin] + im[mirror]))
                input.put(shape.index(3, bin, moment), keep * (re[mirror] - re[bin]))
            }
        }
    }

    private fun toSound() {
        outLeft.fill(0f)
        outRight.fill(0f)
        weight.fill(0f)
        for (moment in 0 until shape.moments) {
            re.fill(0f)
            im.fill(0f)
            for (bin in 0 until shape.bins) {
                val leftRe = output.get(shape.index(0, bin, moment))
                val leftIm = if (bin == 0) 0f else output.get(shape.index(1, bin, moment))
                val rightRe = output.get(shape.index(2, bin, moment))
                val rightIm = if (bin == 0) 0f else output.get(shape.index(3, bin, moment))
                re[bin] = leftRe - rightIm
                im[bin] = leftIm + rightRe
                if (bin > 0) {
                    re[size - bin] = leftRe + rightIm
                    im[size - bin] = rightRe - leftIm
                }
            }
            fft.inverse(re, im)
            val start = moment * MdxShape.HOP
            for (i in 0 until size) {
                outLeft[start + i] += re[i] * window[i]
                outRight[start + i] += im[i] * window[i]
                weight[start + i] += window[i] * window[i]
            }
        }
        for (i in 0 until inputFrames) {
            val scale = LOUDNESS_MATCH / weight[i + size / 2].coerceAtLeast(1e-3f)
            left[i] = outLeft[i + size / 2] * scale
            right[i] = outRight[i + size / 2] * scale
        }
    }

    private fun loudness(): Float {
        var sum = 0f
        for (i in 0 until inputFrames) sum += left[i] * left[i] + right[i] * right[i]
        return sum
    }

    companion object {
        const val SAMPLE_RATE = 44_100

        /** These models give the voice slightly too quiet. */
        private const val LOUDNESS_MATCH = 1.021f

        fun floatBuffer(size: Int): FloatBuffer =
            java.nio.ByteBuffer
                .allocateDirect(size * Float.SIZE_BYTES)
                .order(java.nio.ByteOrder.nativeOrder())
                .asFloatBuffer()
    }
}

/** Changes the sample rate with a windowed sinc filter. Positions are absolute in both rates. */
internal class Resampler(
    from: Int,
    to: Int,
) {
    private val divisor = gcd(from, to)
    private val step = from / divisor
    private val phases = to / divisor
    private val filters: Array<FloatArray> =
        Array(phases) { phase ->
            val cutoff = min(1.0, to.toDouble() / from) * PASS_BAND
            val filter =
                DoubleArray(TAPS) { tap ->
                    val x = tap - (TAPS / 2 - 1) - phase.toDouble() / phases
                    val sinc = if (x == 0.0) cutoff else sin(PI * cutoff * x) / (PI * x)
                    sinc * (0.5 + 0.5 * cos(PI * x / (TAPS / 2)))
                }
            val sum = filter.sum()
            FloatArray(TAPS) { (filter[it] / sum).toFloat() }
        }

    /** The first source sample needed for the target sample [target]. */
    fun firstSource(target: Long): Long = Math.floorDiv(target * step, phases.toLong()) - (TAPS / 2 - 1)

    /** The target sample [target], where [source] starts at the absolute position [sourceStart]. */
    fun sample(
        source: FloatArray,
        sourceStart: Long,
        target: Long,
    ): Float {
        val filter = filters[Math.floorMod(target * step, phases.toLong()).toInt()]
        val first = (firstSource(target) - sourceStart).toInt()
        var sum = 0f
        for (tap in 0 until TAPS) {
            val at = first + tap
            if (at in source.indices) sum += source[at] * filter[tap]
        }
        return sum
    }

    companion object {
        const val TAPS = 48
        private const val PASS_BAND = 0.96

        private fun gcd(
            a: Int,
            b: Int,
        ): Int = if (b == 0) a else gcd(b, a % b)
    }
}
