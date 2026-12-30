package com.mohgwatch.core.util

import com.mohgwatch.core.model.GlucoseReading
import com.mohgwatch.core.model.GlucoseUnit
import com.mohgwatch.core.model.TrendArrow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GlucoseDeltaTest {
    private val now = 1_800_000_000_000L
    private fun reading(value: Float, minutesAgo: Long) = GlucoseReading(value, TrendArrow.STABLE, now - minutesAgo * 60_000, false, false)
    private fun mgDl(latest: GlucoseReading?, previous: GlucoseReading?) = GlucoseDelta.format(latest, previous, GlucoseUnit.MG_DL)

    @Test fun `delta is the signed difference between the last two readings`() {
        assertEquals("Δ : +12", mgDl(reading(166f, 0), reading(154f, 5)))
        assertEquals("Δ : −3", mgDl(reading(154f, 0), reading(157f, 5)))
        assertEquals("Δ : 0", mgDl(reading(154.4f, 0), reading(154f, 5)))
    }

    @Test fun `mmol delta has one decimal and a comma`() {
        assertEquals("Δ : +0,5", GlucoseDelta.format(reading(162f, 0), reading(153f, 5), GlucoseUnit.MMOL_L))
        assertEquals("Δ : 0", GlucoseDelta.format(reading(154.2f, 0), reading(154f, 5), GlucoseUnit.MMOL_L))
    }

    @Test fun `no delta without two readings at most fifteen minutes apart`() {
        assertNull(mgDl(null, null))
        assertNull(mgDl(reading(154f, 0), null))
        assertNull(mgDl(reading(154f, 0), reading(150f, 16)))
        assertNull(mgDl(reading(154f, 5), reading(150f, 5)))
        assertEquals("Δ : +4", mgDl(reading(154f, 0), reading(150f, 15)))
    }
}
