/*
 * Musicard Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.ui.utils

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class SharedCoverKeysTest {
    @Test
    fun `a playlist's card and page agree on its key`() {
        assertEquals(playlistCoverKey("PL123"), playlistCoverKey("VLPL123"))
        assertNotEquals(playlistCoverKey("PL123"), albumCoverKey("PL123"))
    }

    @Test
    fun `the same picture is recognised in any size`() {
        val base = "https://lh3.googleusercontent.com/abc_d-E"
        assertEquals(base, LoadedCovers.pictureOf("$base=w544-h544-p-l90-rj"))
        assertEquals(base, LoadedCovers.pictureOf("$base=s120"))
        assertEquals(base, LoadedCovers.pictureOf(base))
        assertEquals("https://i.ytimg.com/vi/x/hq720.jpg?a=w1", LoadedCovers.pictureOf("https://i.ytimg.com/vi/x/hq720.jpg?a=w1"))
    }
}
