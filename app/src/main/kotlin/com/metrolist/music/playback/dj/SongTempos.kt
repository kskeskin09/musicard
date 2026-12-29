/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.playback.dj

import timber.log.Timber
import java.io.File

/**
 * Remembers the tempo and key at the start and the end of songs across app restarts, so each song is only
 * analyzed once. Kept as a text file with one line per finding; later lines win.
 */
class SongTempos(
    private val file: File,
) {
    enum class Part { BEGINNING, ENDING }

    /**
     * What is known about a part of a song; [bpm] is null when it has no steady beat, [key] when
     * it was measured by a version that didn't look for it.
     */
    data class Tempo(
        val bpm: Double?,
        val key: SongKey? = null,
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
        key: SongKey? = null,
    ) {
        val previous = tempos.put(mediaId to part, Tempo(bpm, key))
        if (previous != null && (previous.key != null || key == null)) return
        runCatching { file.appendText("$mediaId\t${part.name}\t${bpm ?: 0.0}\t${key?.fifths ?: ""}\n") }
            .onFailure { Timber.tag("SongTempos").w(it, "Could not save the tempo of $mediaId") }
    }

    private fun load(): HashMap<Pair<String, Part>, Tempo> {
        val loaded = HashMap<Pair<String, Part>, Tempo>()
        runCatching {
            if (file.exists()) {
                file.forEachLine { line ->
                    val fields = line.split('\t').takeIf { it.size in 3..4 } ?: return@forEachLine
                    val (id, partName, bpmText) = fields
                    val part = Part.entries.firstOrNull { it.name == partName } ?: return@forEachLine
                    val bpm = bpmText.toDoubleOrNull() ?: return@forEachLine
                    loaded[id to part] = Tempo(bpm.takeIf { it > 0 }, fields.getOrNull(3)?.toIntOrNull()?.takeIf { it in 0..11 }?.let(::SongKey))
                }
            }
        }.onFailure { Timber.tag("SongTempos").w(it, "Could not read the saved tempos") }
        return loaded
    }
}
