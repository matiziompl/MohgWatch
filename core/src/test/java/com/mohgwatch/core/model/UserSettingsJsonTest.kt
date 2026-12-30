package com.mohgwatch.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test

class UserSettingsJsonTest {
    private val custom = UserSettings(
        unit = GlucoseUnit.MMOL_L, lowThreshold = 72.5f, highThreshold = 165f, staleDataMinutes = 7,
        watchWristNotifyMode = "off_only", watchNotifyOutOfRange = true, alertLowHapticEnabled = false,
        trendRisingPattern = TrendVibrationPattern.SHORT, trendFallingPattern = TrendVibrationPattern.LONG,
        disconnectSoundUri = "content://sound/1", xdripSensorStartMillis = 1_780_000_000_123L)

    @Test fun `settings survive a JSON round trip`() {
        assertEquals(UserSettings(), UserSettings.fromJson(UserSettings().toJson()))
        assertEquals(custom, UserSettings.fromJson(custom.toJson()))
    }

    @Test fun `the freshness limit of the active source survives a round trip`() {
        for (source in DataSource.entries) {
            val settings = UserSettings(dataSource = source, staleDataMinutes = 7, xdripStaleDataMinutes = 22)
            val expected = if (source == DataSource.XDRIP) 22 else 7
            assertEquals(expected * 60_000L, UserSettings.fromJson(settings.toJson()).staleAfterMillis)
        }
    }

    @Test fun `patient data stays out of the JSON`() {
        val json = custom.copy(patientName = "Jan Kowalski", patientBirthDate = "2005-06-25").toJson()
        for (text in listOf("patient", "Kowalski", "2005-06-25")) assertFalse(text, json.contains(text))
        assertEquals(custom, UserSettings.fromJson(json))
    }

    @Test fun `unreadable JSON throws instead of giving defaults`() {
        for (json in listOf("", "null", "{", "[]", """{"unit":"UNKNOWN"}""", """{"lowThreshold":null}""")) {
            assertThrows(json, Exception::class.java) { UserSettings.fromJson(json) }
        }
    }

    @Test fun `a field from a newer version is ignored and a missing one gets its default`() {
        assertEquals(UserSettings(lowThreshold = 75f), UserSettings.fromJson("""{"lowThreshold":75.0,"future":[1]}"""))
    }
}
