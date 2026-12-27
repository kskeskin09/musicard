/**
 * Musicard (C) 2026, based on Metrolist
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.playback.karaoke

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** In-place complex FFT for even sizes made of twos, threes and fives (the vocal models need 6144 and 7680). */
class Fft(
    val size: Int,
) {
    private val twiddleRe = FloatArray(size) { cos(2 * PI * it / size).toFloat() }
    private val twiddleIm = FloatArray(size) { -sin(2 * PI * it / size).toFloat() }

    // An odd factor is split off: that many smaller transforms are made and then combined.
    private val factor = listOf(3, 5).firstOrNull { size % it == 0 } ?: 1
    private val part = size / factor
    private val partFft = if (factor > 1) Fft(part) else null
    private val partRe = Array(if (factor > 1) factor else 0) { FloatArray(part) }
    private val partIm = Array(if (factor > 1) factor else 0) { FloatArray(part) }
    private val reversed: IntArray

    init {
        if (factor == 1) {
            require(size >= 2 && size and (size - 1) == 0) { "Unsupported FFT size $size" }
            val bits = Integer.numberOfTrailingZeros(size)
            reversed = IntArray(size) { Integer.reverse(it) ushr (32 - bits) }
        } else {
            reversed = IntArray(0)
        }
    }

    fun forward(
        re: FloatArray,
        im: FloatArray,
    ) {
        if (partFft == null) {
            radix2(re, im)
            return
        }
        for (p in 0 until factor) {
            for (i in 0 until part) {
                partRe[p][i] = re[factor * i + p]
                partIm[p][i] = im[factor * i + p]
            }
            partFft.forward(partRe[p], partIm[p])
        }
        for (k in 0 until size) {
            var sumRe = partRe[0][k % part]
            var sumIm = partIm[0][k % part]
            for (p in 1 until factor) {
                val turn = p * k % size
                val r = partRe[p][k % part]
                val i = partIm[p][k % part]
                sumRe += r * twiddleRe[turn] - i * twiddleIm[turn]
                sumIm += r * twiddleIm[turn] + i * twiddleRe[turn]
            }
            re[k] = sumRe
            im[k] = sumIm
        }
    }

    fun inverse(
        re: FloatArray,
        im: FloatArray,
    ) {
        // Swapping the two parts turns the forward transform into the inverse one.
        forward(im, re)
        val scale = 1f / size
        for (i in 0 until size) {
            re[i] *= scale
            im[i] *= scale
        }
    }

    private fun radix2(
        re: FloatArray,
        im: FloatArray,
    ) {
        for (i in 0 until size) {
            val j = reversed[i]
            if (j > i) {
                val r = re[i]
                re[i] = re[j]
                re[j] = r
                val m = im[i]
                im[i] = im[j]
                im[j] = m
            }
        }
        var half = 1
        while (half < size) {
            val step = size / (2 * half)
            var start = 0
            while (start < size) {
                var t = 0
                for (a in start until start + half) {
                    val b = a + half
                    val wRe = twiddleRe[t]
                    val wIm = twiddleIm[t]
                    val xRe = re[b] * wRe - im[b] * wIm
                    val xIm = re[b] * wIm + im[b] * wRe
                    re[b] = re[a] - xRe
                    im[b] = im[a] - xIm
                    re[a] += xRe
                    im[a] += xIm
                    t += step
                }
                start += 2 * half
            }
            half *= 2
        }
    }

    companion object {
        fun hannWindow(size: Int) = FloatArray(size) { (0.5 - 0.5 * cos(2 * PI * it / size)).toFloat() }
    }
}
