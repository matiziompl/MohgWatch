package com.mohgwatch.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SensorLifeTest {
    private val hour = 3_600_000L

    @Test fun `remaining time counts down from the start plus lifetime`() {
        assertEquals(10 * hour, SensorLife.remainingMillis(startMillis = 1_000L, lifetimeHours = 240, nowMillis = 1_000L + 230 * hour))
        assertNull(SensorLife.remainingMillis(startMillis = 0L, lifetimeHours = 240, nowMillis = 5_000L))
    }

    @Test fun `two days or more show whole days`() {
        assertEquals("9 dni", SensorLife.label(9 * 24 * hour + 5 * hour, polish = true))
        assertEquals("2 dni", SensorLife.label(48 * hour, polish = true))
        assertEquals("9 days", SensorLife.label(9 * 24 * hour, polish = false))
    }

    @Test fun `the last but one day shows a day and hours`() {
        assertEquals("1 dzień, 5 godzin", SensorLife.label(29 * hour + 10 * 60_000L, polish = true))
        assertEquals("1 dzień, 2 godziny", SensorLife.label(26 * hour, polish = true))
        assertEquals("1 dzień, 1 godzina", SensorLife.label(25 * hour, polish = true))
        assertEquals("1 dzień, 0 godzin", SensorLife.label(24 * hour, polish = true))
        assertEquals("1 day, 1 hour", SensorLife.label(25 * hour, polish = false))
    }

    @Test fun `the last day shows hours with Polish plurals`() {
        assertEquals("23 godziny", SensorLife.label(23 * hour, polish = true))
        assertEquals("12 godzin", SensorLife.label(12 * hour, polish = true))
        assertEquals("1 godzina", SensorLife.label(hour + 1, polish = true))
        assertEquals("mniej niż godzina", SensorLife.label(10 * 60_000L, polish = true))
        assertEquals("5 hours", SensorLife.label(5 * hour, polish = false))
    }

    @Test fun `lifetime is written as days and hours`() {
        assertEquals("10 dni, 0 godzin", SensorLife.durationLabel(240, polish = true))
        assertEquals("1 dzień, 12 godzin", SensorLife.durationLabel(36, polish = true))
        assertEquals("10 days, 12 hours", SensorLife.durationLabel(252, polish = false))
    }

    @Test fun `a manual end replaces start plus lifetime`() {
        assertEquals(5 * hour, SensorLife.remainingMillis(1_000L, 240, nowMillis = 1_000L + hour, manualEndMillis = 1_000L + 6 * hour))
        assertEquals(-hour, SensorLife.remainingMillis(1_000L, 240, nowMillis = 1_000L + 7 * hour, manualEndMillis = 1_000L + 6 * hour))
        assertEquals(hour, SensorLife.remainingMillis(0L, 240, nowMillis = hour, manualEndMillis = 2 * hour))
    }

    @Test fun `a new start forgets the end of the previous sensor`() {
        val ended = UserSettings(xdripSensorStartMillis = hour, xdripSensorEndMillis = 5 * hour)
        val started = ended.withSensorStart(10 * hour)
        assertEquals(10 * hour, started.xdripSensorStartMillis)
        assertEquals(0L, started.xdripSensorEndMillis)
    }

    @Test fun `the end must be after the start`() {
        val settings = UserSettings(xdripSensorStartMillis = 5 * hour)
        assertNull(settings.withSensorEnd(5 * hour))
        assertEquals(6 * hour, settings.withSensorEnd(6 * hour)!!.xdripSensorEndMillis)
        assertEquals(6 * hour, UserSettings().withSensorEnd(6 * hour)!!.xdripSensorEndMillis)
        assertEquals(0L, settings.copy(xdripSensorEndMillis = 6 * hour).withSensorEnd(0L)!!.xdripSensorEndMillis)
    }
}
