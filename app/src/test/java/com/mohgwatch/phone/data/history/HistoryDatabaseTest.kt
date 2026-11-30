package com.mohgwatch.phone.data.history

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.mohgwatch.core.model.DataSource
import com.mohgwatch.core.model.GlucoseReading
import com.mohgwatch.core.model.TrendArrow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HistoryDatabaseTest {
    private lateinit var db: HistoryDatabase
    private val dao get() = db.dao()
    private val day = HistoryRecorder.DAY_MS
    private val now = 1_800_000_000_000L

    @Before fun open() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), HistoryDatabase::class.java)
            .allowMainThreadQueries().build()
    }

    @After fun close() = db.close()

    private fun reading(timestamp: Long, value: Float) = GlucoseReading(value, TrendArrow.STABLE, timestamp, false, false)

    @Test fun `readings are deduplicated by time and source`() = runBlocking {
        val recorder = HistoryRecorder(dao)
        recorder.record(DataSource.LIBRE_LINK_UP, listOf(reading(now - 60_000, 100f), reading(now, 110f)), 365, now)
        recorder.record(DataSource.LIBRE_LINK_UP, listOf(reading(now, 999f)), 365, now)
        recorder.record(DataSource.XDRIP, listOf(reading(now, 120f)), 365, now)
        val all = dao.readingsSince(0)
        assertEquals(3, all.size)
        assertEquals(110f, all.single { it.timestamp == now && it.dataSource == DataSource.LIBRE_LINK_UP }.valueMgDl)
        assertEquals(listOf(110f), dao.readings(SourceCode.of(DataSource.LIBRE_LINK_UP), now, now).first().map { it.valueMgDl })
    }

    @Test fun `invalid readings are not stored`() = runBlocking {
        HistoryRecorder(dao).record(DataSource.XDRIP, listOf(reading(0, 100f), reading(now, Float.NaN)), 365, now)
        assertTrue(dao.readingsSince(0).isEmpty())
    }

    @Test fun `retention prunes old readings at most once a day`() = runBlocking {
        val recorder = HistoryRecorder(dao)
        dao.insertReadings(listOf(GlucoseRecord(now - 100 * day, 0, 90f, 3), GlucoseRecord(now - 10 * day, 0, 95f, 3)))
        recorder.record(DataSource.LIBRE_LINK_UP, emptyList(), 90, now)
        assertEquals(listOf(now - 10 * day), dao.readingsSince(0).map { it.timestamp })
        dao.insertReadings(listOf(GlucoseRecord(now - 200 * day, 0, 90f, 3)))
        recorder.record(DataSource.LIBRE_LINK_UP, emptyList(), 90, now + 60_000)
        assertEquals(2, dao.readingsSince(0).size)
        recorder.record(DataSource.LIBRE_LINK_UP, emptyList(), 90, now + day)
        assertEquals(1, dao.readingsSince(0).size)
    }

    @Test fun `injections support create, read, update and delete`() = runBlocking {
        val id = dao.insertInjection(Injection(timestamp = now, type = InjectionType.BOLUS, meal = MealType.DINNER,
            carbsGrams = 40.0, insulinUnits = 4.5, multiplier = 1.1, note = "test"))
        val stored = dao.injections(now - day, now).first().single()
        assertEquals(id, stored.id)
        assertEquals(MealType.DINNER, stored.meal)
        dao.updateInjection(stored.copy(insulinUnits = 5.0, note = "zmiana"))
        assertEquals(5.0, dao.injectionsSince(0).single().insulinUnits, 0.0)
        dao.deleteInjection(stored)
        assertTrue(dao.injectionsSince(0).isEmpty())
    }

    @Test fun `last multiplier comes from the newest bolus that has one`() = runBlocking {
        assertNull(dao.lastMultiplier())
        dao.insertInjection(Injection(timestamp = now - 2 * day, type = InjectionType.BOLUS, insulinUnits = 2.0, multiplier = 1.2))
        dao.insertInjection(Injection(timestamp = now - day, type = InjectionType.BOLUS, insulinUnits = 2.0))
        dao.insertInjection(Injection(timestamp = now, type = InjectionType.NIGHT, insulinUnits = 3.0))
        assertEquals(1.2, dao.lastMultiplier()!!, 0.0)
    }
}
