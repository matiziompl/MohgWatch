package com.mohgwatch.phone.data.report

import com.mohgwatch.phone.data.history.GlucoseRecord
import com.mohgwatch.phone.data.history.Injection
import com.mohgwatch.phone.data.history.InjectionType
import com.mohgwatch.phone.data.history.MealType
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReportStatsTest {
    private val zone = ZoneId.of("Europe/Warsaw")
    private val day = LocalDate.of(2026, 11, 10)
    private val start = day.atStartOfDay(zone).toInstant().toEpochMilli()
    private val min = 60_000L

    private fun every(stepMin: Int, fromMin: Int, toMin: Int, value: (Int) -> Float) =
        (fromMin until toMin step stepMin).map { GlucoseRecord(start + it * min, 0, value(it), 0) }

    private fun stats(readings: List<GlucoseRecord>, injections: List<Injection> = emptyList(),
                      from: LocalDate = day, to: LocalDate = day, now: Long = Long.MAX_VALUE) =
        ReportStats(ReportInput(from, to, zone, readings, injections, 70f, 180f, 250f, now))

    @Test fun `15-minute history covers the whole day`() {
        val s = stats(every(15, 0, 1440) { 100f })
        assertEquals(288, s.days.single().values.size)
        assertEquals(100.0, s.coveragePercent, 0.01)
        assertEquals(100f, s.mean, 0.01f)
        assertEquals(100.0, s.shares.inRange, 0.01)
    }

    @Test fun `dense readings do not outweigh sparse history`() {
        // 23 h of 15-minute values at 100 and 1 h of 1-minute values at 300.
        val s = stats(every(15, 0, 1380) { 100f } + every(1, 1380, 1440) { 300f })
        assertEquals(100.0 / 24, s.shares.veryHigh, 0.5)
    }

    @Test fun `gap longer than the hold time counts as missing`() {
        // Readings until 11:55 hold three more slots (up to 15 min), then the day has no data.
        val s = stats(every(5, 0, 720) { 120f })
        assertEquals(147 * 100.0 / 288, s.coveragePercent, 0.01)
    }

    @Test fun `low event needs 15 minutes below the threshold`() {
        val short = stats(every(5, 0, 1440) { if (it in 600 until 610) 60f else 120f })
        assertEquals(0, short.lowEvents.size)
        val long = stats(every(5, 0, 1440) { if (it in 600 until 625) 60f else 120f })
        assertEquals(1, long.lowEvents.size)
        assertEquals(25, long.lowEvents.single().minutes)
    }

    @Test fun `range shares split at 54, low, high and very high`() {
        val values = listOf(50f, 60f, 100f, 200f, 300f)
        val s = stats(every(5, 0, 1440) { values[(it / 5) % 5] })
        with(s.shares) {
            listOf(veryLow, low, inRange, high, veryHigh).forEach { assertEquals(20.0, it, 0.5) }
        }
    }

    @Test fun `GMI follows the published formula`() {
        val s = stats(every(5, 0, 1440) { 148f })
        assertEquals(6.85f, s.gmiPercent, 0.01f)
        assertEquals(51f, s.gmiMmolMol, 0.6f)
        assertEquals(0f, s.cv, 0.01f)
    }

    @Test fun `meal uses glucose at the bolus and the 2 hour peak`() {
        val bolus = Injection(timestamp = start + 540 * min, type = InjectionType.BOLUS, meal = MealType.BREAKFAST,
            carbsGrams = 40.0, insulinUnits = 2.0)
        val readings = every(5, 0, 1440) { if (it in 540..660) 100f + (it - 540) else 100f }
        val meal = stats(readings, listOf(bolus)).meals.single()
        assertEquals(0, meal.window)
        assertEquals(100f, meal.pre, 0.01f)
        assertEquals(220f, meal.post, 0.01f)
    }

    @Test fun `daily totals split bolus and basal`() {
        val s = stats(emptyList(), listOf(
            Injection(timestamp = start + 60 * min, type = InjectionType.BOLUS, carbsGrams = 50.0, insulinUnits = 3.0),
            Injection(timestamp = start + 1300 * min, type = InjectionType.NIGHT, insulinUnits = 2.0)))
        val d = s.days.single()
        assertEquals(50.0, d.carbs, 0.0)
        assertEquals(3.0, d.bolus, 0.0)
        assertEquals(2.0, d.basal, 0.0)
        assertTrue(!s.hasData)
    }

    @Test fun `daylight saving day has 23 hours of slots`() {
        val spring = LocalDate.of(2026, 3, 29)
        val s = ReportStats(ReportInput(spring, spring, zone, emptyList(), emptyList(), 70f, 180f, 250f, Long.MAX_VALUE))
        assertEquals(276, s.days.single().values.size)
    }

    @Test fun `future part of today is not missing data`() {
        val s = stats(every(5, 0, 720) { 120f }, now = start + 720 * min)
        assertEquals(100.0, s.coveragePercent, 0.5)
    }

    @Test fun `meal windows split the day at 4, 10, 16 and 22`() {
        assertEquals(listOf(3, 0, 0, 1, 2, 3, 3), listOf(239, 240, 599, 600, 960, 1320, 0).map(ReportStats::mealWindow))
    }

    @Test fun `percentile interpolates between ranks`() {
        assertEquals(2.5f, ReportStats.percentile(listOf(1f, 2f, 3f, 4f), 50.0), 0.001f)
        assertEquals(1f, ReportStats.percentile(listOf(1f, 2f, 3f, 4f), 0.0), 0.001f)
    }

    @Test fun `page estimate grows with the daily log`() {
        val all = ReportSection.entries.toSet()
        val from = LocalDate.of(2026, 11, 6)
        val to = LocalDate.of(2026, 11, 26)
        // AGP, month, 11 daily-log pages, snapshot, meals, 3 weeks, device, trends.
        assertEquals(1 + 1 + 11 + 1 + 1 + 3 + 1 + 1, ReportStats.estimatePages(from, to, all))
        assertEquals(1, ReportStats.estimatePages(from, to, setOf(ReportSection.AGP)))
    }
}
