/**
 * Musicard (C) 2026, based on Metrolist
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.playback.karaoke

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentHashMap

/** Karaoke as it is right now, shared by the lyrics buttons and the player. Off again after a restart. */
object Karaoke {
    /** How far the AI model is with the playing song (0..1). */
    data class Preparation(
        val songId: String,
        val progress: Float,
    )

    private val _isOn = MutableStateFlow(false)
    val isOn: StateFlow<Boolean> = _isOn.asStateFlow()

    /** How much of the voice stays while karaoke is on (0..1). */
    @Volatile
    var vocalLevel = 0f

    val preparation = MutableStateFlow<Preparation?>(null)

    /** Songs the AI model has worked on, by id. */
    val tracks = ConcurrentHashMap<String, KaraokeTrack>()

    fun setOn(on: Boolean) {
        _isOn.value = on
    }
}
