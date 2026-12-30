package com.mohgwatch.phone.data

import com.mohgwatch.core.model.UserSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SettingsStoreTest {
    private val store = SettingsStore(RuntimeEnvironment.getApplication())

    @Test fun `simultaneous changes never overwrite each other`() = runBlocking {
        store.update { UserSettings(patientName = "") }
        val jobs = List(40) { launch(Dispatchers.Default) { store.update { it.copy(patientName = it.patientName + "x") } } }
        jobs.forEach { it.join() }
        assertEquals("x".repeat(40), store.getSettings().patientName)
    }

    @Test fun `update returns what was stored`() = runBlocking {
        val stored = store.update { UserSettings(lowThreshold = 75f, staleDataMinutes = 500) }
        assertEquals(75f, stored.lowThreshold)
        assertEquals(store.getSettings(), stored)
    }

    @Test fun `an unfinished night time typed in an older version falls back to the default`() = runBlocking {
        store.update { UserSettings(nightStartTime = "2", nightEndTime = "06:30") }
        val settings = store.getSettings()
        assertEquals("22:00", settings.nightStartTime)
        assertEquals("06:30", settings.nightEndTime)
    }

    @Test fun `the manual sensor end is stored`() = runBlocking {
        store.update { UserSettings(xdripSensorEndMillis = 1_796_000_000_123L) }
        assertEquals(1_796_000_000_123L, store.getSettings().xdripSensorEndMillis)
    }
}
