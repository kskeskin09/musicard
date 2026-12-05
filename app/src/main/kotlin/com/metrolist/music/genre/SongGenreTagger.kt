/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.genre

import android.content.Context
import com.metrolist.music.db.MusicDatabase
import com.metrolist.music.db.entities.ArtistGenre
import com.metrolist.music.db.entities.SongGenre
import com.metrolist.music.di.ApplicationScope
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import timber.log.Timber
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.Normalizer
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Tags every counted song (one that has a play in the history) with a genre and keeps it in the
 * database for good, so Stats can show top genres.
 *
 * YouTube Music has no genre per song, so the genre of the song's main artist is asked from
 * Apple's public iTunes Search API (no key, no account). Only the artist name is sent. Each artist
 * is asked once; the answer covers all of their songs. Requests are spaced out (about 20 a minute)
 * and the whole history is filled in slowly in the background. When the network fails, it stops
 * and tries again later.
 */
@Singleton
class SongGenreTagger
@Inject
constructor(
    @ApplicationContext private val context: Context,
    private val database: MusicDatabase,
    @ApplicationScope private val scope: CoroutineScope,
) {
    private val running = AtomicBoolean(false)

    @Volatile
    private var runAgain = false

    @Volatile
    private var retryAfter = 0L

    @Volatile
    private var lastRequestAt = 0L

    /** Starts tagging songs that have no genre yet. Cheap to call often. */
    fun start() {
        if (System.currentTimeMillis() < retryAfter) return
        if (!running.compareAndSet(false, true)) {
            runAgain = true
            return
        }
        scope.launch(Dispatchers.IO) {
            try {
                do {
                    runAgain = false
                    tagPending()
                } while (runAgain && System.currentTimeMillis() >= retryAfter)
            } catch (e: Exception) {
                Timber.tag(TAG).w(e, "Genre tagging stopped")
            } finally {
                running.set(false)
            }
        }
    }

    private suspend fun tagPending() {
        val wrapCache by lazy { loadWrapCache() }
        while (true) {
            val pending = database.songsWithoutGenre(BATCH)
            if (pending.isEmpty()) return
            for ((artistId, songs) in pending.groupBy { it.artistId }) {
                val genre =
                    database.artistGenre(artistId)?.genre
                        ?: wrapCache[artistId]?.also { database.upsertArtistGenre(ArtistGenre(artistId, it)) }
                        ?: lookup(songs.first().artistName)?.also { database.upsertArtistGenre(ArtistGenre(artistId, it)) }
                if (genre == null) {
                    // No answer (offline or the service refused): try again later.
                    retryAfter = System.currentTimeMillis() + RETRY_AFTER_FAILURE_MS
                    return
                }
                database.upsertSongGenres(songs.map { SongGenre(songId = it.songId, genre = genre, artistId = artistId) })
            }
        }
    }

    /** The genre, "" when the artist was not found, or null when the request failed. */
    private suspend fun lookup(name: String): String? {
        val wait = lastRequestAt + MIN_REQUEST_GAP_MS - System.currentTimeMillis()
        if (wait > 0) delay(wait)
        lastRequestAt = System.currentTimeMillis()
        return try {
            val country = Locale.getDefault().country.takeIf { it.length == 2 } ?: "US"
            val url =
                URL(
                    "https://itunes.apple.com/search?entity=musicArtist&limit=3&country=$country&term=" +
                        URLEncoder.encode(name, "UTF-8"),
                )
            val connection = url.openConnection() as HttpURLConnection
            connection.connectTimeout = 5_000
            connection.readTimeout = 5_000
            try {
                if (connection.responseCode != 200) return null
                val body = connection.inputStream.bufferedReader().use { it.readText() }
                val results = Json.parseToJsonElement(body).jsonObject["results"]?.jsonArray.orEmpty()
                val wanted = normalize(name)
                results
                    .map { it.jsonObject }
                    .firstOrNull { result ->
                        val found = normalize((result["artistName"] as? JsonPrimitive)?.content.orEmpty())
                        found.isNotEmpty() && (found == wanted || (wanted.length >= 4 && (found.contains(wanted) || wanted.contains(found))))
                    }?.get("primaryGenreName")
                    ?.jsonPrimitive
                    ?.content
                    .orEmpty()
            } finally {
                connection.disconnect()
            }
        } catch (e: Exception) {
            Timber.tag(TAG).w(e, "Genre lookup failed")
            null
        }
    }

    private fun normalize(text: String): String =
        Normalizer
            .normalize(text.lowercase(Locale.ROOT), Normalizer.Form.NFD)
            .replace(Regex("\\p{M}"), "")
            .replace("ı", "i")
            .filter { it.isLetterOrDigit() }

    /** Artists Wrap already asked about (same source, keyed by artist id), so they are not asked twice. */
    private fun loadWrapCache(): Map<String, String> =
        try {
            val file = File(context.filesDir, "wrap_genres.json")
            if (!file.exists()) {
                emptyMap()
            } else {
                (Json.parseToJsonElement(file.readText()) as JsonObject).mapValues { it.value.jsonPrimitive.content }
            }
        } catch (e: Exception) {
            emptyMap()
        }

    private companion object {
        const val TAG = "SongGenreTagger"
        const val BATCH = 200
        const val MIN_REQUEST_GAP_MS = 3_000L
        const val RETRY_AFTER_FAILURE_MS = 10 * 60_000L
    }
}
