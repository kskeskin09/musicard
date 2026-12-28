/**
 * Musicard (C) 2026, based on Metrolist
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.playback.dj

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec

/**
 * Some streams are only handed out in pieces: whatever is asked for, [source] ends after one of
 * them. This goes on with the next piece, so the song reads as one file.
 */
@OptIn(UnstableApi::class)
internal class JoinedPiecesDataSource(
    private val source: DataSource,
) : DataSource by source {
    private var spec: DataSpec? = null
    private var read = 0L
    private var readInPiece = 0L

    override fun open(dataSpec: DataSpec): Long {
        spec = dataSpec
        read = 0
        readInPiece = 0
        source.open(dataSpec)
        // The length of the first piece is not the length of the song.
        return dataSpec.length
    }

    override fun read(
        buffer: ByteArray,
        offset: Int,
        length: Int,
    ): Int {
        if (length == 0) return 0
        while (true) {
            val count = source.read(buffer, offset, length)
            if (count != C.RESULT_END_OF_INPUT) {
                read += count
                readInPiece += count
                return count
            }
            val spec = checkNotNull(spec)
            // An empty piece means the song is over.
            if (readInPiece == 0L || read == spec.length) return C.RESULT_END_OF_INPUT
            readInPiece = 0
            source.close()
            source.open(spec.subrange(read))
        }
    }
}
