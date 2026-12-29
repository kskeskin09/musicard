/**
 * Musicard (C) 2026, based on Metrolist
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.playback.dj

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log2
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * The scale a song uses, as its place on the circle of fifths (0..11, C major being 0). A minor key
 * has the place of the major key with the same notes. Neighbours differ in a single note.
 */
data class SongKey(
    val fifths: Int,
) {
    /** Whether songs in both keys sound right on top of each other. */
    fun fits(other: SongKey): Boolean {
        val distance = abs(fifths - other.fifths)
        return minOf(distance, 12 - distance) <= 1
    }

    /** Finds the key from mono samples handed over in order. */
    class Finder(
        sampleRate: Int,
    ) {
        private val rate = sampleRate.toDouble() / DECIMATION
        private val window = FloatArray(FFT_SIZE) { (0.5 - 0.5 * cos(2 * PI * it / FFT_SIZE)).toFloat() }
        private val fft = Fft(FFT_SIZE)

        /** Which of the twelve notes a part of the spectrum belongs to, or -1. */
        private val noteOfBin =
            IntArray(FFT_SIZE / 2) { bin ->
                val hz = bin * rate / FFT_SIZE
                if (hz < LOWEST_HZ || hz > HIGHEST_HZ) -1 else Math.floorMod((12 * log2(hz / C_HZ)).roundToInt(), 12)
            }
        private val pending = FloatArray(FFT_SIZE)
        private var pendingCount = 0
        private var sum = 0f
        private var summed = 0
        private val notes = DoubleArray(12)

        fun add(samples: FloatArray) {
            for (sample in samples) {
                sum += sample
                if (++summed < DECIMATION) continue
                pending[pendingCount++] = sum / DECIMATION
                sum = 0f
                summed = 0
                if (pendingCount == FFT_SIZE) {
                    addFrame()
                    pending.copyInto(pending, 0, FFT_SIZE / 2)
                    pendingCount = FFT_SIZE / 2
                }
            }
        }

        private fun addFrame() {
            val re = FloatArray(FFT_SIZE) { pending[it] * window[it] }
            val im = FloatArray(FFT_SIZE)
            fft.transform(re, im)
            val frame = DoubleArray(12)
            for (bin in noteOfBin.indices) {
                val note = noteOfBin[bin]
                // The root lets quieter notes count too, next to a loud bass.
                if (note >= 0) frame[note] += sqrt(sqrt((re[bin] * re[bin] + im[bin] * im[bin]).toDouble()))
            }
            // Drums and noise fill all notes alike, which says nothing.
            val least = frame.min()
            for (note in frame.indices) notes[note] += frame[note] - least
        }

        /** Null when there was no sound with notes. */
        fun finish(): SongKey? {
            if (notes.max() <= 0.0) return null
            var best = Double.NEGATIVE_INFINITY
            var key: SongKey? = null
            for (root in 0 until 12) {
                for ((profile, relative) in listOf(MAJOR to 0, MINOR to 3)) {
                    val likeness = correlation(profile, root)
                    if (likeness > best) {
                        best = likeness
                        // Seven semitones are one step on the circle.
                        key = SongKey((root + relative) * 7 % 12)
                    }
                }
            }
            return key
        }

        private fun correlation(
            profile: DoubleArray,
            root: Int,
        ): Double {
            val noteMean = notes.average()
            val profileMean = profile.average()
            var product = 0.0
            var noteSquares = 0.0
            var profileSquares = 0.0
            for (step in 0 until 12) {
                val note = notes[(root + step) % 12] - noteMean
                val expected = profile[step] - profileMean
                product += note * expected
                noteSquares += note * note
                profileSquares += expected * expected
            }
            return product / sqrt(noteSquares * profileSquares).coerceAtLeast(1e-12)
        }
    }

    private companion object {
        const val DECIMATION = 8
        const val FFT_SIZE = 4096
        const val C_HZ = 261.6256
        const val LOWEST_HZ = 100.0
        const val HIGHEST_HZ = 1_500.0

        /** How much each note of a scale is used, counted from its root (Temperley). */
        val MAJOR = doubleArrayOf(5.0, 2.0, 3.5, 2.0, 4.5, 4.0, 2.0, 4.5, 2.0, 3.5, 1.5, 4.0)
        val MINOR = doubleArrayOf(5.0, 2.0, 3.5, 4.5, 2.0, 4.0, 2.0, 4.5, 3.5, 2.0, 1.5, 4.0)
    }
}
