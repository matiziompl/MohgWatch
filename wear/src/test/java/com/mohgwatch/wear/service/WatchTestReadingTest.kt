package com.mohgwatch.wear.service

import com.mohgwatch.core.model.GlucoseReading
import com.mohgwatch.core.model.TrendArrow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WatchTestReadingTest {
    private val now = 2_000_000L
    private fun reading(timestamp: Long) = GlucoseReading(55f, TrendArrow.FALLING, timestamp, false, true)

    @After fun clear() { WatchTestReading.state.value = null }

    @Test fun freshTestIsShownFromItsArrivalEvenWhenThePhoneClockDiffers() {
        for (sent in listOf(now - 5_000L, now + 5_000L)) {
            WatchTestReading.receive(reading(sent), now)
            assertEquals(reading(now), WatchTestReading.state.value)
        }
    }

    @Test fun testDeliveredAfterItsEndIsIgnored() {
        WatchTestReading.receive(reading(now - GlucoseReading.TEST_DURATION_MILLIS), now)
        assertNull(WatchTestReading.state.value)
    }
}
