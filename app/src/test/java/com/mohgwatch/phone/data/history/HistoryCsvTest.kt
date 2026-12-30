package com.mohgwatch.phone.data.history

import com.mohgwatch.core.model.TrendArrow
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class HistoryCsvTest {
    private val winter = Instant.parse("2026-01-15T13:05:00Z").toEpochMilli()
    private val summer = Instant.parse("2026-07-15T13:05:00Z").toEpochMilli()

    private fun glucose(vararg rows: GlucoseRecord) = StringBuilder().also { HistoryCsv.writeGlucose(it, rows.toList()) }.toString()
    private fun injections(vararg rows: Injection) = StringBuilder().also { HistoryCsv.writeInjections(it, rows.toList()) }.toString()

    @Test fun `glucose csv has BOM, semicolons, CRLF and decimal comma`() {
        val csv = glucose(GlucoseRecord(winter, 0, 154f, TrendArrow.STABLE.apiValue))
        assertTrue(csv.startsWith("﻿Data i godzina;Strefa;Czas UTC;Glukoza [mg/dL];Glukoza [mmol/L];Trend;Źródło;Znacznik czasu [ms]\r\n"))
        assertEquals("2026-01-15 14:05;UTC+01:00;2026-01-15 13:05;154;8,5;Stabilny;LibreLinkUp;$winter", csv.split("\r\n")[1])
        assertTrue(csv.endsWith("\r\n"))
    }

    @Test fun `polish time follows daylight saving and keeps UTC`() {
        val line = glucose(GlucoseRecord(summer, 1, 99.5f, TrendArrow.RISING.apiValue)).split("\r\n")[1]
        assertEquals("2026-07-15 15:05;UTC+02:00;2026-07-15 13:05;99,5;5,5;Wzrost;xDrip+;$summer", line)
    }

    @Test fun `injection csv lists every column and leaves missing values empty`() {
        val csv = injections(
            Injection(timestamp = winter, type = InjectionType.BOLUS, meal = MealType.LUNCH, carbsGrams = 55.0,
                insulinUnits = 6.5, multiplier = 1.2, note = "po spacerze"),
            Injection(timestamp = summer, type = InjectionType.NIGHT, insulinUnits = 3.0))
        val lines = csv.removePrefix("﻿").split("\r\n")
        assertEquals("Data i godzina;Strefa;Czas UTC;Typ;Posiłek;Węglowodany [g];Insulina [j];Mnożnik;Notatka;Znacznik czasu [ms]", lines[0])
        assertEquals("2026-01-15 14:05;UTC+01:00;2026-01-15 13:05;Bolus;Obiad;55;6,5;1,2;po spacerze;$winter", lines[1])
        assertEquals("2026-07-15 15:05;UTC+02:00;2026-07-15 13:05;Bazowa;;;3;;;$summer", lines[2])
    }

    @Test fun `notes with separators, quotes and line breaks are quoted`() {
        val csv = injections(Injection(timestamp = winter, type = InjectionType.NIGHT, insulinUnits = 3.0,
            note = "korekta +1j; \"pen\"\nnowy"))
        assertTrue(csv.contains(";\"korekta +1j; \"\"pen\"\"\nnowy\";$winter\r\n"))
    }

    @Test fun `notes that look like formulas are neutralised`() {
        assertEquals("'=SUMA(A1)", HistoryCsv.cell("=SUMA(A1)"))
        assertEquals("'+1j korekty", HistoryCsv.cell("+1j korekty"))
        assertEquals("\"'-1; mniej\"", HistoryCsv.cell("-1; mniej"))
        assertEquals("zwykła", HistoryCsv.cell("zwykła"))
    }

    @Test fun `decimals are rounded without float noise`() {
        assertEquals("0,1", HistoryCsv.decimal(0.1f, 2))
        assertEquals("6,55", HistoryCsv.decimal(6.549999, 2))
        assertEquals("150", HistoryCsv.decimal(150.0, 1))
        assertEquals("", HistoryCsv.decimal(null, 1))
    }

    @Test fun `file name uses the polish date`() {
        assertEquals("mohgwatch-glukoza-2026-01-01.csv",
            HistoryCsv.fileName("glukoza", Instant.parse("2025-12-31T23:30:00Z").toEpochMilli()))
    }

    @Test fun `injection csv keeps two decimals of carbohydrates`() {
        val csv = injections(Injection(timestamp = winter, type = InjectionType.BOLUS, carbsGrams = 20.25, insulinUnits = 2.0))
        assertEquals("20,25", csv.split("\r\n")[1].split(";")[5])
    }
}
