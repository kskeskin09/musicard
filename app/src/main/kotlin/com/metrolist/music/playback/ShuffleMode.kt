/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.playback

import androidx.annotation.StringRes
import com.metrolist.music.R

enum class ShuffleMode(
    @param:StringRes val label: Int,
) {
    OFF(R.string.action_shuffle_off),
    SHUFFLE(R.string.action_shuffle_on),

    /** Shuffled, but songs with a similar tempo follow each other and are blended on the beat. */
    TEMPO(R.string.tempo_shuffle),
}
