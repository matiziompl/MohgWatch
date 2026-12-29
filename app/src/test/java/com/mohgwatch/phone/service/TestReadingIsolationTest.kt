package com.mohgwatch.phone.service

import android.content.Intent
import com.mohgwatch.core.model.GlucoseReading
import com.mohgwatch.core.model.TrendArrow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.android.controller.ServiceController
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TestReadingIsolationTest {
    private val start = System.currentTimeMillis()
    private val real = GlucoseReading(110f, TrendArrow.STABLE, start - 5 * 60_000L, false, false)
    private lateinit var controller: ServiceController<GlucoseSyncService>

    @Before fun prepare() {
        GlucoseSyncState.latestReading.value = real
        GlucoseSyncState.history.value = listOf(real)
        GlucoseSyncState.testReading.value = null
        GlucoseSyncState.syncStatusText.value = "real status"
        GlucoseSyncState.lastSyncTimestamp.value = 1L
        GlucoseSyncState.lastError.value = "real outage"
    }

    @After fun close() {
        if (::controller.isInitialized) controller.destroy()
        GlucoseSyncState.latestReading.value = null
        GlucoseSyncState.history.value = emptyList()
        GlucoseSyncState.testReading.value = null
        GlucoseSyncState.lastSyncTimestamp.value = 0L
        GlucoseSyncState.lastError.value = null
    }

    private fun inject(value: Float) = runBlocking {
        val intent = Intent().setAction(GlucoseSyncService.ACTION_INJECT_READING).putExtra("glucose_value", value)
        controller = Robolectric.buildService(GlucoseSyncService::class.java, intent).create().startCommand(0, 1)
        withTimeout(20_000L) {
            combine(GlucoseSyncState.testReading, GlucoseSyncState.latestReading) { test, latest -> test != null || latest != real }.first { it }
        }
    }

    @Test fun `a simulated reading does not touch the real state`() {
        inject(55f)
        assertEquals(real, GlucoseSyncState.latestReading.value)
        assertEquals(listOf(real), GlucoseSyncState.history.value)
        assertEquals(55f, GlucoseSyncState.testReading.value?.value)
        assertEquals("real status", GlucoseSyncState.syncStatusText.value)
        assertEquals(1L, GlucoseSyncState.lastSyncTimestamp.value)
        assertEquals("real outage", GlucoseSyncState.lastError.value)
    }

    @Test fun `a real reading measured before the test ends it and is not skipped`() {
        inject(55f)
        val next = real.copy(value = 60f, timestamp = start - 60_000L)
        runBlocking { controller.get().processReading(next) }
        assertEquals(next, GlucoseSyncState.latestReading.value)
        assertEquals(listOf(real, next), GlucoseSyncState.history.value)
        assertNull(GlucoseSyncState.testReading.value)
    }
}
