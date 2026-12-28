/**
 * Musicard (C) 2026, based on Metrolist
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.playback.karaoke

import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.PlaceholderDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.extractor.mkv.MatroskaExtractor
import androidx.media3.extractor.text.SubtitleParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
class SongDecoderTest {
    @get:Rule
    val folder = TemporaryFolder()

    /** The player's data source finds the stored song and its stream by this key. */
    @Test
    fun `the song is asked for by its id`() {
        val asked = mutableListOf<DataSpec>()
        val songs: DataSource.Factory =
            ResolvingDataSource.Factory(PlaceholderDataSource.FACTORY) {
                asked += it
                throw IOException("Stop here")
            }
        val decoder = SongDecoder(songs, ExtractorsFactory { arrayOf(MatroskaExtractor(SubtitleParser.Factory.UNSUPPORTED)) })

        assertThrows(IOException::class.java) { decoder.decode("songId", folder.newFile()) {} }

        assertEquals("songId", asked.first().key)
    }
}
