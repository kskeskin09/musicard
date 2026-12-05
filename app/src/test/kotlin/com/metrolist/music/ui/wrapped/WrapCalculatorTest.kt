package com.metrolist.music.ui.wrapped

import com.metrolist.music.ui.screens.wrapped.ListenerTrait
import com.metrolist.music.ui.screens.wrapped.WrapArtistRef
import com.metrolist.music.ui.screens.wrapped.WrapCalculator
import com.metrolist.music.ui.screens.wrapped.WrapPage
import com.metrolist.music.ui.screens.wrapped.WrapPlay
import com.metrolist.music.ui.screens.wrapped.WrapSong
import com.metrolist.music.ui.screens.wrapped.WrapSongInput
import com.metrolist.music.ui.screens.wrapped.WrapSongPicker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class WrapCalculatorTest {
    private val artistA = WrapArtistRef("a", "Artist A", null)
    private val artistB = WrapArtistRef("b", "Artist B", null)

    private fun song(id: String, artist: WrapArtistRef) =
        WrapSongInput(WrapSong(id, id, artist.name, null, 200), listOf(artist), "album-$id", "Album $id", null)

    private val songs =
        mapOf(
            "s1" to song("s1", artistB),
            "s2" to song("s2", artistA),
            "s3" to song("s3", artistA),
            "s4" to song("s4", artistB),
        )

    private fun plays(id: String, count: Int, hour: Int = 23, day: Int = 1) =
        List(count) { WrapPlay(id, LocalDateTime.of(2026, 3, day + it % 20, hour, 0), 180_000) }

    private val allPlays = plays("s1", 10) + plays("s2", 8) + plays("s3", 7) + plays("s4", 1)

    private fun stats() =
        WrapCalculator.calculate(2026, allPlays, songs, emptyMap(), 0, emptyMap(), LocalDate.of(2026, 12, 20))

    @Test
    fun `top songs card plays the top song and the artist card the top artist's top unused song`() {
        val stats = stats()
        val assigned = WrapSongPicker.assign(stats, WrapSongPicker.pages(stats))
        assertEquals("s1", assigned[WrapPage.TOP_SONGS]?.id)
        // Artist A (s2 + s3 = 15 plays) beats artist B (s1 + s4 = 11 plays); its top song is s2.
        assertEquals("s2", assigned[WrapPage.TOP_ARTIST]?.id)
        // The minutes card wants the second song (s2), which is taken, so it moves on.
        assertEquals("s3", assigned[WrapPage.MINUTES]?.id)
        assertTrue(WrapPage.INTRO !in assigned)
        assertEquals(assigned.size, assigned.values.map { it.id }.toSet().size)
    }

    @Test
    fun `listening mostly at night makes a night owl`() {
        assertEquals(ListenerTrait.NIGHT_OWL, stats().listener.primary.trait)
    }

    @Test
    fun `longest streak counts consecutive days`() {
        val days = listOf(1, 2, 3, 5, 6).map { LocalDate.of(2026, 1, it) }
        assertEquals(3, WrapCalculator.longestStreak(days).days)
    }
}
