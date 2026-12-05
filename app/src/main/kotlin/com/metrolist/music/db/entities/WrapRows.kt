/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.db.entities

/** One play from the event table, with the local time as epoch millis (the table's own format). */
data class WrapEventRow(
    val songId: String,
    val timestamp: Long,
    val playTime: Long,
)

/** When a song was played for the very first time (epoch millis of the local time). */
data class WrapFirstPlayRow(
    val songId: String,
    val firstPlayed: Long,
)
