package com.metrolist.music.playback

import android.os.SystemClock
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSink
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheDataSink
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.LoadControl
import androidx.media3.exoplayer.upstream.DefaultAllocator
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy

/**
 * Remembers when playback ran out of audio, so the player can wait for a bigger reserve and pick
 * a lighter stream while the connection keeps failing it. Used from the playback, loader and main
 * threads.
 */
class StallTracker(
    private val nowMs: () -> Long = SystemClock::elapsedRealtime,
) {
    private val stalls = ArrayDeque<Long>()
    private var recoveringFromError = false

    @Synchronized
    fun onStall() {
        stalls.addLast(nowMs())
        while (stalls.size > MAX_REMEMBERED) stalls.removeFirst()
    }

    /** Playback stopped on a connection error; the restart should build up a reserve as well. */
    @Synchronized
    fun onConnectionError() {
        if (!recoveringFromError) onStall()
        recoveringFromError = true
    }

    @Synchronized
    fun onPlaybackStarted() {
        recoveringFromError = false
    }

    @Synchronized
    fun isRecoveringFromError(): Boolean = recoveringFromError

    /** True when playback stalled more than once lately. */
    @Synchronized
    fun isStallingRepeatedly(): Boolean {
        val oldest = nowMs() - WINDOW_MS
        while (stalls.isNotEmpty() && stalls.first() < oldest) stalls.removeFirst()
        return stalls.size >= REPEATED_STALLS
    }

    /** How much audio must be ready before playback continues after a stall. */
    fun resumeBufferUs(): Long = if (isStallingRepeatedly()) REPEATED_RESUME_BUFFER_US else RESUME_BUFFER_US

    companion object {
        const val WINDOW_MS = 10 * 60 * 1000L
        const val RESUME_BUFFER_US = 5_000_000L
        const val REPEATED_RESUME_BUFFER_US = 12_000_000L
        private const val REPEATED_STALLS = 2
        private const val MAX_REMEMBERED = 10
    }
}

/** How far ahead to load. All values are media time in microseconds. */
internal object BufferAheadPolicy {
    /** Always kept ready, whatever the connection or the player state. */
    const val MINIMUM_US = 50_000_000L
    const val METERED_US = 180_000_000L
    const val UNMETERED_US = 600_000_000L

    /** How much of the next song is loaded before it starts; the rest follows once it plays. */
    const val NEXT_SONG_US = 120_000_000L

    /**
     * @param bufferedUs audio ready from the current position on, across songs
     * @param positionUs playback position in the song being loaded; negative while an earlier song
     *   still plays (minus the time left until the loading song starts)
     */
    fun mayLoadMore(
        bufferedUs: Long,
        positionUs: Long,
        playWhenReady: Boolean,
        isMetered: () -> Boolean,
    ): Boolean {
        if (bufferedUs < MINIMUM_US) return true
        // Don't spend data on a paused song (e.g. the queue restored when the app opens).
        if (!playWhenReady) return false
        if (positionUs < 0 && bufferedUs + positionUs >= NEXT_SONG_US) return false
        return bufferedUs < (if (isMetered()) METERED_US else UNMETERED_US)
    }
}

/**
 * Loads the whole playing song and then the start of the next one instead of only the next 50
 * seconds (less far on metered connections), and waits for a real reserve after a stall.
 * Memory stays capped by the default audio buffer size (about 13 MB).
 */
@UnstableApi
internal class MusicLoadControl(
    private val stallTracker: StallTracker,
    private val isMetered: () -> Boolean,
) : DefaultLoadControl(
        DefaultAllocator(true, C.DEFAULT_BUFFER_SEGMENT_SIZE),
        MAX_BUFFER_MS,
        MAX_BUFFER_MS,
        MAX_BUFFER_MS,
        MAX_BUFFER_MS,
        START_BUFFER_MS,
        START_BUFFER_MS,
        RESUME_BUFFER_MS,
        RESUME_BUFFER_MS,
        C.LENGTH_UNSET,
        false,
        false,
        0,
        false,
    ) {
    // Only touched on the playback thread.
    private var lastStallRealtimeMs = C.TIME_UNSET
    private var meteredCheckedAtMs = C.TIME_UNSET
    private var metered = false

    override fun shouldContinueLoading(parameters: LoadControl.Parameters): Boolean {
        noteStall(parameters)
        return super.shouldContinueLoading(parameters) &&
            BufferAheadPolicy.mayLoadMore(
                bufferedUs = parameters.bufferedDurationUs,
                positionUs = parameters.playbackPositionUs,
                playWhenReady = parameters.playWhenReady,
                isMetered = ::isMeteredCached,
            )
    }

    override fun shouldStartPlayback(parameters: LoadControl.Parameters): Boolean {
        noteStall(parameters)
        val recovering = parameters.rebuffering || stallTracker.isRecoveringFromError()
        val start =
            super.shouldStartPlayback(parameters) &&
                (!recovering || parameters.bufferedDurationUs >= stallTracker.resumeBufferUs())
        if (start) stallTracker.onPlaybackStarted()
        return start
    }

    private fun noteStall(parameters: LoadControl.Parameters) {
        val stalledAt = parameters.lastRebufferRealtimeMs
        if (!parameters.rebuffering || stalledAt == C.TIME_UNSET || stalledAt == lastStallRealtimeMs) return
        lastStallRealtimeMs = stalledAt
        stallTracker.onStall()
    }

    /** This is asked many times a second, so the system is only asked every few seconds. */
    private fun isMeteredCached(): Boolean {
        val now = SystemClock.elapsedRealtime()
        if (meteredCheckedAtMs == C.TIME_UNSET || now - meteredCheckedAtMs > METERED_CHECK_INTERVAL_MS) {
            metered = isMetered()
            meteredCheckedAtMs = now
        }
        return metered
    }

    private companion object {
        const val MAX_BUFFER_MS = (BufferAheadPolicy.UNMETERED_US / 1000).toInt()
        const val START_BUFFER_MS = 750
        const val RESUME_BUFFER_MS = 2_000
        const val METERED_CHECK_INTERVAL_MS = 5_000L
    }
}

/**
 * Stores songs in small pieces. A piece can only be read once it is complete, and by default that
 * is after 5 MB or when loading ends. The next song is loaded for [BufferAheadPolicy.NEXT_SONG_US]
 * and then waits, so its start could not be read until it played, which tempo shuffle needs.
 */
@UnstableApi
internal fun songCacheSinkFactory(cache: Cache): DataSink.Factory =
    CacheDataSink
        .Factory()
        .setCache(cache)
        .setFragmentSize(MusicService.CHUNK_LENGTH)

/**
 * Keeps retrying a dropped connection while the audio already loaded plays on. A failed stream
 * lookup reaches the loader as an unexpected error, which media3 treats as final, so the song
 * stopped even when the connection had long come back.
 */
@UnstableApi
internal class MusicLoadErrorPolicy : DefaultLoadErrorHandlingPolicy() {
    override fun getRetryDelayMsFor(loadErrorInfo: LoadErrorHandlingPolicy.LoadErrorInfo): Long =
        if (NetworkFailureDetector.isNetworkFailure(loadErrorInfo.exception)) {
            ((loadErrorInfo.errorCount - 1) * 1_000L).coerceIn(0L, 5_000L)
        } else {
            super.getRetryDelayMsFor(loadErrorInfo)
        }
}

/** Wait before retry number [attempt] (from 0) after a connection error: 1, 2, 4, 8, 16, then 30 s. */
internal fun networkRetryDelayMs(attempt: Int): Long = minOf(1_000L shl attempt.coerceIn(0, 5), 30_000L)
