/**
 * Musicard (C) 2026, based on Metrolist
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.playback.karaoke

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Finds the voice without AI: singers are almost always mixed to the middle, so what the left and
 * right channels share is taken as the voice. Its echo is spread around the middle, so tones that
 * are only partly shared are mostly taken too. Bass is left out, as it sits in the middle as well,
 * and so are instruments that play on one side only.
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
    private val overlapLeft = FloatArray(WINDOW)
    private val overlapRight = FloatArray(WINDOW)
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

    fun reset() {
        overlapLeft.fill(0f)
        overlapRight.fill(0f)
    }

    /**
     * Adds the window [left]/[right] and writes the voice of its first [HOP] samples to
     * [vocalsLeft]/[vocalsRight].
     */
    fun process(
        left: FloatArray,
        right: FloatArray,
        vocalsLeft: FloatArray,
        vocalsRight: FloatArray,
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
            // 0 for a tone exactly in the middle, 1 for one on a single side, more for a wide one.
            val width = if (sum > 0f) sqrt(difference / sum) else WIDE
            val kept = keptPart(width, sqrt(leftRe * leftRe + leftIm * leftIm), sqrt(rightRe * rightRe + rightIm * rightIm))
            // Of what stays, the part both channels share is lowered further.
            val keptSum = 0.5f * kept * (2f * width - 1f).coerceIn(0f, 1f)
            val keptDifference = 0.5f * kept
            val gain = bandGain[k]
            val voiceLeftRe = gain * (leftRe - keptSum * sumRe - keptDifference * differenceRe)
            val voiceLeftIm = gain * (leftIm - keptSum * sumIm - keptDifference * differenceIm)
            val voiceRightRe = gain * (rightRe - keptSum * sumRe + keptDifference * differenceRe)
            val voiceRightIm = gain * (rightIm - keptSum * sumIm + keptDifference * differenceIm)
            re[k] = voiceLeftRe - voiceRightIm
            im[k] = voiceLeftIm + voiceRightRe
            re[m] = voiceLeftRe + voiceRightIm
            im[m] = voiceRightRe - voiceLeftIm
        }
        fft.inverse(re, im)

        addWindow(re, overlapLeft, vocalsLeft)
        addWindow(im, overlapRight, vocalsRight)
    }

    /** How much of a tone is surely not voice (0..1). */
    private fun keptPart(
        width: Float,
        left: Float,
        right: Float,
    ): Float {
        val wide = min(1f, width / WIDE)
        val loudness = left + right
        val oneSided = if (loudness > 0f) abs(left - right) / loudness else 1f
        return max(wide * wide, (oneSided - ONE_SIDED) / (1f - ONE_SIDED))
    }

    private fun addWindow(
        sound: FloatArray,
        overlap: FloatArray,
        output: FloatArray,
    ) {
        for (i in 0 until WINDOW) overlap[i] += sound[i] * window[i] * OVERLAP_SCALE
        overlap.copyInto(output, 0, 0, HOP)
        overlap.copyInto(overlap, 0, HOP, WINDOW)
        overlap.fill(0f, WINDOW - HOP, WINDOW)
    }

    companion object {
        const val WINDOW = 4096
        const val HOP = WINDOW / 4

        /** Squared Hann windows a quarter apart add up to 1.5. */
        private const val OVERLAP_SCALE = 1f / 1.5f

        // Chosen by measuring how much voice and music was left in 50 songs.
        private const val LOWEST_HZ = 160f
        private const val HIGHEST_HZ = 12_000f
        private const val EDGE_BINS = 4

        /** From this width on, a tone is left alone. */
        private const val WIDE = 1.5f

        /** From this difference in loudness between the channels on, a tone counts as one-sided. */
        private const val ONE_SIDED = 0.8f
    }
}
