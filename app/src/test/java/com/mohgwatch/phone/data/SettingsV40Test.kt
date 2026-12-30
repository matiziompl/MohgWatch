package com.mohgwatch.phone.data

import com.mohgwatch.core.model.UserSettings
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SettingsV40Test {
    private val changed = UserSettings(urgentLowEnabled = false, urgentLowMgDl = 50, urgentLowRepeatMinutes = 10, predictLowEnabled = false,
        basalReminderEnabled = false, basalReminderTime = "22:15", sensorEndReminderEnabled = false, chartTargetLowMgDl = 80,
        chartTargetHighMgDl = 200, daySummaryOnHome = false, daySummaryOnStatus = false)

    @Test fun `v4_0 settings are stored, exported and sent to the watch`() = runBlocking {
        val store = SettingsStore(RuntimeEnvironment.getApplication())
        assertEquals(changed, store.update { changed })
        assertEquals(changed, SettingsExport.fromJson(SettingsExport.toJson(changed, 0L)))
        assertEquals(changed, UserSettings.fromJson(changed.toJson()))
        store.update { UserSettings() }
        Unit
    }

    @Test fun `values outside the allowed ranges are rejected`() {
        listOf(""""urgentLowMgDl":20""", """"urgentLowRepeatMinutes":0""", """"basalReminderTime":"25:00"""",
            """"chartTargetLowMgDl":130""", """"chartTargetHighMgDl":100""").forEach {
            assertThrows(IllegalArgumentException::class.java) { SettingsExport.fromJson("""{"schemaVersion":1,"settings":{$it}}""") }
        }
    }
}
