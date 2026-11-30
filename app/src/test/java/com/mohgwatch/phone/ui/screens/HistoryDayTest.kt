package com.mohgwatch.phone.ui.screens

import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

class HistoryDayTest {
    private fun hours(bounds: Pair<Long, Long>) = (bounds.second - bounds.first) / 3_600_000L

    @Test fun `doba covers the polish calendar day from midnight to midnight`() {
        val bounds = dayBounds(LocalDate.of(2026, 11, 30))
        assertEquals(Instant.parse("2026-11-29T23:00:00Z").toEpochMilli(), bounds.first)
        assertEquals(Instant.parse("2026-11-30T23:00:00Z").toEpochMilli(), bounds.second)
    }

    @Test fun `days with a clock change last 23 or 25 hours`() {
        assertEquals(23, hours(dayBounds(LocalDate.of(2026, 3, 29))))
        assertEquals(25, hours(dayBounds(LocalDate.of(2026, 10, 25))))
        assertEquals(24, hours(dayBounds(LocalDate.of(2026, 7, 15))))
    }
}
