package com.metrolist.music.ui.wrapped

import com.metrolist.music.ui.screens.wrapped.WrapAvailability
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class WrapAvailabilityTest {
    @Test
    fun `wrap comes back every December with that year's number and dates`() {
        for (year in 2026..2040) {
            assertFalse(WrapAvailability.isAvailable(LocalDate.of(year, 11, 30)))
            assertTrue(WrapAvailability.isAvailable(LocalDate.of(year, 12, 1)))
            assertTrue(WrapAvailability.isAvailable(LocalDate.of(year, 12, 31)))
            assertFalse(WrapAvailability.isAvailable(LocalDate.of(year + 1, 1, 1)))
            assertEquals(year, WrapAvailability.year(LocalDate.of(year, 12, 1)))
            assertEquals(LocalDate.of(year, 12, 1), WrapAvailability.periodEnd(year).toLocalDate())
        }
    }

    @Test
    fun `an opened wrap keeps the card slim only until the next year's wrap`() {
        assertFalse(WrapAvailability.isCardSlim(0, LocalDate.of(2026, 12, 1)))
        assertTrue(WrapAvailability.isCardSlim(2026, LocalDate.of(2026, 12, 31)))
        assertFalse(WrapAvailability.isCardSlim(2026, LocalDate.of(2027, 12, 1)))
    }
}
