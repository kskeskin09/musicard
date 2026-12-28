package com.metrolist.music.playback.dj

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.datasource.ByteArrayDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSourceUtil
import androidx.media3.datasource.DataSpec
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class, sdk = [33])
class JoinedPiecesDataSourceTest {
    private val song = ByteArray(1_000) { it.toByte() }

    /** Never gives more than 300 bytes for one request, and nothing past the end. */
    private inner class Pieces(
        private val bytes: ByteArrayDataSource = ByteArrayDataSource(song),
    ) : DataSource by bytes {
        private var isOver = false

        override fun open(dataSpec: DataSpec): Long {
            isOver = dataSpec.position >= song.size
            if (isOver) return 0
            return bytes.open(dataSpec.subrange(0, minOf(300, song.size - dataSpec.position)))
        }

        override fun read(
            buffer: ByteArray,
            offset: Int,
            length: Int,
        ) = if (isOver) C.RESULT_END_OF_INPUT else bytes.read(buffer, offset, length)
    }

    private fun readFrom(position: Long): ByteArray {
        val source = JoinedPiecesDataSource(Pieces())
        assertEquals(C.LENGTH_UNSET.toLong(), source.open(DataSpec(Uri.parse("song"), position, C.LENGTH_UNSET.toLong())))
        return DataSourceUtil.readToEnd(source).also { source.close() }
    }

    @Test
    fun `pieces are joined to the whole song`() = assertArrayEquals(song, readFrom(0))

    @Test
    fun `reading can start in the middle`() = assertArrayEquals(song.copyOfRange(450, 1_000), readFrom(450))
}
