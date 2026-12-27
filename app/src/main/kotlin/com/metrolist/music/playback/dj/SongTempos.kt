/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.playback.dj

import timber.log.Timber
import java.io.File

/**
 * Remembers the tempo at the start and the end of songs across app restarts, so each song is only
 * analyzed once. Kept as a text file with one line per finding; later lines win.
 */
class SongTempos(
    private val file: File,
) {
    enum class Part { BEGINNING, ENDING }

    /** What is known about a part of a song; [bpm] is null when it has no steady beat. */
    data class Tempo(
        val bpm: Double?,
    )

    private val tempos: HashMap<Pair<String, Part>, Tempo> by lazy(::load)

    @Synchronized
    fun get(
        mediaId: String,
        part: Part,
    ): Tempo? = tempos[mediaId to part]

    @Synchronized
    fun put(
        mediaId: String,
        part: Part,
        bpm: Double?,
    ) {
        if (tempos.put(mediaId to part, Tempo(bpm)) != null) return
        runCatching { file.appendText("$mediaId\t${part.name}\t${bpm ?: 0.0}\n") }
            .onFailure { Timber.tag("SongTempos").w(it, "Could not save the tempo of $mediaId") }
    }

    private fun load(): HashMap<Pair<String, Part>, Tempo> {
        val loaded = HashMap<Pair<String, Part>, Tempo>()
        runCatching {
            if (file.exists()) {
                file.forEachLine { line ->
                    val (id, partName, bpmText) = line.split('\t').takeIf { it.size == 3 } ?: return@forEachLine
                    val part = Part.entries.firstOrNull { it.name == partName } ?: return@forEachLine
                    val bpm = bpmText.toDoubleOrNull() ?: return@forEachLine
                    loaded[id to part] = Tempo(bpm.takeIf { it > 0 })
                }
            }
        }.onFailure { Timber.tag("SongTempos").w(it, "Could not read the saved tempos") }
        return loaded
    }
}
