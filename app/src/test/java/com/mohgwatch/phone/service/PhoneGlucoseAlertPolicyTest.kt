package com.mohgwatch.phone.service

import com.mohgwatch.core.model.*
import org.junit.Assert.*
import org.junit.Test

class PhoneGlucoseAlertPolicyTest {
    private val now = 2_000_000L
    private fun reading(value: Float = 60f, timestamp: Long = now - 1_000L) =
        GlucoseReading(value, TrendArrow.STABLE, timestamp, false, false)

    @Test fun `fresh high to low selects a different hazard`() {
        assertEquals(GlucoseRange.HIGH, PhoneGlucoseAlertPolicy.hazard(reading(220f), now, 70f, 180f))
        assertEquals(GlucoseRange.LOW, PhoneGlucoseAlertPolicy.hazard(reading(60f), now, 70f, 180f))
    }

    @Test fun `old future normal and absent readings never play a glucose alarm`() {
        assertNull(PhoneGlucoseAlertPolicy.hazard(reading(timestamp = now - 10 * 60_000L), now, 70f, 180f))
        assertNull(PhoneGlucoseAlertPolicy.hazard(reading(timestamp = now + 30_001L), now, 70f, 180f))
        assertNull(PhoneGlucoseAlertPolicy.hazard(reading(100f), now, 70f, 180f))
        assertNull(PhoneGlucoseAlertPolicy.hazard(null, now, 70f, 180f))
    }

    @Test fun `delayed sound checks the selected freshness limit`() {
        val measurement = reading(timestamp = now - 3 * 60_000L)
        assertNull(PhoneGlucoseAlertPolicy.hazard(measurement, now, 70f, 180f, 3 * 60_000L))
        assertEquals(GlucoseRange.LOW,
            PhoneGlucoseAlertPolicy.hazard(measurement, now, 70f, 180f, 15 * 60_000L))
    }

    @Test fun `connected watch without recent wrist evidence cannot silence phone`() {
        val settings = UserSettings(mutePhoneWhenWatchConnected = true, nightModeEnabled = false)
        assertFalse(PhoneGlucoseAlertPolicy.shouldMute(settings, GlucoseRange.LOW, true, true, 0L, now))
        assertFalse(PhoneGlucoseAlertPolicy.shouldMute(settings, GlucoseRange.LOW, true, true, now - 10 * 60_000L, now))
        assertFalse(PhoneGlucoseAlertPolicy.shouldMute(settings, GlucoseRange.LOW, true, true, now + 1L, now))
        assertTrue(PhoneGlucoseAlertPolicy.shouldMute(settings, GlucoseRange.LOW, true, true, now - 1L, now))
        assertFalse(PhoneGlucoseAlertPolicy.shouldMute(settings, GlucoseRange.LOW, false, true, now - 1L, now))
        assertFalse(PhoneGlucoseAlertPolicy.shouldMute(settings, GlucoseRange.LOW, true, false, now - 1L, now))
    }

    @Test fun `connection failure respects watch muting even without a glucose reading`() {
        val settings = UserSettings(nightModeEnabled = false)
        assertFalse(PhoneGlucoseAlertPolicy.shouldPlaySound(settings, null, null, true, true, now - 1L, now, confirmedByWatch = true))
        assertTrue(PhoneGlucoseAlertPolicy.shouldPlaySound(settings, null, null, false, true, now - 1L, now, confirmedByWatch = true))
        assertTrue(PhoneGlucoseAlertPolicy.shouldPlaySound(settings, null, null, true, false, now - 1L, now, confirmedByWatch = true))
        assertTrue(PhoneGlucoseAlertPolicy.shouldPlaySound(settings, null, null, true, true, 0L, now, confirmedByWatch = true))
    }

    @Test fun `connection failure obeys the explicit phone sound preference`() {
        val settings = UserSettings(mutePhoneWhenWatchConnected = false)
        assertTrue(PhoneGlucoseAlertPolicy.shouldPlaySound(settings, null, null, true, true, now - 1L, now, confirmedByWatch = true))
    }

    @Test fun `sound requires the matching current glucose hazard`() {
        val settings = UserSettings(nightModeEnabled = false)
        assertTrue(PhoneGlucoseAlertPolicy.shouldPlaySound(settings, reading(), GlucoseRange.LOW, false, false, 0L, now, confirmedByWatch = true))
        assertFalse(PhoneGlucoseAlertPolicy.shouldPlaySound(settings, reading(), GlucoseRange.HIGH, false, false, 0L, now, confirmedByWatch = true))
        assertFalse(PhoneGlucoseAlertPolicy.shouldPlaySound(settings, null, GlucoseRange.LOW, false, false, 0L, now, confirmedByWatch = true))
        assertFalse(PhoneGlucoseAlertPolicy.shouldPlaySound(settings, reading(timestamp = now - settings.staleAfterMillis),
            GlucoseRange.LOW, false, false, 0L, now, confirmedByWatch = true))
    }

    @Test fun `watch without this alarm enabled cannot silence the phone`() {
        val settings = UserSettings(nightModeEnabled = false)
        fun mute(settings: UserSettings, hazard: GlucoseRange?) =
            PhoneGlucoseAlertPolicy.shouldMute(settings, hazard, true, true, now - 1L, now)
        assertTrue(mute(settings, GlucoseRange.LOW))
        assertTrue(mute(settings, GlucoseRange.HIGH))
        assertTrue(mute(settings, null))
        assertFalse(mute(settings.copy(alertLowHapticEnabled = false), GlucoseRange.LOW))
        assertTrue(mute(settings.copy(alertLowHapticEnabled = false), GlucoseRange.HIGH))
        assertFalse(mute(settings.copy(alertHighHapticEnabled = false), GlucoseRange.HIGH))
        assertFalse(mute(settings.copy(notifyStaleDataWatch = false), null))
    }

    @Test fun `silent watch card does not replace the phone sound`() {
        val settings = UserSettings(nightModeEnabled = false, alertLowHapticEnabled = false, watchNotifyOutOfRange = true)
        assertTrue(PhoneGlucoseAlertPolicy.shouldPlaySound(settings, reading(), GlucoseRange.LOW, true, true, now - 1L, now,
            confirmedByWatch = true))
    }

    @Test fun `phone plays when the watch did not confirm the alarm`() {
        val settings = UserSettings(nightModeEnabled = false)
        assertTrue(PhoneGlucoseAlertPolicy.shouldPlaySound(settings, reading(), GlucoseRange.LOW, true, true, now - 1L, now,
            confirmedByWatch = false))
        assertFalse(PhoneGlucoseAlertPolicy.shouldPlaySound(settings, reading(), GlucoseRange.LOW, true, true, now - 1L, now,
            confirmedByWatch = true))
        assertTrue(PhoneGlucoseAlertPolicy.shouldPlaySound(settings, null, null, true, true, now - 1L, now,
            confirmedByWatch = false))
    }

    @Test fun `missing data alarm waits for the configured limit`() {
        val limit = 10 * 60_000L
        fun wait(reason: DisconnectReason, latest: Long?, since: Long = now) =
            PhoneGlucoseAlertPolicy.missingDataAlarmDelay(reason, latest, since, now, limit)
        for (reason in DisconnectReason.entries - DisconnectReason.AUTH_ERROR) {
            assertEquals(limit - 60_000L, wait(reason, now - 60_000L))
            assertEquals(0L, wait(reason, now - limit))
            assertEquals(0L, wait(reason, now - 5 * limit))
            assertEquals(limit, wait(reason, null))
            assertEquals(0L, wait(reason, null, since = now - limit))
        }
        assertEquals(0L, wait(DisconnectReason.AUTH_ERROR, now - 60_000L))
        assertEquals(0L, wait(DisconnectReason.AUTH_ERROR, null))
    }
}
