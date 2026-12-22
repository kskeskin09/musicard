package com.metrolist.music.viewmodels

import com.metrolist.innertube.models.SongItem
import org.junit.Assert.assertEquals
import org.junit.Test

class HomeSpeedDialTest {
    @Test
    fun `home recommendations fill sparse speed dial without replacing pinned items`() {
        val pinned = song("pinned")
        val home = song("home")

        val result =
            buildSpeedDialItems(
                pinned = listOf(pinned),
                keepListening = emptyList(),
                quickPicks = emptyList(),
                home = listOf(pinned.copy(title = "duplicate"), home),
            )

        assertEquals(listOf(pinned, home), result)
    }

    @Test
    fun `quick picks alternate familiar and new songs`() {
        val familiar = listOf(song("a"), song("b"), song("c"))
        val new = listOf(song("x"), song("a"), song("y"))

        assertEquals(
            listOf("a", "x", "b", "c", "y"),
            mixQuickPicks(familiar, new, limit = 20).map { it.id },
        )
        assertEquals(listOf("a", "x"), mixQuickPicks(familiar, new, limit = 2).map { it.id })
        assertEquals(familiar, mixQuickPicks(familiar, emptyList(), limit = 20))
    }

    private fun song(id: String) =
        SongItem(
            id = id,
            title = id,
            artists = emptyList(),
            thumbnail = "",
        )
}
