package com.metrolist.innertube.pages

import com.metrolist.innertube.models.Album
import com.metrolist.innertube.models.BrowseEndpoint
import com.metrolist.innertube.models.SongItem
import com.metrolist.innertube.models.WatchEndpoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ChannelUploadsTest {
    private fun song(
        id: String,
        album: Album? = null,
    ) = SongItem(id = id, title = id, artists = emptyList(), album = album, thumbnail = "")

    private fun result(
        ids: List<String>,
        automixStart: Int? = null,
    ) = NextResult(
        items = ids.map { song(it) },
        continuation = "more",
        endpoint = WatchEndpoint(),
        automixStart = automixStart,
    )

    @Test
    fun `upload lists are named after the channel`() {
        assertEquals("UULPabc", ChannelUploads.popular("UCabc")?.browseId)
        assertEquals("UULFabc", ChannelUploads.newest("UCabc")?.browseId)
        assertNull(ChannelUploads.popular("LAabc"))
    }

    @Test
    fun `a profile's uploads count as its songs, its videos do not`() {
        val items = listOf(song("a"))
        assertTrue(ArtistSection("Songs", items, ChannelUploads.popular("UCabc")).isSongList)
        assertFalse(ArtistSection("Videos", items, ChannelUploads.newest("UCabc")).isSongList)
        assertFalse(ArtistSection("Videos", items, null).isSongList)
        assertFalse(ArtistSection("Songs", emptyList(), ChannelUploads.popular("UCabc")).isSongList)
    }

    @Test
    fun `an artist's top songs are told by their album`() {
        val items = listOf(song("a", Album(name = "Album", id = "MPRE")))
        assertTrue(ArtistSection("Top songs", items, BrowseEndpoint("VLOLAK5uy")).isSongList)
    }

    @Test
    fun `a long list goes on with its next page`() {
        val page = result(listOf("a", "b")).toUploadsPage()
        assertEquals(listOf("a", "b"), page.items.map { it.id })
        assertEquals("more", page.continuation)
    }

    @Test
    fun `the automix after a short list is left out`() {
        val page = result(listOf("a", "b", "mix"), automixStart = 2).toUploadsPage()
        assertEquals(listOf("a", "b"), page.items.map { it.id })
        assertNull(page.continuation)
    }
}
