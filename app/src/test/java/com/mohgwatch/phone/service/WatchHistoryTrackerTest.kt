package com.mohgwatch.phone.service

import com.mohgwatch.core.model.GlucoseReading
import com.mohgwatch.core.model.TrendArrow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WatchHistoryTrackerTest {
    private val minute = 60_000L
    private val tracker = WatchHistoryTracker().apply { fullSent("a", listOf(1L, 2L), 0L) }

    @Test fun `the first chart is always sent whole`() {
        assertTrue(WatchHistoryTracker().needsFull("a", emptyList(), 0L))
    }

    @Test fun `a reading sent on its own does not resend the chart`() {
        tracker.readingSent(3L)
        assertFalse(tracker.needsFull("a", listOf(2L, 3L), 5 * minute))
    }

    @Test fun `a reading the watch did not get resends the chart`() {
        assertTrue(tracker.needsFull("a", listOf(1L, 2L, 3L), 5 * minute))
    }

    @Test fun `readings of the last half hour are always repeated`() {
        val history = listOf(0L, 5L, 10L, 40L).map { GlucoseReading(100f, TrendArrow.STABLE, it * minute, false, false) }
        assertEquals(listOf(10L * minute, 40L * minute), WatchHistoryTracker.tail(history).map { it.timestamp })
        assertTrue(WatchHistoryTracker.tail(emptyList()).isEmpty())
    }

    @Test fun `another source, a reconnected watch and a passed hour resend the chart`() {
        assertTrue(tracker.needsFull("b", listOf(1L, 2L), minute))
        assertFalse(tracker.needsFull("a", listOf(1L, 2L), 59 * minute))
        assertTrue(tracker.needsFull("a", listOf(1L, 2L), 60 * minute))
        tracker.reset()
        assertTrue(tracker.needsFull("a", listOf(1L, 2L), minute))
    }
}
