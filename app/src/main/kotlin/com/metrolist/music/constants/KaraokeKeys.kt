/**
 * Musicard (C) 2026, based on Metrolist
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.constants

import androidx.datastore.preferences.core.floatPreferencesKey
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
