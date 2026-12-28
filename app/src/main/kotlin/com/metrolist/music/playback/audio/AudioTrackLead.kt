/**
 * Musicard (C) 2026, based on Metrolist
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.playback.audio

import android.content.Context
import android.media.AudioTrack
import android.os.Build
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink.AudioTrackProvider
import timber.log.Timber

/**
 * Limits how much finished sound waits in the audio track, as a change to the sound is only heard
 * once that has played. Media3 makes room for playing at 8x speed, which at normal speed is
 * several seconds.
 */
@OptIn(UnstableApi::class)
class AudioTrackLead(
    private val leadMs: () -> Int,
) : AudioTrackProvider by AudioTrackProvider.DEFAULT {
    private var track: AudioTrack? = null
    private var appliedMs = 0

    override fun getAudioTrack(
        config: AudioSink.AudioTrackConfig,
        audioAttributes: AudioAttributes,
        audioSessionId: Int,
        context: Context?,
    ): AudioTrack =
        AudioTrackProvider.DEFAULT.getAudioTrack(config, audioAttributes, audioSessionId, context).also {
            track = it.takeUnless { config.offload }
            appliedMs = 0
            update()
        }

    /** Applies the wanted lead if it has changed. Call it on the playback thread. */
    fun update() {
        val track = track ?: return
        val wantedMs = leadMs()
        if (wantedMs == appliedMs) return
        appliedMs = wantedMs
        try {
            val frames = track.setBufferSizeInFrames(track.sampleRate * wantedMs / 1000)
            // Android waits for this much sound before it starts, so it may not be more than fits.
            if (frames > 0 && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) track.setStartThresholdInFrames(frames)
        } catch (e: IllegalStateException) {
            // The track was released; the next one gets its own size.
            Timber.tag("AudioTrackLead").d(e)
        }
    }
}
