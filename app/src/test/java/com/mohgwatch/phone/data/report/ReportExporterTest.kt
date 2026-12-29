package com.mohgwatch.phone.data.report

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.mohgwatch.core.model.DataSource
import com.mohgwatch.core.model.UserSettings
import com.mohgwatch.phone.data.history.GlucoseRecord
import com.mohgwatch.phone.data.history.HistoryCsv
import com.mohgwatch.phone.data.history.HistoryDatabase
import com.mohgwatch.phone.data.history.SourceCode
import java.time.LocalDate
import java.util.TimeZone
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ReportExporterTest {
    private lateinit var db: HistoryDatabase
    private val originalZone = TimeZone.getDefault()
    private val day = LocalDate.of(2026, 11, 10)
    private val start = day.atStartOfDay(HistoryCsv.POLAND).toInstant().toEpochMilli()
    private val minute = 60_000L

    @Before fun open() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), HistoryDatabase::class.java)
            .allowMainThreadQueries().build()
    }

    @After fun close() {
        TimeZone.setDefault(originalZone)
        db.close()
    }

    private fun input(source: DataSource) = runBlocking {
        ReportExporter.input(db.dao(), UserSettings(dataSource = source), day, day, 70f, 180f)
    }

    private fun store(source: DataSource, vararg readings: Pair<Long, Float>) = runBlocking {
        db.dao().insertReadings(readings.map { (time, value) -> GlucoseRecord(time, SourceCode.of(source), value, 0) })
    }

    @Test fun `report reads only the selected source`() {
        store(DataSource.LIBRE_LINK_UP, start to 100f, start + 5 * minute to 110f)
        store(DataSource.XDRIP, start to 200f, start + 7 * minute to 210f)
        assertEquals(listOf(100f, 110f), input(DataSource.LIBRE_LINK_UP).readings.map { it.valueMgDl })
        assertEquals(listOf(200f, 210f), input(DataSource.XDRIP).readings.map { it.valueMgDl })
    }

    @Test fun `report days follow the history and CSV zone, not the phone zone`() {
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Tokyo"))
        val input = input(DataSource.LIBRE_LINK_UP)
        assertEquals(HistoryCsv.POLAND, input.zone)
        assertEquals(start, ReportStats(input).days.single().startMillis)
    }

    @Test fun `readings around the range cover its first slots and the last meal`() {
        val end = start + 24 * 60 * minute
        store(DataSource.LIBRE_LINK_UP, start - 60 * minute to 1f, start - 10 * minute to 2f, end + 90 * minute to 3f, end + 150 * minute to 4f)
        assertEquals(listOf(2f, 3f), input(DataSource.LIBRE_LINK_UP).readings.map { it.valueMgDl })
    }
}
