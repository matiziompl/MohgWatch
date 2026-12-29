package com.mohgwatch.phone.data.report

import com.mohgwatch.core.model.GlucoseUnit
import com.mohgwatch.phone.data.history.GlucoseRecord
import com.mohgwatch.phone.data.history.Injection
import com.mohgwatch.phone.data.history.InjectionType
import com.mohgwatch.phone.data.history.MealType
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ReportPdfTest {
    private val zone = ZoneId.of("Europe/Warsaw")

    private fun meta(unit: GlucoseUnit = GlucoseUnit.MG_DL) = ReportMeta("Jan Kowalski", "25.06.2005", unit, "LibreLinkUp",
        "3.0", "16", "Test Phone", LocalDate.of(2026, 11, 27), alarmsEnabled = true, alarmLow = 70f, alarmHigh = 180f,
        disconnectAlarmEnabled = true, staleDataMinutes = 10)

    private fun stats(from: LocalDate, to: LocalDate, low: Float = 70f, high: Float = 180f, veryHigh: Float = 250f): ReportStats {
        val start = from.atStartOfDay(zone).toInstant().toEpochMilli()
        val end = to.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val readings = (start until end step 15 * 60_000L).mapIndexed { i, t ->
            GlucoseRecord(t, 0, 60f + (i * 37 % 240), 0)
        }
        val injections = (start until end step 86_400_000L).flatMap { day ->
            listOf(
                Injection(timestamp = day + 8 * 3_600_000L, type = InjectionType.BOLUS, meal = MealType.BREAKFAST,
                    carbsGrams = 40.0, insulinUnits = 2.0, multiplier = 0.5, note = "po; \"spacerze\"\nnowa linia"),
                Injection(timestamp = day + 13 * 3_600_000L, type = InjectionType.BOLUS, meal = MealType.LUNCH, carbsGrams = 80.0, insulinUnits = 4.0),
                Injection(timestamp = day + 22 * 3_600_000L, type = InjectionType.NIGHT, insulinUnits = 2.0))
        }
        return ReportStats(ReportInput(from, to, zone, readings, injections, low, high, veryHigh, Long.MAX_VALUE))
    }

    @Test fun `all sections render across a DST change`() {
        val from = LocalDate.of(2026, 10, 20)
        val to = LocalDate.of(2026, 11, 2)
        val pages = render(stats(from, to), meta())
        assertEquals(ReportStats.estimatePages(from, to, ReportSection.entries.toSet()), pages)
    }

    @Test fun `empty history and mmol unit still render`() {
        val day = LocalDate.of(2026, 11, 10)
        val empty = ReportStats(ReportInput(day, day, zone, emptyList(), emptyList(), 70f, 180f, 250f, Long.MAX_VALUE))
        assertEquals(8, render(empty, meta(GlucoseUnit.MMOL_L)))
    }

    @Test fun `percentage goals are printed only for the consensus range`() {
        val day = LocalDate.of(2026, 11, 10)
        val consensus = agpText(stats(day, day))
        assertTrue(consensus, consensus.contains("Cele: w zakresie > 70%") && consensus.contains("konsensus"))
        assertTrue(consensus, consensus.contains("powyżej 250 < 5%"))
        for (other in listOf(stats(day, day, low = 80f), stats(day, day, high = 160f))) {
            val text = agpText(other)
            assertFalse(text, text.contains("Cele:") || text.contains("konsensus"))
        }
    }

    @Test fun `a custom very high threshold is not given a consensus goal`() {
        val day = LocalDate.of(2026, 11, 10)
        val text = agpText(stats(day, day, veryHigh = 300f))
        assertTrue(text, text.contains("konsensus"))
        assertFalse(text, text.contains("< 5%"))
    }

    private fun agpText(stats: ReportStats): String {
        val text = StringBuilder()
        val canvas = object : Canvas(Bitmap.createBitmap(ReportPdf.W, ReportPdf.H, Bitmap.Config.ARGB_8888)) {
            override fun drawText(value: String, x: Float, y: Float, paint: Paint) { text.appendLine(value) }
        }
        ReportPdf(stats, meta()).draw(setOf(ReportSection.AGP)) { _, drawOn -> drawOn(canvas) }
        return text.toString()
    }

    /** Robolectric has no native PdfDocument, so pages are drawn on a bitmap of the same size. */
    private fun render(stats: ReportStats, meta: ReportMeta): Int {
        val canvas = Canvas(Bitmap.createBitmap(ReportPdf.W, ReportPdf.H, Bitmap.Config.ARGB_8888))
        var drawn = 0
        val count = ReportPdf(stats, meta).draw(ReportSection.entries.toSet()) { index, drawOn ->
            assertEquals(drawn, index)
            drawOn(canvas)
            drawn++
        }
        assertEquals(drawn, count)
        assertTrue(count > 0)
        return count
    }

    @Test fun `readings, axis and injections share one time scale on DST days`() {
        for (day in listOf(LocalDate.of(2026, 3, 29), LocalDate.of(2026, 10, 25), LocalDate.of(2026, 11, 10))) {
            val noon = day.atTime(12, 0).atZone(zone).toInstant().toEpochMilli()
            val stats = ReportStats(ReportInput(day, day, zone, listOf(GlucoseRecord(noon, 0, 60f, 0)),
                listOf(Injection(timestamp = noon, type = InjectionType.BOLUS, insulinUnits = 7.0)), 70f, 180f, 250f, Long.MAX_VALUE))
            var axis = Float.NaN
            var injection = Float.NaN
            var reading = Float.NaN
            val canvas = object : Canvas(Bitmap.createBitmap(ReportPdf.W, ReportPdf.H, Bitmap.Config.ARGB_8888)) {
                override fun drawText(value: String, x: Float, y: Float, paint: Paint) {
                    if (value == "12:00") axis = x + paint.measureText(value) / 2
                    if (value == "7j") injection = x - 1.5f
                }
                override fun drawCircle(cx: Float, cy: Float, radius: Float, paint: Paint) { if (reading.isNaN()) reading = cx }
            }
            ReportPdf(stats, meta()).draw(setOf(ReportSection.DAILY_LOG)) { _, drawOn -> drawOn(canvas) }
            assertEquals("injection on $day", axis, injection, 0.1f)
            assertEquals("reading on $day", axis, reading, 0.1f)
        }
    }
}
