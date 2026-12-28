/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.genre

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.metrolist.music.R
import java.util.Locale

/**
 * Genres are saved as Apple's iTunes Search API gives them (English names like "Hip-Hop/Rap").
 * These are shown in the app's language; a genre not in the list is shown as it was saved.
 */
private val genreNames: Map<String, Int> =
    mapOf(
        "pop" to R.string.genre_name_pop,
        "rock" to R.string.genre_name_rock,
        "alternative" to R.string.genre_name_alternative,
        "hip-hop/rap" to R.string.genre_name_hip_hop,
        "hip-hop" to R.string.genre_name_hip_hop,
        "rap" to R.string.genre_name_hip_hop,
        "hip hop" to R.string.genre_name_hip_hop,
        "r&b/soul" to R.string.genre_name_rnb,
        "r&b" to R.string.genre_name_rnb,
        "soul" to R.string.genre_name_rnb,
        "dance" to R.string.genre_name_dance,
        "electronic" to R.string.genre_name_electronic,
        "electronica" to R.string.genre_name_electronic,
        "house" to R.string.genre_name_house,
        "techno" to R.string.genre_name_techno,
        "jazz" to R.string.genre_name_jazz,
        "blues" to R.string.genre_name_blues,
        "classical" to R.string.genre_name_classical,
        "country" to R.string.genre_name_country,
        "folk" to R.string.genre_name_folk,
        "singer/songwriter" to R.string.genre_name_singer_songwriter,
        "soundtrack" to R.string.genre_name_soundtrack,
        "original score" to R.string.genre_name_soundtrack,
        "film soundtrack" to R.string.genre_name_soundtrack,
        "reggae" to R.string.genre_name_reggae,
        "latin" to R.string.genre_name_latin,
        "latino" to R.string.genre_name_latin,
        "urbano latino" to R.string.genre_name_latin,
        "música mexicana" to R.string.genre_name_latin,
        "metal" to R.string.genre_name_metal,
        "heavy metal" to R.string.genre_name_metal,
        "hard rock" to R.string.genre_name_hard_rock,
        "punk" to R.string.genre_name_punk,
        "indie pop" to R.string.genre_name_indie_pop,
        "indie rock" to R.string.genre_name_indie_rock,
        "k-pop" to R.string.genre_name_k_pop,
        "j-pop" to R.string.genre_name_j_pop,
        "worldwide" to R.string.genre_name_world,
        "world" to R.string.genre_name_world,
        "turkish pop" to R.string.genre_name_turkish_pop,
        "turkish rock" to R.string.genre_name_turkish_rock,
        "turkish hip-hop/rap" to R.string.genre_name_turkish_rap,
        "turkish hip-hop" to R.string.genre_name_turkish_rap,
        "turkish rap" to R.string.genre_name_turkish_rap,
        "turkish alternative" to R.string.genre_name_turkish_alternative,
        "turkish folk" to R.string.genre_name_turkish_folk,
        "turkish art music" to R.string.genre_name_turkish_classical,
        "turkish classical" to R.string.genre_name_turkish_classical,
        "turkish" to R.string.genre_name_turkish,
        "arabesque" to R.string.genre_name_arabesque,
        "arabic" to R.string.genre_name_arabic,
        "anime" to R.string.genre_name_anime,
        "children's music" to R.string.genre_name_kids,
        "kids" to R.string.genre_name_kids,
        "christian" to R.string.genre_name_christian,
        "christian & gospel" to R.string.genre_name_christian,
        "gospel" to R.string.genre_name_christian,
        "easy listening" to R.string.genre_name_easy_listening,
        "instrumental" to R.string.genre_name_instrumental,
        "new age" to R.string.genre_name_new_age,
        "vocal" to R.string.genre_name_vocal,
        "comedy" to R.string.genre_name_comedy,
        "afrobeats" to R.string.genre_name_afrobeats,
        "afro-beat" to R.string.genre_name_afrobeats,
        "african" to R.string.genre_name_afrobeats,
        "lo-fi" to R.string.genre_name_lofi,
        "lofi" to R.string.genre_name_lofi,
        "chill" to R.string.genre_name_chill,
        "holiday" to R.string.genre_name_holiday,
        "christmas" to R.string.genre_name_holiday,
        "musicals" to R.string.genre_name_musicals,
        "pop/rock" to R.string.genre_name_pop_rock,
        "contemporary r&b" to R.string.genre_name_rnb_contemporary,
    )

fun genreNameRes(genre: String): Int? = genreNames[genre.trim().lowercase(Locale.ROOT)]

@Composable
fun localizedGenre(genre: String): String = genreNameRes(genre)?.let { stringResource(it) } ?: genre
