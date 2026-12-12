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
}
