/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.ui.screens.wrapped

import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import com.metrolist.innertube.YouTube
import com.metrolist.music.playback.MusicService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Plays one song per Wrap card on the service's preview player: a short fade out of the old song,
 * then the new one fades in from its most replayed moment.
 */
class WrapAudio(
    private val service: MusicService,
    private val scope: CoroutineScope,
    private val repository: WrapRepository,
) {
    private val player = service.wrapPreviewPlayer()
    private var job: Job? = null
    private var paused = false

    private val _current = MutableStateFlow<WrapSong?>(null)
    val current: StateFlow<WrapSong?> = _current

    init {
        player.repeatMode = Player.REPEAT_MODE_ONE
    }

    private fun startOf(song: WrapSong) = repository.startOf(song)

    fun play(song: WrapSong?) {
        if (song?.id == _current.value?.id && song != null) return
        job?.cancel()
        job =
            scope.launch {
                fadeTo(0f, FADE_OUT_MS)
                _current.value = song
                if (song == null) {
                    player.pause()
                    return@launch
                }
                val start = startOf(song).await()
                player.setMediaItem(
                    MediaItem
                        .Builder()
                        .setMediaId(song.id)
                        .setUri(song.id)
                        .setCustomCacheKey(song.id)
                        .build(),
                    start,
                )
                player.volume = 0f
                player.prepare()
                if (paused) return@launch
                player.play()
                fadeTo(1f, FADE_IN_MS)
            }
    }

    fun pause() {
        paused = true
        job?.cancel()
        player.pause()
    }

    fun resume() {
        paused = false
        if (_current.value == null) return
        job?.cancel()
        job =
            scope.launch {
                player.volume = 0f
                player.play()
                fadeTo(1f, FADE_IN_MS)
            }
    }

    fun release() {
        job?.cancel()
        service.releaseWrapPreviewPlayer()
    }

    private suspend fun fadeTo(
        target: Float,
        durationMs: Long,
    ) {
        val from = player.volume
        if (from == target) return
        val steps = 12
        for (i in 1..steps) {
            player.volume = from + (target - from) * i / steps
            delay(durationMs / steps)
        }
    }

    private companion object {
        const val FADE_OUT_MS = 300L
        const val FADE_IN_MS = 700L
    }
}
