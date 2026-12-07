/**
 * Musicard (C) 2026, based on Metrolist
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.constants

import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey

// Switches for the lyrics sources added in Musicard, and for the two YouTube sources that
// used to be always on.
val EnableYouTubeMusicLyricsKey = booleanPreferencesKey("enableYouTubeMusicLyrics")
val EnableYouTubeSubtitleLyricsKey = booleanPreferencesKey("enableYouTubeSubtitleLyrics")
val EnableYouTubeAutoCaptionsKey = booleanPreferencesKey("enableYouTubeAutoCaptions")
val EnableSimpMusicLyricsKey = booleanPreferencesKey("enableSimpMusicLyrics")
val EnableNetEaseLyricsKey = booleanPreferencesKey("enableNetEaseLyrics")
val EnableQQMusicLyricsKey = booleanPreferencesKey("enableQQMusicLyrics")
val EnableMusixmatchLyricsKey = booleanPreferencesKey("enableMusixmatchLyrics")
val EnableSpotifyLyricsKey = booleanPreferencesKey("enableSpotifyLyrics")
val EnableUnisonLyricsKey = booleanPreferencesKey("enableUnisonLyrics")
val EnablePortatoLyricsKey = booleanPreferencesKey("enablePortatoLyrics")
val EnableLrcRedLyricsKey = booleanPreferencesKey("enableLrcRedLyrics")

/**
 * Sources that are on until the user turns them off. Every other source starts off.
 * (BetterLyrics, Apple Music, Musixmatch, Spotify, LyricsPlus.)
 */
val DefaultEnabledLyricsProviderKeys: Set<Preferences.Key<Boolean>> by lazy {
    setOf(
        EnableBetterLyricsKey,
        EnablePaxsenixKey,
        EnableMusixmatchLyricsKey,
        EnableSpotifyLyricsKey,
        EnableLyricsPlus,
    )
}

fun lyricsProviderOnByDefault(key: Preferences.Key<Boolean>): Boolean = key in DefaultEnabledLyricsProviderKeys

/**
 * Set once the 2026-12 default sources and order were applied: every source switch and the order
 * go back to their defaults one time, so everyone starts from the new defaults.
 */
val LyricsProviderDefaultsV3AppliedKey = booleanPreferencesKey("lyricsProviderDefaultsV3Applied")

/** Keep asking the other sources until word-by-word lyrics turn up, and take the best-timed ones. */
val SearchBestSyncedLyricsKey = booleanPreferencesKey("searchBestSyncedLyrics")

/**
 * The source order. A new key, so everyone starts from the new order (most reliable first for
 * English songs) once; it can still be changed on the Lyrics providers page.
 */
val LyricsProviderOrderV2Key = stringPreferencesKey("lyricsProviderOrderV2")

/** Fetch the lyrics of the next songs in the queue before they start playing. */
val PrefetchNextLyricsKey = booleanPreferencesKey("prefetchNextLyrics")

/** How many upcoming songs to fetch lyrics for (1-10). */
val PrefetchNextLyricsCountKey = androidx.datastore.preferences.core.intPreferencesKey("prefetchNextLyricsCount")

const val DEFAULT_PREFETCH_NEXT_LYRICS_COUNT = 1
const val MAX_PREFETCH_NEXT_LYRICS_COUNT = 10
