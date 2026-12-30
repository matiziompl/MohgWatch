package com.mohgwatch.phone.data.report

import com.mohgwatch.core.model.UserSettings
import com.mohgwatch.phone.data.history.GlucoseRecord
import com.mohgwatch.phone.ui.screens.labelsCollide
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DaySummaryTest {
    private val zone = ZoneId.of("Europe/Warsaw")
    private val day = LocalDate.of(2027, 1, 10)
    private val midnight = day.atStartOfDay(zone).toInstant().toEpochMilli()
    private fun at(minute: Int, value: Float) = GlucoseRecord(midnight + minute * 60_000L, 1, value, 3)

    @Test fun `counts the time in the green range, the mean and the low periods of one day`() {
        // 100 min in range, 20 min low, 80 min in range
        val readings = (0 until 100 step 5).map { at(it, 100f) } + (100 until 120 step 5).map { at(it, 60f) } +
            (120 until 200 step 5).map { at(it, 100f) }
        val now = midnight + 200 * 60_000L
        val summary = DaySummary.of(day, zone, readings, UserSettings(), now)!!
        assertEquals(90, summary.inRangePercent)
        assertEquals(96f, summary.meanMgDl, 0.01f)
        assertEquals(1, summary.lows)
        val wider = DaySummary.of(day, zone, readings, UserSettings(chartTargetLowMgDl = 50), now)!!
        assertEquals(100, wider.inRangePercent)
        assertEquals(0, wider.lows)
    }

    @Test fun `a day without readings has no summary`() {
        assertNull(DaySummary.of(day, zone, emptyList(), UserSettings(), midnight + 1))
        assertNull(DaySummary.of(day, zone, listOf(at(-60, 100f)), UserSettings(), midnight + 60 * 60_000L))
    }

    @Test fun `chart labels collide when they touch`() {
        assertTrue(labelsCollide(0f, 30f, 20f, 30f, 2f))
        assertTrue(labelsCollide(20f, 30f, 0f, 19f, 2f))
        assertFalse(labelsCollide(0f, 30f, 33f, 30f, 2f))
        assertFalse(labelsCollide(33f, 30f, 0f, 30f, 2f))
    }
}
