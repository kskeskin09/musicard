/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.ui.screens.wrapped

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import timber.log.Timber
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.Normalizer
import java.util.Locale

/**
 * YouTube Music has no genre per song, so Wrap asks Apple's public iTunes Search API (no key, no
 * account) for the main genre of the user's top artists. Only the artist name is sent. Answers,
 * including "not found", are kept in a small file so each artist is asked only once.
 */
class WrapGenres(
    context: Context,
) {
    private val file = File(context.filesDir, "wrap_genres.json")

    suspend fun genres(artists: List<WrapArtistRef>): Map<String, String> =
        withContext(Dispatchers.IO) {
            val cache = load()
            var asked = 0
            for (artist in artists) {
                if (artist.id in cache) continue
                if (asked > 0) delay(250)
                asked++
                cache[artist.id] = lookup(artist.name) ?: break
            }
            if (asked > 0) save(cache)
            cache.filterKeys { id -> artists.any { it.id == id } }.filterValues { it.isNotBlank() }
        }

    /** The genre, "" when the artist was not found, or null when the request failed. */
    private fun lookup(name: String): String? =
        try {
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
            Timber.tag("WrapGenres").w(e, "Genre lookup failed")
            null
        }

    private fun normalize(text: String): String =
        Normalizer
            .normalize(text.lowercase(Locale.ROOT), Normalizer.Form.NFD)
            .replace(Regex("\\p{M}"), "")
            .replace("ı", "i")
            .filter { it.isLetterOrDigit() }

    private fun load(): MutableMap<String, String> =
        try {
            if (!file.exists()) {
                HashMap()
            } else {
                (Json.parseToJsonElement(file.readText()) as JsonObject)
                    .mapValues { it.value.jsonPrimitive.content }
                    .toMutableMap()
            }
        } catch (e: Exception) {
            HashMap()
        }

    private fun save(cache: Map<String, String>) {
        try {
            file.writeText(buildJsonObject { cache.forEach { (k, v) -> put(k, v) } }.toString())
        } catch (e: Exception) {
            Timber.tag("WrapGenres").w(e, "Could not save genres")
        }
    }
}
