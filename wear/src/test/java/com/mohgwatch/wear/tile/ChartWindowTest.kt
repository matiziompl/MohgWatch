package com.mohgwatch.wear.tile

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar

class ChartWindowTest {
    private fun at(day: Int, hour: Int, minute: Int = 0): Long = Calendar.getInstance().apply {
        clear()
        set(2026, Calendar.JANUARY, day, hour, minute)
    }.timeInMillis

    @Test fun `window ends at the next three-hour mark`() {
        assertEquals(at(15, 9)..at(15, 15), chartWindow(at(15, 14, 20)))
        assertEquals(at(15, 9)..at(15, 15), chartWindow(at(15, 12)))
        assertEquals(at(15, 12)..at(15, 18), chartWindow(at(15, 15)))
    }

    @Test fun `window crosses midnight`() {
        assertEquals(at(15, 18)..at(16, 0), chartWindow(at(15, 23, 59)))
        assertEquals(at(15, 21)..at(16, 3), chartWindow(at(16, 0)))
    }
}
