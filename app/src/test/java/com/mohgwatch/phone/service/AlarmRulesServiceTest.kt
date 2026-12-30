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
        AlertSnooze.set(org.robolectric.RuntimeEnvironment.getApplication(), 0L)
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

    private fun reading(value: Float, timestamp: Long) = GlucoseReading(value, TrendArrow.STABLE, timestamp, false, value < 70f)
    private fun lowAlertId() = alertId(GlucoseSyncService.ALERT_LOW_CHANNEL_ID)

    @Test fun `an urgent low breaks the snooze, an ordinary low does not`() = runBlocking {
        val now = System.currentTimeMillis()
        AlertSnooze.set(service, now + 15 * 60_000L)
        service.processReading(reading(60f, now - 60_000L))
        assertNull(lowAlertId())
        service.processReading(reading(50f, now))
        assertNotNull(lowAlertId())
        // Back above the urgent limit the snooze counts again.
        service.processReading(reading(58f, now + 1_000L))
        assertNull(lowAlertId())
    }

    @Test fun `an urgent low repeats in its own rhythm, also without a new reading`() = runBlocking {
        val now = System.currentTimeMillis()
        service.processReading(reading(50f, now - 2_000L))
        val first = lowAlertId()
        service.processReading(reading(49f, now - 1_000L))
        assertNotNull(first)
        assertEquals(first, lowAlertId())

        com.mohgwatch.phone.data.WatchState.alertAck.value = com.mohgwatch.core.model.WatchAlertAck("LOW", now - 1_000L)
        org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMinutes(5))
        service.repeatUrgentLow()
        assertNotEquals(first, lowAlertId())
        assertNull("an old watch confirmation must not silence the repeat", com.mohgwatch.phone.data.WatchState.alertAck.value)
    }

    @Test fun `a new urgent low after a recovery alarms at once`() = runBlocking {
        val now = System.currentTimeMillis()
        service.processReading(reading(50f, now - 3_000L))
        val first = lowAlertId()
        service.processReading(reading(90f, now - 2_000L))
        assertNull(lowAlertId())
        service.processReading(reading(50f, now - 1_000L))
        assertNotNull(lowAlertId())
        assertNotEquals(first, lowAlertId())
    }

    @Test fun `urgent repeats resume after a service restart, an ordinary low stays quiet`() = runBlocking {
        val now = System.currentTimeMillis()
        // A restarted service only knows the stored reading; the source sends nothing new.
        GlucoseSyncState.latestReading.value = reading(60f, now - 60_000L)
        service.resumeUrgentLow()
        assertNull(lowAlertId())
        GlucoseSyncState.latestReading.value = reading(50f, now - 60_000L)
        service.resumeUrgentLow()
        val first = lowAlertId()
        assertNotNull(first)
        service.resumeUrgentLow()
        assertEquals(first, lowAlertId())
    }

    @Test fun `the urgent text is replaced without a new alarm when the glucose rises a little`() = runBlocking {
        fun title() = service.getSystemService(NotificationManager::class.java).activeNotifications
            .first { it.id == lowAlertId() }.notification.extras.getString(android.app.Notification.EXTRA_TITLE)
        val now = System.currentTimeMillis()
        service.processReading(reading(50f, now - 2_000L))
        val first = lowAlertId()
        assertEquals("Pilnie niski cukier: 50 mg/dL", title())
        service.processReading(reading(58f, now - 1_000L))
        assertEquals(first, lowAlertId())
        assertEquals("Uwaga na glukozę!", title())
    }

    @Test fun `the urgent alarm can be turned off`() = runBlocking {
        val store = com.mohgwatch.phone.data.SettingsStore(service)
        store.update { it.copy(urgentLowEnabled = false) }
        val now = System.currentTimeMillis()
        service.processReading(reading(50f, now - 1_000L))
        val first = lowAlertId()
        org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMinutes(5))
        service.repeatUrgentLow()
        assertNotNull(first)
        assertEquals(first, lowAlertId())
        store.update { com.mohgwatch.core.model.UserSettings() }
        Unit
    }

    @Test fun `a fall towards the low threshold is announced once and disappears when it stops`() = runBlocking {
        val now = System.currentTimeMillis()
        fun forecast() = service.getSystemService(NotificationManager::class.java).activeNotifications
            .firstOrNull { it.id == Reminders.Kind.PREDICTED_LOW.id }
        listOf(100f to 15, 94f to 10, 88f to 5).forEach { (value, ago) -> service.processReading(reading(value, now - ago * 60_000L)) }
        assertNotNull(forecast())
        assertNull(lowAlertId())
        service.processReading(reading(95f, now))
        assertNull(forecast())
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
