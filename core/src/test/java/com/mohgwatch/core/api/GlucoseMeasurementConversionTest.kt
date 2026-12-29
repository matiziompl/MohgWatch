package com.mohgwatch.core.api

import com.mohgwatch.core.api.dto.GlucoseMeasurement
import org.junit.Assert.*
import org.junit.Test

class GlucoseMeasurementConversionTest {
    private fun measurement(timestamp: String? = null, factory: String? = null) =
        GlucoseMeasurement(100f, 100f, timestamp, factory, 3)

    @Test fun `missing or invalid measurement time cannot become a fresh reading`() {
        assertNull(measurement().toGlucoseReading())
        assertNull(measurement("invalid", "invalid").toGlucoseReading())
    }

    @Test fun `factory time preserves actual measurement age when local time is invalid`() {
        val reading = measurement("invalid", "2026-10-01T12:34:56").toGlucoseReading()!!
        assertEquals(1_790_858_096_000L, reading.timestamp)
        assertFalse(reading.isFreshAt(reading.timestamp + 10 * 60_000L))
    }

    @Test fun `readings keep moving forward through the repeated autumn hour`() {
        val original = java.util.TimeZone.getDefault()
        try {
            java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("Europe/Warsaw"))
            val beforeChange = measurement("10/25/2026 2:59:00 AM", "10/25/2026 12:59:00 AM").toGlucoseReading()!!
            val afterChange = measurement("10/25/2026 2:00:00 AM", "10/25/2026 1:00:00 AM").toGlucoseReading()!!
            assertEquals(60_000L, afterChange.timestamp - beforeChange.timestamp)
        } finally {
            java.util.TimeZone.setDefault(original)
        }
    }
}
