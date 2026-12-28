/*
 * Musicard Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.music.db

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.metrolist.music.db.entities.Event
import com.metrolist.music.db.entities.SongEntity
import com.metrolist.music.ui.screens.wrapped.WrapAvailability
import java.time.LocalDateTime
import java.time.ZoneOffset
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The Wrap card on Home is only for people who listened to something between Jan 1 and Nov 30. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class HasPlaysTest {
    private lateinit var database: InternalDatabase

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, InternalDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        database.dao.insert(SongEntity(id = "song", title = "Song"))
    }

    @After
    fun tearDown() = database.close()

    private fun play(at: LocalDateTime) = database.dao.insert(Event(songId = "song", timestamp = at, playTime = 60_000))

    private fun millis(at: LocalDateTime) = at.toInstant(ZoneOffset.UTC).toEpochMilli()

    private fun hasPlays(): Boolean =
        runBlocking {
            database.dao.hasPlays(millis(LocalDateTime.of(2026, 1, 1, 0, 0)), millis(WrapAvailability.periodEnd(2026))).first()
        }

    @Test
    fun `no plays at all`() = assertFalse(hasPlays())

    @Test
    fun `plays only outside the period do not count`() {
        play(LocalDateTime.of(2025, 12, 31, 23, 59))
        play(LocalDateTime.of(2026, 12, 1, 0, 0))
        play(LocalDateTime.of(2026, 12, 20, 12, 0))
        assertFalse(hasPlays())
    }

    @Test
    fun `one play inside the period is enough`() {
        play(LocalDateTime.of(2026, 11, 30, 23, 59))
        assertTrue(hasPlays())
    }
}
