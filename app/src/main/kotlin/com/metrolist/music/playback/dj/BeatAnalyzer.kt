/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.playback.dj

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.log2
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Where the beats of a piece of a song are. Times are positions in the song, in milliseconds.
 *
 * @param firstBeatMs a beat at the start of the analyzed piece
 * @param firstDownbeatIndex which beat after [firstBeatMs] (0..3) is the first of a bar
 * @param audibleStartMs where the sound starts, after any silence
 * @param audibleEndMs where the sound ends, before any silence
 * @param strengths how clearly each beat is heard, 1 being an average moment of the piece
 * @param loudness how loud the piece is over time, if that was measured
 * @param key the scale it uses, if that was measured
 */
data class BeatGrid(
    val periodMs: Double,
    val firstBeatMs: Double,
    val firstDownbeatIndex: Int,
    val audibleStartMs: Double,
    val audibleEndMs: Double,
    val strengths: List<Float> = emptyList(),
    val loudness: Loudness? = null,
    val key: SongKey? = null,
) {
    val bpm: Double get() = 60_000.0 / periodMs

    fun beatMs(index: Int): Double = firstBeatMs + index * periodMs

    /** Place of beat [index] in its bar, 0 being the downbeat. */
    fun beatInBar(index: Int): Int = Math.floorMod(index - firstDownbeatIndex, BEATS_PER_BAR)

    companion object {
        const val BEATS_PER_BAR = 4
    }
}

/**
 * Finds the tempo and the beats in a piece of audio of about 20 to 60 seconds. Feed it mono samples
 * in order with [add], then call [finish]. Only a steady beat is reported: blending two songs on a
 * wrong beat sounds worse than a plain crossfade.
 */
class BeatAnalyzer(
    private val sampleRate: Int,
) {
    private val hop = sampleRate / FRAMES_PER_SECOND
    private val window = FloatArray(FFT_SIZE) { (0.5 - 0.5 * cos(2 * PI * it / FFT_SIZE)).toFloat() }
    private val fft = Fft(FFT_SIZE)
    private val bandOfBin = bandOfBin()
    private val bandCount = bandOfBin.max() + 1

    private val pending = FloatArray(FFT_SIZE)
    private var pendingCount = 0
    private var previousBands: FloatArray? = null

    private val onsets = ArrayList<Float>()
    private val bassOnsets = ArrayList<Float>()
    private val spectra = ArrayList<FloatArray>()
    private val levels = ArrayList<Float>()

    fun add(
        samples: FloatArray,
        count: Int = samples.size,
    ) {
        var read = 0
        while (read < count) {
            val copied = minOf(FFT_SIZE - pendingCount, count - read)
            samples.copyInto(pending, pendingCount, read, read + copied)
            pendingCount += copied
            read += copied
            if (pendingCount == FFT_SIZE) {
                addFrame()
                pending.copyInto(pending, 0, hop, FFT_SIZE)
                pendingCount = FFT_SIZE - hop
            }
        }
    }

    /** @param startMs position in the song of the first sample given to [add] */
    fun finish(startMs: Double): BeatGrid? {
        val firstLoud = levels.indexOfFirst { it > SILENCE_LEVEL }
        val lastLoud = levels.indexOfLast { it > SILENCE_LEVEL }
        if (lastLoud - firstLoud < MIN_SECONDS * FRAMES_PER_SECOND) return null

        val envelope = flatten(onsets.subList(firstLoud, lastLoud + 1).toFloatArray())
        val coarse = coarsePeriod(envelope) ?: return null
        val bass = flatten(bassOnsets.subList(firstLoud, lastLoud + 1).toFloatArray())
        // Off-beat hits can make three beats look like two, so tempos related by thirds come next.
        val fit =
            listOf(1.0, 2.0 / 3, 1.5).firstNotNullOfOrNull { factor ->
                refine(envelope, coarse * factor)
                    ?.let { onKick(it, envelope, bass) }
                    ?.takeIf { isSteady(envelope, it) }
            } ?: return null

        val downbeat = downbeat(fit, bass, spectra.subList(firstLoud, lastLoud + 1))

        val frameMs = hop * 1000.0 / sampleRate
        val envelopeStartMs = startMs + firstLoud * frameMs
        // A frame describes the sound in the middle of its window.
        val frameCenterMs = FFT_SIZE * 500.0 / sampleRate
        return BeatGrid(
            periodMs = fit.period * frameMs,
            firstBeatMs = envelopeStartMs + frameCenterMs + fit.phase * frameMs,
            firstDownbeatIndex = downbeat,
            audibleStartMs = envelopeStartMs,
            audibleEndMs = startMs + lastLoud * frameMs + 2 * frameCenterMs,
            strengths = strengths(envelope, fit),
        )
    }

    private fun strengths(
        envelope: FloatArray,
        fit: Fit,
    ): List<Float> {
        val mean = envelope.average()
        val beatCount = ((envelope.size - fit.phase) / fit.period).toInt()
        return List(beatCount) { beat ->
            val frame = (fit.phase + beat * fit.period).roundToInt()
            val around = (frame - 1).coerceAtLeast(0)..(frame + 1).coerceAtMost(envelope.size - 1)
            (around.maxOf { envelope[it] } / mean).toFloat()
        }
    }

    private fun addFrame() {
        var energy = 0f
        val re = FloatArray(FFT_SIZE)
        val im = FloatArray(FFT_SIZE)
        for (i in 0 until FFT_SIZE) {
            energy += pending[i] * pending[i]
            re[i] = pending[i] * window[i]
        }
        fft.transform(re, im)

        val bands = FloatArray(bandCount)
        for (bin in bandOfBin.indices) {
            val band = bandOfBin[bin]
            if (band >= 0) bands[band] += re[bin] * re[bin] + im[bin] * im[bin]
        }
        // Loudness is heard on a log scale, so a hi-hat counts next to a loud bass.
        for (band in bands.indices) bands[band] = ln(1f + LOG_GAIN * sqrt(bands[band]))

        var onset = 0f
        var bassOnset = 0f
        previousBands?.let { previous ->
            for (band in bands.indices) {
                val rise = (bands[band] - previous[band]).coerceAtLeast(0f)
                onset += rise
                if (band < BASS_BANDS) bassOnset += rise
            }
        }
        previousBands = bands
        spectra.add(bands)
        onsets.add(onset)
        bassOnsets.add(bassOnset)
        levels.add(sqrt(energy / FFT_SIZE))
    }

    /** Removes slow changes, so only hits stand out, and widens them a little against timing noise. */
    private fun flatten(raw: FloatArray): FloatArray {
        val prefix = DoubleArray(raw.size + 1)
        for (i in raw.indices) prefix[i + 1] = prefix[i] + raw[i]
        val half = FRAMES_PER_SECOND / 2
        val sharp =
            FloatArray(raw.size) { i ->
                val from = (i - half).coerceAtLeast(0)
                val to = (i + half + 1).coerceAtMost(raw.size)
                (raw[i] - (prefix[to] - prefix[from]) / (to - from)).toFloat().coerceAtLeast(0f)
            }
        return FloatArray(raw.size) { i ->
            val before = sharp[(i - 1).coerceAtLeast(0)]
            val after = sharp[(i + 1).coerceAtMost(raw.size - 1)]
            0.25f * before + 0.5f * sharp[i] + 0.25f * after
        }
    }

    /** The beat length in frames that the hits repeat with, to within a frame. */
    private fun coarsePeriod(envelope: FloatArray): Double? {
        val mean = envelope.average().toFloat()
        val maxLag = (FRAMES_PER_SECOND * 60 / MIN_BPM * 4).roundToInt() + 2
        if (envelope.size < maxLag * 2) return null
        val similarity =
            DoubleArray(maxLag + 1) { lag ->
                var sum = 0.0
                for (i in 0 until envelope.size - lag) sum += (envelope[i] - mean) * (envelope[i + lag] - mean)
                sum / (envelope.size - lag)
            }
        if (similarity[0] <= 0.0) return null

        var best = 0.0
        var bestPeriod: Double? = null
        var period = FRAMES_PER_SECOND * 60 / MAX_BPM
        while (period <= FRAMES_PER_SECOND * 60 / MIN_BPM) {
            var sum = 0.0
            for (multiple in 1..4) sum += similarity.at(period * multiple)
            val octavesFromTypical = log2(FRAMES_PER_SECOND * 60 / period / TYPICAL_BPM)
            val score = sum * exp(-0.5 * octavesFromTypical * octavesFromTypical / (TEMPO_SPREAD * TEMPO_SPREAD))
            if (score > best) {
                best = score
                bestPeriod = period
            }
            period += 0.25
        }
        return bestPeriod
    }

    private class Fit(
        val period: Double,
        val phase: Double,
    )

    /** Tries grids close to [coarse] over the whole piece, which pins the tempo down to about 0.02%. */
    private fun refine(
        envelope: FloatArray,
        coarse: Double,
    ): Fit? {
        val step = coarse / envelope.size * 0.5
        var best = 0.0
        var fit: Fit? = null
        var period = coarse * 0.98
        while (period <= coarse * 1.02) {
            var phase = 0.0
            while (phase < period) {
                val score = gridMean(envelope, phase, period)
                if (score > best) {
                    best = score
                    fit = Fit(period, phase)
                }
                phase += 1.0
            }
            period += step
        }
        return fit?.let { Fit(it.period, bestPhase(envelope, it.period, 0, envelope.size)) }
    }

    /** Loud off-beat hi-hats can win over the beat itself; the kick and bass tell which one it is. */
    private fun onKick(
        fit: Fit,
        envelope: FloatArray,
        bass: FloatArray,
    ): Fit {
        val offBeat = (fit.phase + fit.period / 2) % fit.period

        fun strength(phase: Double) =
            gridMean(envelope, phase, fit.period) / envelope.average() +
                BASS_WEIGHT * gridMean(bass, phase, fit.period) / bass.average().coerceAtLeast(1e-6)
        return if (strength(offBeat) > strength(fit.phase)) Fit(fit.period, offBeat) else fit
    }

    /** Bars tend to start with a new chord and a kick, so the sound changes most on their first beat. */
    private fun downbeat(
        fit: Fit,
        bass: FloatArray,
        spectra: List<FloatArray>,
    ): Int {
        val beatCount = ((spectra.size - fit.phase) / fit.period).toInt()
        val beatSpectra =
            List(beatCount) { beat ->
                val from = (fit.phase + beat * fit.period).toInt()
                val to = (from + fit.period.toInt()).coerceAtMost(spectra.size)
                FloatArray(bandCount) { band ->
                    var sum = 0f
                    for (frame in from until to) sum += spectra[frame][band]
                    sum / (to - from)
                }
            }
        val change = DoubleArray(BeatGrid.BEATS_PER_BAR)
        for (beat in 2 until beatCount - 1) {
            var difference = 0.0
            for (band in 0 until bandCount) {
                val before = beatSpectra[beat - 1][band] + beatSpectra[beat - 2][band]
                val after = beatSpectra[beat][band] + beatSpectra[beat + 1][band]
                difference += abs(after - before)
            }
            change[beat % BeatGrid.BEATS_PER_BAR] += difference
        }
        val changeMean = change.average().coerceAtLeast(1e-6)
        val bassMean = bass.average().coerceAtLeast(1e-6)
        return change.indices.maxBy { beat ->
            CHANGE_WEIGHT * change[beat] / changeMean +
                gridMean(bass, fit.phase + beat * fit.period, fit.period * BeatGrid.BEATS_PER_BAR) / bassMean
        }
    }

    private fun bestPhase(
        envelope: FloatArray,
        period: Double,
        from: Int,
        to: Int,
    ): Double {
        var best = -1.0
        var bestPhase = 0.0
        var phase = 0.0
        while (phase < period) {
            val score = gridMean(envelope, phase, period, from, to)
            if (score > best) {
                best = score
                bestPhase = phase
            }
            phase += 0.25
        }
        return bestPhase
    }

    /**
     * The hits must stand out on the grid, and quarters of the piece must agree on where the beats
     * are. Quarters with hardly any hits (a quiet intro) have no say.
     */
    private fun isSteady(
        envelope: FloatArray,
        fit: Fit,
    ): Boolean {
        if (contrast(envelope, fit.phase, fit.period, 0, envelope.size) < MIN_OVERALL_CONTRAST) return false
        val quarter = envelope.size / 4
        val agreeing =
            (0 until 4).map { i ->
                val from = i * quarter
                val to = from + quarter
                val phase = bestPhase(envelope, fit.period, from, to)
                if (contrast(envelope, phase, fit.period, from, to) < MIN_CONTRAST) {
                    val isQuiet = envelope.average(from, to) < envelope.average(0, envelope.size) / 2
                    return@map if (isQuiet) null else false
                }
                // Half a beat off is still the same grid: that part just has louder off-beats.
                val halfBeat = fit.period / 2
                var offset = abs(phase - fit.phase) % halfBeat
                offset = minOf(offset, halfBeat - offset)
                offset * 1000 / FRAMES_PER_SECOND <= MAX_OFFSET_MS
            }
        return agreeing.none { it == false } && agreeing.count { it == true } >= 2
    }

    /** How much stronger the hits are on the grid than on average. */
    private fun contrast(
        envelope: FloatArray,
        phase: Double,
        period: Double,
        from: Int,
        to: Int,
    ): Double {
        val mean = envelope.average(from, to)
        return if (mean <= 0.0) 0.0 else gridMean(envelope, phase, period, from, to) / mean
    }

    private fun gridMean(
        envelope: FloatArray,
        phase: Double,
        period: Double,
        from: Int = 0,
        to: Int = envelope.size,
    ): Double {
        var index = kotlin.math.ceil((from - phase) / period).toInt().coerceAtLeast(0)
        var sum = 0.0
        var count = 0
        while (true) {
            val position = phase + index * period
            if (position >= to - 1) break
            val whole = position.toInt()
            val fraction = (position - whole).toFloat()
            sum += envelope[whole] * (1 - fraction) + envelope[whole + 1] * fraction
            count++
            index++
        }
        return if (count == 0) 0.0 else sum / count
    }

    private fun FloatArray.average(
        from: Int,
        to: Int,
    ): Double {
        var sum = 0.0
        for (i in from until to) sum += this[i]
        return sum / (to - from)
    }

    private fun DoubleArray.at(position: Double): Double {
        val whole = position.toInt()
        val fraction = position - whole
        return this[whole] * (1 - fraction) + this[whole + 1] * fraction
    }

    /** Spreads the spectrum over bands about a third of an octave wide, from 30 Hz to 11 kHz. */
    private fun bandOfBin(): IntArray {
        val binHz = sampleRate.toDouble() / FFT_SIZE
        var next = -1
        var lastBand = Int.MIN_VALUE
        return IntArray(FFT_SIZE / 2) { bin ->
            val hz = bin * binHz
            if (hz < 30 || hz > 11_000) return@IntArray -1
            val band = (log2(hz / 30) * 3).toInt()
            if (band != lastBand) {
                lastBand = band
                next++
            }
            next
        }
    }

    private companion object {
        const val FRAMES_PER_SECOND = 100
        const val FFT_SIZE = 1024
        const val BASS_BANDS = 3
        const val LOG_GAIN = 10f
        const val SILENCE_LEVEL = 0.003f
        const val MIN_SECONDS = 12
        const val MIN_BPM = 60.0
        const val MAX_BPM = 200.0
        const val TYPICAL_BPM = 120.0
        const val TEMPO_SPREAD = 0.8
        const val CHANGE_WEIGHT = 10.0
        const val BASS_WEIGHT = 1.0
        const val MIN_OVERALL_CONTRAST = 3.5
        const val MIN_CONTRAST = 2.0
        const val MAX_OFFSET_MS = 30.0
    }
}

/** In-place FFT for a power of two size. */
internal class Fft(
    private val size: Int,
) {
    private val cosines = FloatArray(size / 2) { cos(2 * PI * it / size).toFloat() }
    private val sines = FloatArray(size / 2) { -sin(2 * PI * it / size).toFloat() }

    fun transform(
        re: FloatArray,
        im: FloatArray,
    ) {
        var reversed = 0
        for (i in 1 until size) {
            var bit = size shr 1
            while (reversed and bit != 0) {
                reversed = reversed xor bit
                bit = bit shr 1
            }
            reversed = reversed xor bit
            if (i < reversed) {
                re[i] = re[reversed].also { re[reversed] = re[i] }
                im[i] = im[reversed].also { im[reversed] = im[i] }
            }
        }
        var length = 2
        while (length <= size) {
            val half = length / 2
            val stride = size / length
            for (start in 0 until size step length) {
                for (k in 0 until half) {
                    val c = cosines[k * stride]
                    val s = sines[k * stride]
                    val a = start + k
                    val b = a + half
                    val oddRe = re[b] * c - im[b] * s
                    val oddIm = re[b] * s + im[b] * c
                    re[b] = re[a] - oddRe
                    im[b] = im[a] - oddIm
                    re[a] += oddRe
                    im[a] += oddIm
                }
            }
            length *= 2
        }
    }
}
