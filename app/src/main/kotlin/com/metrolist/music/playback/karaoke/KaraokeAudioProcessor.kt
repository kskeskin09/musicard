/**
 * Musicard (C) 2026, based on Metrolist
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.playback.karaoke

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.sqrt

/**
 * Turns down the voice while karaoke is on. Where the AI model has already separated the song its
 * result is used, elsewhere the voice is estimated on the spot with [CenterVocals].
 *
 * While karaoke is on the sound is held back by one window (about 90 ms); nothing is lost or added,
 * so the song position stays right. Off, the sound passes through untouched.
 */
@UnstableApi
class KaraokeAudioProcessor(
    /** How much of the voice to keep (0..1), or null while karaoke is off. */
    private val vocalLevel: () -> Float?,
    /** The separated version of a song, once there is one. */
    private val trackFor: (songId: String) -> KaraokeTrack?,
) : BaseAudioProcessor() {
    private var isStereo = false
    private var isFloat = false
    private var centerVocals: CenterVocals? = null

    // The last WINDOW samples taken in, and the ones waiting to fill up the next hop.
    private val left = FloatArray(WINDOW)
    private val right = FloatArray(WINDOW)
    private val nextLeft = FloatArray(HOP)
    private val nextRight = FloatArray(HOP)
    private var waiting = 0

    // Counted in samples since the last flush. [windowEnd] is where the window above ends.
    private var windowEnd = 0L
    private var given = 0L

    private var isOn = false
    private var level = 1f
    private var trackShare = 0f
    private var tailPending = false
    private var tail: ByteBuffer? = null

    private val centerLeft = FloatArray(HOP)
    private val centerRight = FloatArray(HOP)
    private val mixLeft = FloatArray(HOP)
    private val mixRight = FloatArray(HOP)
    private val vocalLeft = FloatArray(HOP)
    private val vocalRight = FloatArray(HOP)

    // Where in which song the sound is.
    private var bufferSong: String? = null
    private var bufferTimeUs = 0L
    private var song: String? = null
    private var songOffset = 0L
    private var located = false
    private var track: KaraokeTrack? = null
    private var searchPause = 0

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
        isFloat = inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT
        isStereo =
            inputAudioFormat.channelCount == 2 &&
            (isFloat || inputAudioFormat.encoding == C.ENCODING_PCM_16BIT)
        centerVocals = if (isStereo) CenterVocals(inputAudioFormat.sampleRate) else null
        left.fill(0f)
        right.fill(0f)
        waiting = 0
        windowEnd = 0
        given = 0
        isOn = false
        level = vocalLevel() ?: 1f
        trackShare = 0f
        tailPending = false
        located = false
        track = null
        searchPause = 0
    }

    override fun onReset() {
        centerVocals = null
        tail = null
        tailPending = false
        track = null
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        if (!inputBuffer.hasRemaining()) return
        val wantedLevel = vocalLevel()
        if (!isStereo) {
            replaceOutputBuffer(inputBuffer.remaining()).put(inputBuffer).flip()
            return
        }
        inputBuffer.order(ByteOrder.nativeOrder())
        locate()
        val frames = inputBuffer.remaining() / bytesPerFrame
        if (!isOn && wantedLevel == null) {
            passThrough(inputBuffer, frames)
            return
        }

        if (!isOn) turnOn()
        val output = replaceOutputBuffer((frames + WINDOW + HOP) * bytesPerFrame)
        repeat(frames) {
            nextLeft[waiting] = inputBuffer.sample()
            nextRight[waiting] = inputBuffer.sample()
            if (++waiting == HOP) step(output, wantedLevel, Long.MAX_VALUE)
        }
        if (wantedLevel == null && level == 1f && trackShare == 0f) turnOff(output)
        output.flip()
    }

    override fun onQueueEndOfStream() {
        tailPending = isOn && given < windowEnd + waiting
    }

    override fun getOutput(): ByteBuffer {
        val output = super.getOutput()
        if (output.hasRemaining() || !tailPending) return output
        // The input has ended: give what was still held back.
        tailPending = false
        val end = windowEnd + waiting
        val size = ((end - given).toInt() + HOP) * bytesPerFrame
        val buffer =
            tail?.takeIf { it.capacity() >= size }?.apply { clear() }
                ?: ByteBuffer.allocateDirect(size).order(ByteOrder.nativeOrder()).also { tail = it }
        while (given < end) {
            nextLeft.fill(0f, waiting)
            nextRight.fill(0f, waiting)
            step(buffer, vocalLevel(), end)
        }
        buffer.flip()
        return buffer
    }

    override fun isEnded(): Boolean = super.isEnded() && !tailPending

    private val bytesPerFrame
        get() = if (isFloat) 8 else 4

    private fun ByteBuffer.sample(): Float = if (isFloat) getFloat() else getShort() * KaraokeTrack.SHORT_TO_FLOAT

    private fun ByteBuffer.putSample(sample: Float) {
        if (isFloat) putFloat(sample) else putShort(KaraokeTrack.toShort(sample))
    }

    private fun passThrough(
        inputBuffer: ByteBuffer,
        frames: Int,
    ) {
        // Only the last window is remembered, so karaoke can start without a gap.
        val kept = minOf(frames, WINDOW)
        left.copyInto(left, 0, kept)
        right.copyInto(right, 0, kept)
        val recent = inputBuffer.duplicate().order(ByteOrder.nativeOrder())
        recent.position(recent.position() + (frames - kept) * bytesPerFrame)
        for (i in WINDOW - kept until WINDOW) {
            left[i] = recent.sample()
            right[i] = recent.sample()
        }
        windowEnd += frames
        given = windowEnd
        replaceOutputBuffer(inputBuffer.remaining()).put(inputBuffer).flip()
    }

    private fun turnOn() {
        centerVocals?.reset()
        waiting = 0
        isOn = true
    }

    private fun turnOff(output: ByteBuffer) {
        // The first [given] samples of the window are out already.
        for (i in (WINDOW - (windowEnd - given)).toInt() until WINDOW) {
            output.putSample(left[i])
            output.putSample(right[i])
        }
        for (i in 0 until waiting) {
            output.putSample(nextLeft[i])
            output.putSample(nextRight[i])
        }
        slideWindow(waiting)
        given = windowEnd
        waiting = 0
        isOn = false
    }

    private fun slideWindow(count: Int) {
        left.copyInto(left, 0, count)
        right.copyInto(right, 0, count)
        nextLeft.copyInto(left, WINDOW - count, 0, count)
        nextRight.copyInto(right, WINDOW - count, 0, count)
        windowEnd += count
    }

    /** Takes in one hop and gives the hop that is now complete, up to the sample [end]. */
    private fun step(
        output: ByteBuffer,
        wantedLevel: Float?,
        end: Long,
    ) {
        slideWindow(HOP)
        waiting = 0
        centerVocals!!.process(left, right, centerLeft, centerRight)
        val start = windowEnd - WINDOW
        if (start < given) return

        val useTrack = wantedLevel != null && prepareTrack(start)
        val nextLevel = (wantedLevel ?: 1f).coerceIn(level - MAX_STEP, level + MAX_STEP)
        val nextShare = (if (useTrack) 1f else 0f).coerceIn(trackShare - MAX_STEP, trackShare + MAX_STEP)
        val mixTrack = track?.takeIf { (trackShare > 0f || nextShare > 0f) && it.liveOffset != null }
        if (mixTrack != null) {
            val from = (start + songOffset + mixTrack.liveOffset!!).toInt()
            mixTrack.readMix(from, mixLeft, mixRight)
            mixTrack.readVocals(from, vocalLeft, vocalRight)
        }
        for (i in 0 until minOf(HOP.toLong(), end - start).toInt()) {
            val progress = (i + 1f) / HOP
            val removed = 1f - (level + (nextLevel - level) * progress)
            val share = if (mixTrack == null) 0f else trackShare + (nextShare - trackShare) * progress
            val makeUp = 1f + removed * MAKE_UP
            val liveLeft = makeUp * (left[i] - removed * centerLeft[i])
            val liveRight = makeUp * (right[i] - removed * centerRight[i])
            if (share == 0f) {
                output.putSample(liveLeft)
                output.putSample(liveRight)
            } else {
                output.putSample(liveLeft + share * (mixLeft[i] - removed * vocalLeft[i] - liveLeft))
                output.putSample(liveRight + share * (mixRight[i] - removed * vocalRight[i] - liveRight))
            }
        }
        given = minOf(start + HOP, end)
        level = nextLevel
        trackShare = if (mixTrack == null) 0f else nextShare
    }

    /** Works out where in the song the sound is, after a jump or when another song begins. */
    private fun locate() {
        val time = bufferTimeUs * inputAudioFormat.sampleRate / C.MICROS_PER_SECOND
        val here = windowEnd + waiting
        val moved = abs(here + songOffset - time) > inputAudioFormat.sampleRate / 10
        if (located && song == bufferSong && !moved) return
        located = true
        song = bufferSong
        songOffset = time - here
        track = null
        trackShare = 0f
        searchPause = 0
    }

    /** Whether the separated song can be used for the hop at [start]. */
    private fun prepareTrack(start: Long): Boolean {
        val current = song?.let(trackFor)
        if (current !== track) {
            track = current
            trackShare = 0f
        }
        if (current == null || current.sampleRate != inputAudioFormat.sampleRate) return false
        val from = (start + songOffset).toInt()
        val offset =
            current.liveOffset ?: run {
                if (searchPause-- > 0) return false
                searchPause = SEARCH_PAUSE_HOPS
                findOffset(current, from)?.also { current.liveOffset = it } ?: return false
            }
        // The next hop too, so there is time to fade over to the estimate at the end of a ready part.
        return current.isReady(from + offset, (2 + FADE_HOPS) * HOP)
    }

    /**
     * The player may cut a few milliseconds from the start of a song that a plain decoder keeps.
     * Compares the sound with the decoded song to find by how much; null if they don't match.
     */
    private fun findOffset(
        track: KaraokeTrack,
        from: Int,
    ): Int? {
        val length = WINDOW + 2 * MAX_OFFSET
        val otherLeft = FloatArray(length)
        val otherRight = FloatArray(length)
        track.readMix(from - MAX_OFFSET, otherLeft, otherRight)
        for (i in 0 until length) otherLeft[i] += otherRight[i]
        val live = FloatArray(WINDOW) { left[it] + right[it] }
        val liveEnergy = live.sumOf { (it * it).toDouble() }
        if (liveEnergy < MIN_ENERGY) return null

        var energy = 0.0
        for (i in 0 until WINDOW) energy += otherLeft[i] * otherLeft[i]
        var best = 0.0
        var bestAt = 0
        for (shift in 0..2 * MAX_OFFSET) {
            var product = 0f
            for (i in 0 until WINDOW) product += live[i] * otherLeft[shift + i]
            val likeness = if (product > 0 && energy > 0) product / sqrt(energy * liveEnergy) else 0.0
            if (likeness > best) {
                best = likeness
                bestAt = shift
            }
            if (shift < 2 * MAX_OFFSET) {
                energy += otherLeft[shift + WINDOW] * otherLeft[shift + WINDOW] - otherLeft[shift] * otherLeft[shift]
            }
        }
        return if (best >= MIN_LIKENESS) bestAt - MAX_OFFSET else null
    }

    private companion object {
        const val WINDOW = CenterVocals.WINDOW
        const val HOP = CenterVocals.HOP

        /** Level changes are spread over a few hops, so they don't click. */
        const val MAX_STEP = 0.25f
        const val FADE_HOPS = 4

        /** The estimate takes some music along with the voice; the rest is made this much louder. */
        const val MAKE_UP = 0.2f

        const val MAX_OFFSET = 3_000
        const val MIN_LIKENESS = 0.9
        const val MIN_ENERGY = 0.05
        const val SEARCH_PAUSE_HOPS = 20
    }
}
