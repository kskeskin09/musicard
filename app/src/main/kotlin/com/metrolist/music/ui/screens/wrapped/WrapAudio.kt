/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.ui.screens.wrapped

import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.metrolist.music.playback.MusicService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * Plays one song per Wrap card on two preview players that take turns. When the card changes,
 * the old song fades out on one player while the new one fades in on the other at the same
 * moment, so there is no gap. The next card's song is loaded ahead of time into the idle player,
 * so moving forward starts the song right away.
 */
class WrapAudio(
    private val service: MusicService,
    private val scope: CoroutineScope,
    private val repository: WrapRepository,
) {
    private val players: List<ExoPlayer> = listOf(service.wrapPreviewPlayer(0), service.wrapPreviewPlayer(1))
    private val loaded = arrayOfNulls<String>(2)
    private val fadeOuts = arrayOfNulls<Job>(2)
    private var active = 0
    private var playJob: Job? = null
    private var preloadJob: Job? = null
    private var pendingPreload: WrapSong? = null
    private var paused = false

    private val _current = MutableStateFlow<WrapSong?>(null)
    val current: StateFlow<WrapSong?> = _current

    init {
        players.forEach { it.repeatMode = Player.REPEAT_MODE_ONE }
    }

    private suspend fun load(
        slot: Int,
        song: WrapSong,
    ) {
        if (loaded[slot] == song.id) return
        val start = repository.startOf(song).await()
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

    /** Gets [song] ready in the idle player, for the card after this one. */
    fun preload(song: WrapSong?) {
        song ?: return
        val idle = 1 - active
        if (loaded[idle] == song.id || _current.value?.id == song.id) return
        pendingPreload = song
        if (fadeOuts[idle]?.isActive == true) return // loads once the old song has faded out
        startPreload(idle)
    }

    private fun startPreload(slot: Int) {
        val song = pendingPreload ?: return
        pendingPreload = null
        preloadJob?.cancel()
        preloadJob = scope.launch { load(slot, song) }
    }

    fun play(song: WrapSong?) {
        if (song != null && song.id == _current.value?.id) return
        playJob?.cancel()
        val old = active
        fadeOut(old)
        _current.value = song
        if (song == null) return
        val target = 1 - old
        // If this player is still fading out the same song (a quick swipe back), it simply fades
        // back in; a different song replaces it below.
        fadeOuts[target]?.cancel()
        if (loaded[target] != song.id) {
            preloadJob?.cancel()
            loaded[target] = null
        }
        active = target
        playJob =
            scope.launch {
                load(target, song)
                if (paused || active != target) return@launch
                val player = players[target]
                player.volume = 0f
                player.play()
                fade(player, 1f, FADE_IN_MS)
            }
    }

    private fun fadeOut(slot: Int) {
        val player = players[slot]
        fadeOuts[slot]?.cancel()
        // A song that was told to play but is still loading isn't "playing" yet, though it starts
        // by itself once loaded. It has to be stopped too, or after a fast swipe back and forth two
        // cards' songs end up playing together.
        if (!player.playWhenReady) return
        if (!player.isPlaying || player.volume == 0f) {
            player.pause()
            loaded[slot] = null
            return
        }
        fadeOuts[slot] =
            scope.launch {
                fade(player, 0f, FADE_OUT_MS)
                player.pause()
                // Reload next time, so a card that comes back starts its song at the right spot.
                loaded[slot] = null
                if (slot != active) startPreload(slot)
            }
    }

    fun pause() {
        paused = true
        playJob?.cancel()
        players.forEach { it.pause() }
    }

    fun resume() {
        paused = false
        if (_current.value == null) return
        val player = players[active]
        playJob?.cancel()
        playJob =
            scope.launch {
                player.volume = 0f
                player.play()
                fade(player, 1f, FADE_IN_MS)
            }
    }

    fun release() {
        playJob?.cancel()
        preloadJob?.cancel()
        fadeOuts.forEach { it?.cancel() }
        service.releaseWrapPreviewPlayer()
    }

    private suspend fun fade(
        player: ExoPlayer,
        target: Float,
        durationMs: Long,
    ) {
        val from = player.volume
        if (from == target) return
        val steps = 10
        for (i in 1..steps) {
            player.volume = from + (target - from) * i / steps
            delay(durationMs / steps)
        }
    }

    private companion object {
        const val FADE_OUT_MS = 350L
        const val FADE_IN_MS = 450L
    }
}
