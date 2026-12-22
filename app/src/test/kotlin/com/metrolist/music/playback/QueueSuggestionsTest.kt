/**
 * Musicard
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.playback

import com.metrolist.innertube.models.WatchEndpoint
import com.metrolist.music.playback.queues.YouTubeQueue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class QueueSuggestionsTest {
    @Test
    fun `shuffled list plays its own songs before suggestions`() {
        repeat(50) {
            val order = shuffledPlayOrder(currentIndex = 3, totalCount = 10) { it >= 6 }

            assertEquals(3, order.first())
            assertEquals(setOf(0, 1, 2, 4, 5), order.slice(1..5).toSet())
            assertEquals(setOf(6, 7, 8, 9), order.slice(6..9).toSet())
        }
    }

    @Test
    fun `the list's own songs come next when shuffling from a suggestion`() {
        val order = shuffledPlayOrder(currentIndex = 5, totalCount = 6) { it >= 4 }

        assertEquals(5, order.first())
        assertEquals(4, order.last())
        assertEquals((0..5).toSet(), order.toSet())
    }

    @Test
    fun `only song radios have a radio song`() {
        assertEquals("abc", YouTubeQueue(WatchEndpoint(videoId = "abc")).radioSongId)
        assertEquals("abc", YouTubeQueue(WatchEndpoint(videoId = "abc", playlistId = "RDAMVMabc")).radioSongId)
        assertNull(YouTubeQueue(WatchEndpoint(videoId = "abc", playlistId = "PL123")).radioSongId)
        assertNull(YouTubeQueue(WatchEndpoint(playlistId = "PL123")).radioSongId)
    }
}
