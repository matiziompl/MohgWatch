package com.mohgwatch.phone.data

import com.mohgwatch.core.model.ChartOverlayMode
import com.mohgwatch.core.model.UserSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsExportChartTest {
    private fun document(fields: String) = """{"schemaVersion":1,"exportedAt":"2026-12-01T00:00:00Z","settings":{$fields}}"""

    @Test fun `an older export gets the chart and multiplier defaults`() {
        val settings = SettingsExport.fromJson(document(""""lowThreshold":70.0"""))
        assertEquals(ChartOverlayMode.ON_HOLD, settings.chartInjectionLines)
        assertFalse(settings.chartInjectionTimeAlways)
        assertTrue(settings.chartScrubEnabled)
        assertEquals(100, settings.chartGridBaseMgDl)
        assertEquals(50, settings.chartGridStepMgDl)
        assertTrue(settings.multiplierWheel)
        assertEquals(12, settings.homeChartRange)
        assertTrue(settings.insulinWheel)
        assertFalse(settings.mealCycleIncludesNight)
        assertEquals(0L, settings.xdripSensorStartMillis)
        assertEquals(240, settings.xdripSensorLifetimeHours)
    }

    @Test fun `chart settings survive an export round trip`() {
        val settings = UserSettings(chartInjectionLines = ChartOverlayMode.ALWAYS, chartInjectionTimeAlways = true,
            chartScrubEnabled = false, chartGridBaseMgDl = 120, chartGridStepMgDl = 40, multiplierWheel = false, homeChartRange = 0,
            insulinWheel = false, mealCycleIncludesNight = true, xdripSensorStartMillis = 1_796_000_000_123L, xdripSensorLifetimeHours = 252,
            xdripSensorEndMillis = 1_796_500_000_123L)
        assertEquals(settings, SettingsExport.fromJson(SettingsExport.toJson(settings, 0L)))
    }

    @Test fun `out of range grid values are rejected`() {
        listOf(""""chartGridBaseMgDl":10""", """"chartGridStepMgDl":0""", """"chartGridStepMgDl":500""", """"homeChartRange":48""", """"xdripSensorLifetimeHours":0""", """"xdripSensorStartMillis":-5""",
            """"xdripSensorEndMillis":-5""").forEach {
            assertThrows(IllegalArgumentException::class.java) { SettingsExport.fromJson(document(it)) }
        }
    }
}
