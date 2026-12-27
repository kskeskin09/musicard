/**
 * Musicard (C) 2026, based on Metrolist
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.playback.karaoke

import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Finds the voice without AI: singers are almost always mixed to the middle, so what the left and
 * right channels share is taken as the voice. Bass is left out, as it sits in the middle too.
 *
 * Works on overlapping windows of [WINDOW] samples, each [HOP] further than the last.
 */
class CenterVocals(
    sampleRate: Int,
) {
    private val fft = Fft(WINDOW)
    private val window = Fft.hannWindow(WINDOW)
    private val re = FloatArray(WINDOW)
    private val im = FloatArray(WINDOW)
    private val overlap = FloatArray(WINDOW)
    private val bandGain =
        FloatArray(WINDOW / 2 + 1).also { gain ->
            val low = (LOWEST_HZ * WINDOW / sampleRate).roundToInt()
            val high = (HIGHEST_HZ * WINDOW / sampleRate).roundToInt().coerceAtMost(WINDOW / 2)
            for (bin in low..high) gain[bin] = 1f
            // Softened edges, so the cut-off itself isn't heard.
            for (i in 0 until EDGE_BINS) {
                val part = (i + 1f) / (EDGE_BINS + 1)
                gain[low + i] = part
                gain[high - i] = part
            }
        }

    fun reset() = overlap.fill(0f)

    /** Adds the window [left]/[right] and writes the voice of its first [HOP] samples to [vocals]. */
    fun process(
        left: FloatArray,
        right: FloatArray,
        vocals: FloatArray,
    ) {
        for (i in 0 until WINDOW) {
            re[i] = left[i] * window[i]
            im[i] = right[i] * window[i]
        }
        // Both channels go through one transform and are told apart by symmetry.
        fft.forward(re, im)
        for (k in 0..WINDOW / 2) {
            val m = (WINDOW - k) and (WINDOW - 1)
            val leftRe = 0.5f * (re[k] + re[m])
            val leftIm = 0.5f * (im[k] - im[m])
            val rightRe = 0.5f * (im[k] + im[m])
            val rightIm = 0.5f * (re[m] - re[k])
            val sumRe = leftRe + rightRe
            val sumIm = leftIm + rightIm
            val differenceRe = leftRe - rightRe
            val differenceIm = leftIm - rightIm
            val sum = sumRe * sumRe + sumIm * sumIm
            val difference = differenceRe * differenceRe + differenceIm * differenceIm
            val share = if (sum > 0f) max(0f, 0.5f * (1f - sqrt(difference / sum))) * bandGain[k] else 0f
            re[k] = sumRe * share
            im[k] = sumIm * share
            re[m] = re[k]
            im[m] = -im[k]
        }
        im[0] = 0f
        im[WINDOW / 2] = 0f
        fft.inverse(re, im)

        for (i in 0 until WINDOW) overlap[i] += re[i] * window[i] * OVERLAP_SCALE
        overlap.copyInto(vocals, 0, 0, HOP)
        overlap.copyInto(overlap, 0, HOP, WINDOW)
        overlap.fill(0f, WINDOW - HOP, WINDOW)
    }

    companion object {
        const val WINDOW = 4096
        const val HOP = WINDOW / 4

        /** Squared Hann windows a quarter apart add up to 1.5. */
        private const val OVERLAP_SCALE = 1f / 1.5f
        private const val LOWEST_HZ = 130f
        private const val HIGHEST_HZ = 12_000f
        private const val EDGE_BINS = 4
    }
}
