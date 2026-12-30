package com.mohgwatch.phone.data.backup

import com.mohgwatch.core.model.UserSettings
import com.mohgwatch.phone.data.history.GlucoseRecord
import com.mohgwatch.phone.data.history.HistoryDatabase
import com.mohgwatch.phone.data.history.Injection
import com.mohgwatch.phone.data.history.InjectionType
import com.mohgwatch.phone.data.history.MealType
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DataRestoreTest {
    private val now = 1_796_000_012_345L
    private val minute = 60_000L
    private val readings = listOf(GlucoseRecord(now - 5 * minute, 1, 123.4f, 3), GlucoseRecord(now, 0, 71f, 0))
    private val injections = listOf(
        Injection(timestamp = now - minute, type = InjectionType.BOLUS, meal = MealType.LUNCH, carbsGrams = 45.5,
            insulinUnits = 6.5, multiplier = 1.4, note = "=pizza; \"duża\"\nz serem"),
        Injection(timestamp = now, type = InjectionType.NIGHT, insulinUnits = 12.0))
    private val db = androidx.room.Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), HistoryDatabase::class.java).build()

    @org.junit.After fun close() = db.close()

    private fun zip(vararg files: Pair<String, String>) = ByteArrayOutputStream().also { out ->
        ZipOutputStream(out).use { zip ->
            files.forEach { (name, text) -> zip.putNextEntry(ZipEntry(name)); zip.write(text.toByteArray()); zip.closeEntry() }
        }
    }.toByteArray()

    private fun read(bytes: ByteArray) = DataRestore.read(ByteArrayInputStream(bytes))

    @Test fun `everything written by the export comes back unchanged`() {
        val out = ByteArrayOutputStream()
        DataBackup.writeZip(out, readings, injections, UserSettings(lowThreshold = 65f, urgentLowMgDl = 50), now)
        val data = read(out.toByteArray())
        assertEquals(readings, data.readings)
        assertEquals(injections, data.injections)
        assertEquals(65f, data.settings?.lowThreshold)
        assertEquals(50, data.settings?.urgentLowMgDl)
    }

    @Test fun `a file from before v4_0 is read to the minute`() {
        val data = read(zip(
            "glukoza.csv" to "\uFEFFData i godzina;Strefa;Czas UTC;Glukoza [mg/dL];Glukoza [mmol/L];Trend;Źródło\r\n" +
                "2027-01-10 13:05;UTC+01:00;2027-01-10 12:05;98;5,4;Spadek;xDrip+\r\n",
            "wstrzykniecia.csv" to "\uFEFFData i godzina;Strefa;Czas UTC;Typ;Posiłek;Węglowodany [g];Insulina [j];Mnożnik;Notatka\r\n" +
                "2027-01-10 13:05;UTC+01:00;2027-01-10 12:05;Bolus;Obiad;40;5,5;;\r\n"))
        val time = java.time.Instant.parse("2027-01-10T12:05:00Z").toEpochMilli()
        assertEquals(listOf(GlucoseRecord(time, 1, 98f, 2)), data.readings)
        assertEquals(listOf(Injection(timestamp = time, type = InjectionType.BOLUS, meal = MealType.LUNCH, carbsGrams = 40.0, insulinUnits = 5.5)), data.injections)
        assertNull(data.settings)
    }

    @Test fun `damaged settings do not block the glucose and injections`() {
        val out = ByteArrayOutputStream()
        DataBackup.writeZip(out, readings, injections, UserSettings(), now)
        val files = java.util.zip.ZipInputStream(ByteArrayInputStream(out.toByteArray())).use { zip ->
            generateSequence { zip.nextEntry }.map { it.name to zip.readBytes().toString(Charsets.UTF_8) }.toList()
        }
        val broken = files.map { (name, text) -> name to if (name == "ustawienia.json") "{\"schemaVersion\": 99}" else text }
        val data = read(zip(*broken.toTypedArray()))
        assertEquals(readings, data.readings)
        assertEquals(injections, data.injections)
        assertNull(data.settings)
        assertTrue(data.settingsDamaged)
    }

    @Test fun `the retention grows to keep every restored reading and never shrinks`() {
        val day = 24 * 60 * minute
        fun retention(ageDays: Int, current: Int) =
            DataRestore.retentionFor(listOf(readings[1].copy(timestamp = now - ageDays * day)), current, now)
        assertEquals(365, retention(10, 365))
        assertEquals(730, retention(500, 365))
        assertEquals(365, retention(100, 90))
        assertEquals(730, retention(10, 730))
        assertEquals(730, retention(900, 90))
        assertEquals(90, DataRestore.retentionFor(emptyList(), 90, now))
    }

    @Test fun `another or a damaged file is refused`() {
        assertThrows(Exception::class.java) { read("to nie jest zip".toByteArray()) }
        assertThrows(Exception::class.java) { read(zip("glukoza.csv" to "a;b\r\n1;2\r\n", "wstrzykniecia.csv" to "")) }
        assertThrows(Exception::class.java) { read(zip("inny.txt" to "x")) }
    }

    @Test fun `only missing entries are added and a corrected dose is kept`() = runBlocking {
        val dao = db.dao()
        dao.insertReadings(listOf(readings[0].copy(timestamp = readings[0].timestamp - 1_000L)))
        dao.insertInjection(injections[0].copy(insulinUnits = 7.0))
        val data = RestoredData(readings, injections)
        val added = DataRestore.write(db, data)
        assertEquals(listOf(readings[1]), added.readings)
        assertEquals(listOf(injections[1]), added.injections)
        assertEquals(listOf(7.0, 12.0), dao.injectionsSince(0L).map { it.insulinUnits })
        val again = DataRestore.write(db, data)
        assertTrue(again.readings.isEmpty() && again.injections.isEmpty())
        assertEquals(2, dao.readingsSince(0L).size)
    }
}
