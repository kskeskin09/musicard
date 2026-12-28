package com.metrolist.music.playback.dj

import android.net.Uri
import androidx.media3.datasource.ByteArrayDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.extractor.wav.WavExtractor
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowMediaCodec
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class, sdk = [33])
class SongBeatReaderTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Before
    fun setUp() =
        ShadowMediaCodec.addDecoder("audio/raw", ShadowMediaCodec.CodecConfig(65_536, 65_536) { input, output -> output.put(input) })

    @After
    fun tearDown() = ShadowMediaCodec.clearCodecs()

    /** Finds a song only by its key, and says it came from another address, like a redirected stream. */
    private class Redirected(
        private val song: ByteArray?,
        private val bytes: ByteArrayDataSource = ByteArrayDataSource(song ?: ByteArray(1)),
    ) : DataSource by bytes {
        override fun open(dataSpec: DataSpec): Long {
            if (song == null || dataSpec.key != "song") throw IOException("Not stored")
            return bytes.open(dataSpec)
        }

        override fun getUri(): Uri = Uri.parse("https://other.server/stream")
    }

    private fun reader(
        stored: ByteArray?,
        loaded: ByteArray? = null,
    ) = SongBeatReader({ Redirected(stored) }, { Redirected(loaded) }, ExtractorsFactory { arrayOf(WavExtractor()) }, SongTempos(folder.newFile()))

    /** A drum hit twice a second, so 120 beats a minute. */
    private fun song(seconds: Int): ByteArray {
        val samples = seconds * RATE
        val wav = ByteBuffer.allocate(44 + samples * 2).order(ByteOrder.LITTLE_ENDIAN)
        wav.put("RIFF".toByteArray()).putInt(36 + samples * 2).put("WAVEfmt ".toByteArray())
        wav.putInt(16).putShort(1).putShort(1).putInt(RATE).putInt(RATE * 2).putShort(2).putShort(16)
        wav.put("data".toByteArray()).putInt(samples * 2)
        repeat(samples) {
            val time = (it % (RATE / 2)).toDouble() / RATE
            wav.putShort((25_000 * exp(-time * 30) * sin(2 * PI * 100 * time)).toInt().toShort())
        }
        return wav.array()
    }

    @Test
    fun `a stored song is read although its stream was redirected`() {
        val reader = reader(stored = song(120))
        assertEquals(120.0, reader.beginning("song") { true }!!.grid!!.bpm, 0.5)
        assertEquals(120.0, reader.ending("song", 120_000) { true }!!.grid!!.bpm, 0.5)
    }

    @Test
    fun `a missing song is only loaded when that is allowed`() {
        val reader = reader(stored = null, loaded = song(120))
        assertNull(reader.ending("song", 120_000) { true })
        assertNotNull(reader.ending("song", 120_000, mayLoad = true) { true }!!.grid)
    }

    @Test
    fun `a song shorter than the measured piece is read`() = assertNotNull(reader(stored = song(35)).beginning("song") { true }!!.grid)

    private companion object {
        const val RATE = 22_050
    }
}
