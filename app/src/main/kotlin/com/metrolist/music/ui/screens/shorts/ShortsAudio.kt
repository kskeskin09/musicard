/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.ui.screens.shorts

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.metrolist.music.models.MediaMetadata
import com.metrolist.music.playback.MusicService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * Plays the song shorts on two players that take turns: the song on screen plays on one while
 * the next song waits ready on the other, so swiping on starts it at once. A swiped-away song
 * fades out quickly while the new one fades in.
 */
class ShortsAudio(
    private val service: MusicService,
    private val scope: CoroutineScope,
    private val repository: FindNewMusicRepository,
    private val onEnded: () -> Unit,
) {
    private val players: List<ExoPlayer> = listOf(service.shortsPlayer(0), service.shortsPlayer(1))
    private val loaded = arrayOfNulls<String>(2)
    private var active = 0
    private var playJob: Job? = null
    private var preloadJob: Job? = null
    private val fadeOuts = arrayOfNulls<Job>(2)
    private var pausedByUser = false
    private var pausedByApp = false

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying

    /** The song playing now; Compose state, so pages notice which one is playing. */
    var currentId by mutableStateOf<String?>(null)
        private set

    private val listener =
        object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) {
                _isPlaying.value = players[active].isPlaying
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED && players[active].playbackState == Player.STATE_ENDED) onEnded()
            }
        }

    init {
        players.forEach {
            it.repeatMode = Player.REPEAT_MODE_OFF
            it.addListener(listener)
        }
    }

    val positionMs: Long get() = players[active].currentPosition
    val durationMs: Long get() = players[active].duration.takeIf { it > 0 } ?: 0L

    private suspend fun load(
        slot: Int,
        song: MediaMetadata,
        startMs: Long? = null,
    ) {
        if (loaded[slot] == song.id && startMs == null) return
        val start = startMs ?: repository.startOf(song).await()
        val player = players[slot]
        player.volume = 0f
        player.setMediaItem(
            MediaItem
                .Builder()
                .setMediaId(song.id)
                .setUri(song.id)
                .setCustomCacheKey(song.id)
                .build(),
            start,
        )
        player.prepare()
        loaded[slot] = song.id
    }

    /** Gets the next song ready on the idle player. */
    fun preload(song: MediaMetadata?) {
        song ?: return
        val idle = 1 - active
        if (loaded[idle] == song.id || currentId == song.id) return
        preloadJob?.cancel()
        preloadJob = scope.launch { load(idle, song) }
    }

    /** Plays [song], from [resumeAtMs] when given (back to a song left earlier), else its start point. */
    fun play(
        song: MediaMetadata,
        resumeAtMs: Long? = null,
    ) {
        if (song.id == currentId) return
        playJob?.cancel()
        val old = active
        fadeOutAndStop(old)
        currentId = song.id
        pausedByUser = false
        val target = 1 - old
        fadeOuts[target]?.cancel()
        if (loaded[target] != song.id) {
            preloadJob?.cancel()
            loaded[target] = null
        }
        active = target
        _isPlaying.value = false
        playJob =
            scope.launch {
                load(target, song, resumeAtMs)
                if (pausedByApp) return@launch
                val player = players[target]
                player.volume = 0f
                player.play()
                fade(player, 1f, FADE_IN_MS)
            }
    }

    private fun fadeOutAndStop(slot: Int) {
        val player = players[slot]
        loaded[slot] = null
        if (!player.isPlaying) {
            player.pause()
            return
        }
        fadeOuts[slot]?.cancel()
        fadeOuts[slot] =
            scope.launch {
                fade(player, 0f, FADE_OUT_MS)
                if (slot != active) player.pause()
            }
    }

    fun togglePause() {
        val player = players[active]
        if (player.isPlaying || player.playWhenReady) {
            pausedByUser = true
            player.pause()
        } else {
            pausedByUser = false
            if (player.playbackState == Player.STATE_ENDED) player.seekTo(0)
            player.volume = 1f
            player.play()
        }
    }

    fun seekTo(positionMs: Long) {
        val player = players[active]
        player.seekTo(positionMs.coerceIn(0L, durationMs.takeIf { it > 0 } ?: Long.MAX_VALUE))
    }

    /** The app went to the background. */
    fun pauseForApp() {
        pausedByApp = true
        players.forEach { it.pause() }
    }

    fun resumeForApp() {
        pausedByApp = false
        if (currentId == null || pausedByUser) return
        val player = players[active]
        if (loaded[active] == null) return
        player.volume = 1f
        player.play()
    }

    fun release() {
        playJob?.cancel()
        preloadJob?.cancel()
        fadeOuts.forEach { it?.cancel() }
        players.forEach { it.removeListener(listener) }
        service.releaseShortsPlayers()
    }

    private suspend fun fade(
        player: ExoPlayer,
        target: Float,
        durationMs: Long,
    ) {
        val from = player.volume
        if (from == target) return
        val steps = 8
        for (i in 1..steps) {
            player.volume = from + (target - from) * i / steps
            delay(durationMs / steps)
        }
    }

    private companion object {
        const val FADE_OUT_MS = 250L
        const val FADE_IN_MS = 350L
    }
}
