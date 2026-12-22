/**
 * Musicard
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.playback

/**
 * A random play order of [totalCount] queue indices that starts with [currentIndex]. The songs for
 * which [isSuggestion] is true all come after the others, so a shuffled list plays its own songs
 * before anything suggested.
 */
internal fun shuffledPlayOrder(
    currentIndex: Int,
    totalCount: Int,
    isSuggestion: (Int) -> Boolean,
): IntArray {
    val (suggested, own) = (0 until totalCount).filter { it != currentIndex }.partition(isSuggestion)
    val current = if (currentIndex in 0 until totalCount) listOf(currentIndex) else emptyList()
    return (current + own.shuffled() + suggested.shuffled()).toIntArray()
}
