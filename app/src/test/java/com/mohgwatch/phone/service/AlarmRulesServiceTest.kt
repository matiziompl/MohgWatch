package com.mohgwatch.phone.service

import android.app.NotificationManager
import com.mohgwatch.core.model.DisconnectReason
import com.mohgwatch.core.model.GlucoseReading
import com.mohgwatch.core.model.TrendArrow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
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
class AlarmRulesServiceTest {
    private lateinit var controller: ServiceController<GlucoseSyncService>
    private val service get() = controller.get()

    @Before fun prepare() {
        clearState()
        controller = Robolectric.buildService(GlucoseSyncService::class.java).create()
    }

    @After fun close() {
        controller.destroy()
        clearState()
    }

    private fun clearState() {
        GlucoseSyncState.latestReading.value = null
        GlucoseSyncState.history.value = emptyList()
        GlucoseSyncState.lastSyncTimestamp.value = 0L
        GlucoseSyncState.lastError.value = null
    }

    private fun low(timestamp: Long) = GlucoseReading(55f, TrendArrow.STABLE, timestamp, false, true)

    /** Every new alarm gets a new notification id. */
    private fun alertId(channel: String): Int? = service.getSystemService(NotificationManager::class.java)
        .activeNotifications.firstOrNull { it.notification.channelId == channel }?.id

    private fun lowAlertAfterSecondReading(gapMillis: Long): Pair<Int?, Int?> = runBlocking {
        val now = System.currentTimeMillis()
        val second = now + 25_000L
        service.processReading(low(second - gapMillis))
        val first = alertId(GlucoseSyncService.ALERT_LOW_CHANNEL_ID)
        service.processReading(low(second))
        first to alertId(GlucoseSyncService.ALERT_LOW_CHANNEL_ID)
    }

    @Test fun `phone alarms again when the glucose is still low after a gap`() {
        val (first, second) = lowAlertAfterSecondReading(gapMillis = 10 * 60_000L)
        assertNotNull(first)
        assertNotNull(second)
        assertNotEquals(first, second)
    }

    @Test fun `phone does not repeat the alarm while readings keep coming`() {
        val (first, second) = lowAlertAfterSecondReading(gapMillis = 9 * 60_000L)
        assertNotNull(first)
        assertEquals(first, second)
    }

    @Test fun `first network error is silent but a rejected login alarms at once and only once`() = runBlocking {
        GlucoseSyncState.latestReading.value = low(System.currentTimeMillis() - 60_000L)
        service.reportFailure(DisconnectReason.NETWORK_ERROR, "offline")
        assertNull(alertId(GlucoseSyncService.ALERT_DISCONNECT_CHANNEL_ID))
        service.reportFailure(DisconnectReason.AUTH_ERROR, "rejected")
        val alert = alertId(GlucoseSyncService.ALERT_DISCONNECT_CHANNEL_ID)
        assertNotNull(alert)
        service.reportFailure(DisconnectReason.AUTH_ERROR, "rejected")
        assertEquals(alert, alertId(GlucoseSyncService.ALERT_DISCONNECT_CHANNEL_ID))
    }

    @Test fun `missing data alarm rings by itself when the limit passes between two checks`() = runBlocking {
        GlucoseSyncState.latestReading.value = low(System.currentTimeMillis() - 10 * 60_000L + 3_000L)
        service.reportFailure(DisconnectReason.NETWORK_ERROR, "offline")
        assertNull(alertId(GlucoseSyncService.ALERT_DISCONNECT_CHANNEL_ID))
        kotlinx.coroutines.withTimeout(20_000L) {
            while (alertId(GlucoseSyncService.ALERT_DISCONNECT_CHANNEL_ID) == null) kotlinx.coroutines.delay(100L)
        }
    }

    @Test fun `a new reading cancels the waiting missing data alarm`() = runBlocking {
        val now = System.currentTimeMillis()
        GlucoseSyncState.latestReading.value = low(now - 10 * 60_000L + 3_000L)
        service.reportFailure(DisconnectReason.NETWORK_ERROR, "offline")
        service.processReading(low(now))
        kotlinx.coroutines.delay(4_000L)
        assertNull(alertId(GlucoseSyncService.ALERT_DISCONNECT_CHANNEL_ID))
    }
}
