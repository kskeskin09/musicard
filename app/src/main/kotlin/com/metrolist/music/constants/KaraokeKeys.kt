/**
 * Musicard (C) 2026, based on Metrolist
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.constants

import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.metrolist.music.playback.karaoke.KaraokeModel

/** How karaoke takes the voice out of a song. */
enum class KaraokeMethod {
    /** Turns down what is in the middle of the stereo sound. Works at once, on any phone. */
    SIMPLE,

    /** Separates the voice on the phone with a small AI model that is downloaded first. */
    SMALL_AI,

    /** The same with a large model: cleaner, but slower. */
    LARGE_AI,
    ;

    val model: KaraokeModel?
        get() =
            when (this) {
                SIMPLE -> null
                SMALL_AI -> KaraokeModel.SMALL
                LARGE_AI -> KaraokeModel.LARGE
            }
}

val KaraokeMethodKey = stringPreferencesKey("karaokeMethod")

/** How much of the voice stays while karaoke is on (0..1). */
val KaraokeVocalLevelKey = floatPreferencesKey("karaokeVocalLevel")

/** Separate the voice of the playing and the next songs even while karaoke is off (AI models only). */
val KaraokeAheadKey = booleanPreferencesKey("karaokeAhead")

/** How many upcoming songs to separate ahead of time. */
val KaraokeAheadCountKey = intPreferencesKey("karaokeAheadCount")

const val DEFAULT_KARAOKE_AHEAD_COUNT = 1

/** Every separated song takes some 75 MB of temporary storage, so this is kept low. */
const val MAX_KARAOKE_AHEAD_COUNT = 5
