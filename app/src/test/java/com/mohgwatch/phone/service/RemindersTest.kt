package com.mohgwatch.phone.service

import android.app.NotificationManager
import com.mohgwatch.core.model.DataSource
import com.mohgwatch.core.model.UserSettings
import com.mohgwatch.phone.data.history.HistoryDatabase
import com.mohgwatch.phone.data.history.Injection
import com.mohgwatch.phone.data.history.InjectionType
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RemindersTest {
    private val context = RuntimeEnvironment.getApplication()
    private val zone = ZoneId.of("Europe/Warsaw")
    private val hour = 3_600_000L
    private fun at(text: String) = LocalDateTime.parse(text).atZone(zone).toInstant().toEpochMilli()
    private fun shown(kind: Reminders.Kind) = context.getSystemService(NotificationManager::class.java).activeNotifications.any { it.id == kind.id }
    private fun check(settings: UserSettings, now: Long) = runBlocking { Reminders.check(context, settings, now, zone) }

    @Test fun `the basal reminder time also counts shortly after midnight`() {
        assertEquals(at("2027-01-10T23:00"), ReminderPolicy.basalOccurrence("23:00", at("2027-01-10T23:01"), zone))
        assertEquals(at("2027-01-10T23:00"), ReminderPolicy.basalOccurrence("23:00", at("2027-01-11T01:30"), zone))
        assertNull(ReminderPolicy.basalOccurrence("23:00", at("2027-01-10T22:59"), zone))
        assertNull(ReminderPolicy.basalOccurrence("23:00", at("2027-01-11T08:00"), zone))
    }

    @Test fun `a missing basal dose is reminded once and the reminder goes away after logging it`() {
        val dao = HistoryDatabase.get(context).dao()
        val settings = UserSettings()
        // Yesterday's dose and today's bolus do not count.
        runBlocking {
            dao.insertInjection(Injection(timestamp = at("2027-01-09T23:20"), type = InjectionType.NIGHT, insulinUnits = 12.0))
            dao.insertInjection(Injection(timestamp = at("2027-01-10T19:00"), type = InjectionType.BOLUS, insulinUnits = 5.0))
        }
        check(settings, at("2027-01-10T22:58"))
        assertFalse(shown(Reminders.Kind.BASAL))
        check(settings.copy(basalReminderEnabled = false), at("2027-01-10T23:01"))
        assertFalse(shown(Reminders.Kind.BASAL))
        check(settings, at("2027-01-10T23:01"))
        assertTrue(shown(Reminders.Kind.BASAL))
        // Nothing removes it after 03:00, so it has to disappear by itself.
        assertEquals(4 * hour - 60_000L, context.getSystemService(NotificationManager::class.java).activeNotifications
            .first { it.id == Reminders.Kind.BASAL.id }.notification.timeoutAfter)
        Reminders.cancel(context, Reminders.Kind.BASAL)
        check(settings, at("2027-01-10T23:03"))
        assertFalse("shown again after it was dismissed", shown(Reminders.Kind.BASAL))
        check(settings.copy(basalReminderTime = "23:30"), at("2027-01-10T23:31"))
        assertTrue(shown(Reminders.Kind.BASAL))
        runBlocking { dao.insertInjection(Injection(timestamp = at("2027-01-10T23:35"), type = InjectionType.NIGHT, insulinUnits = 12.0)) }
        check(settings.copy(basalReminderTime = "23:30"), at("2027-01-10T23:36"))
        assertFalse(shown(Reminders.Kind.BASAL))
        // A dose taken early in the evening is enough.
        runBlocking { dao.insertInjection(Injection(timestamp = at("2027-01-11T21:00"), type = InjectionType.NIGHT, insulinUnits = 12.0)) }
        check(settings, at("2027-01-11T23:01"))
        assertFalse(shown(Reminders.Kind.BASAL))
    }

    @Test fun `the end of the sensor is reminded a day and two hours before`() {
        val end = at("2027-01-10T15:00")
        val settings = UserSettings(dataSource = DataSource.XDRIP, xdripSensorEndMillis = end, basalReminderEnabled = false)
        fun reminded(now: Long, changed: UserSettings = settings): Boolean {
            Reminders.cancel(context, Reminders.Kind.SENSOR_END)
            check(changed, now)
            return shown(Reminders.Kind.SENSOR_END)
        }
        assertFalse(reminded(end - 25 * hour))
        assertFalse(reminded(end - 23 * hour, settings.copy(dataSource = DataSource.LIBRE_LINK_UP)))
        assertFalse(reminded(end - 23 * hour, settings.copy(sensorEndReminderEnabled = false)))
        assertTrue(reminded(end - 23 * hour))
        assertFalse(reminded(end - 20 * hour))
        assertTrue(reminded(end - 2 * hour))
        assertFalse(reminded(end - hour))
        assertFalse(reminded(end + hour))
        // A new sensor starts over.
        assertTrue(reminded(end + hour, settings.copy(xdripSensorEndMillis = end + 20 * hour)))
    }
}
