package com.mohgwatch.phone.data

import com.mohgwatch.core.model.UserSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsExportV21Test {
    private fun document(fields: String) = """{"schemaVersion":1,"exportedAt":"2026-11-01T00:00:00Z","settings":{$fields}}"""

    @Test fun `a v2_0 export keeps moved notification switches and gets v2_1 defaults`() {
        val settings = SettingsExport.fromJson(document(
            """"lowThreshold":70.0,"showWristStatusInNotification":false,"showSourceInNotification":false"""))
        assertFalse(settings.showWristStatusInNotification)
        assertFalse(settings.showSourceInNotification)
        assertTrue(settings.historyTabEnabled)
        assertEquals(365, settings.historyRetentionDays)
        assertEquals(0.5f, settings.bolusSuggestionStep)
        assertTrue(settings.notificationShowDelta)
        assertFalse(settings.notificationChartEnabled)
        assertEquals(3, settings.notificationChartHours)
        assertFalse(settings.notificationChartAlwaysVisible)
    }

    @Test fun `v2_1 settings survive an export round trip`() {
        val settings = UserSettings(historyTabEnabled = false, historyRetentionDays = 730, bolusSuggestionStep = 0.1f,
            notificationShowDelta = false, notificationChartEnabled = true, notificationChartHours = 6,
            notificationChartAlwaysVisible = true)
        assertEquals(settings, SettingsExport.fromJson(SettingsExport.toJson(settings, 0L)))
    }

    @Test fun `unsupported v2_1 values are rejected`() {
        listOf(""""historyRetentionDays":10""", """"bolusSuggestionStep":0.3""", """"notificationChartHours":24""").forEach {
            assertThrows(IllegalArgumentException::class.java) { SettingsExport.fromJson(document(it)) }
        }
    }
}
