package com.mohgwatch.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LowPredictionTest {
    private val start = 1_800_000_000_000L
    /** Pairs of minute and mg/dL. */
    private fun minutesToLow(vararg points: Pair<Int, Int>, low: Float = 65f): Int? {
        val history = points.map { (minute, value) -> GlucoseReading(value.toFloat(), TrendArrow.STABLE, start + minute * 60_000L, false, false) }
        return LowPrediction.minutesToLow(history, history.last(), low)
    }

    @Test fun `a steady fall is announced with the time that is left`() {
        // 1 mg/dL a minute, 15 mg/dL above the threshold
        assertEquals(15, minutesToLow(0 to 95, 5 to 90, 10 to 85, 15 to 80))
        assertEquals(1, minutesToLow(0 to 75, 5 to 72, 10 to 69, 15 to 65))
    }

    @Test fun `no warning when the threshold is more than 20 minutes away`() {
        assertNull(minutesToLow(0 to 105, 5 to 100, 10 to 95, 15 to 90))
    }

    @Test fun `stable, rising and slowly drifting glucose gives no warning`() {
        assertNull(minutesToLow(0 to 70, 5 to 70, 10 to 70, 15 to 70))
        assertNull(minutesToLow(0 to 66, 5 to 70, 10 to 74, 15 to 78))
        assertNull(minutesToLow(0 to 70, 5 to 69, 10 to 68, 15 to 67))
    }

    @Test fun `one noisy reading after a flat line is not a trend`() {
        assertNull(minutesToLow(0 to 90, 5 to 90, 10 to 90, 15 to 84))
    }

    @Test fun `too few or too close readings give no forecast`() {
        assertNull(minutesToLow(0 to 90, 15 to 75))
        assertNull(minutesToLow(0 to 90, 1 to 85, 2 to 80))
        assertNull(minutesToLow(0 to 120, 30 to 90, 45 to 75))
    }

    @Test fun `an already low value belongs to the low alarm`() {
        assertNull(minutesToLow(0 to 80, 5 to 75, 10 to 70, 15 to 64))
    }

    @Test fun `the urgent limit never lies above the low threshold and follows the switches`() {
        val settings = UserSettings(lowThreshold = 65f)
        assertTrue(settings.isUrgentLow(53f))
        assertFalse(settings.isUrgentLow(54f))
        assertFalse(settings.copy(lowThreshold = 50f).isUrgentLow(52f))
        assertFalse(settings.copy(urgentLowEnabled = false).isUrgentLow(40f))
        assertFalse(settings.copy(notifyOutOfRange = false).isUrgentLow(40f))
    }

    @Test fun `the site name splits into abdomen and thigh`() {
        repeat(6) {
            assertTrue(com.mohgwatch.core.util.InjectionSiteHelper.getSiteName(it, basal = false).endsWith("część brzucha"))
            assertTrue(com.mohgwatch.core.util.InjectionSiteHelper.getSiteName(it, basal = true).endsWith("uda"))
        }
    }
}
