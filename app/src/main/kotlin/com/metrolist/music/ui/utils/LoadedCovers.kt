/**
 * Musicard Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.ui.utils

import android.util.LruCache
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import coil3.EventListener
import coil3.memory.MemoryCache
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.crossfade

/**
 * Remembers under which key each picture was last kept in memory. The same picture in another size
 * has another key, so without this the big cover of a page starts out empty (black squares in a
 * collage) although its card has just shown it.
 */
object LoadedCovers : EventListener() {
    private val keys = LruCache<String, MemoryCache.Key>(1000)

    operator fun get(url: String): MemoryCache.Key? = keys.get(pictureOf(url))

    override fun onSuccess(
        request: ImageRequest,
        result: SuccessResult,
    ) {
        val url = request.data as? String ?: return
        result.memoryCacheKey?.let { keys.put(pictureOf(url), it) }
    }

    /** The address without the size at its end ("=w544-h544-p-l90-rj"). */
    internal fun pictureOf(url: String): String = if ('?' in url) url else SIZE.replace(url, "")

    private val SIZE = Regex("=[wsh]\\d+(-[^/]*)?$")
}

/** Asks for [url], showing the size of it that is already in memory until the right one is ready. */
@Composable
fun rememberCoverRequest(url: String?): ImageRequest? {
    val context = LocalContext.current
    return remember(url, context) {
        if (url == null) return@remember null
        val loaded = LoadedCovers[url]
        ImageRequest
            .Builder(context)
            .data(url)
            .apply {
                if (loaded != null) {
                    placeholderMemoryCacheKey(loaded)
                    crossfade(false)
                }
            }.build()
    }
}
