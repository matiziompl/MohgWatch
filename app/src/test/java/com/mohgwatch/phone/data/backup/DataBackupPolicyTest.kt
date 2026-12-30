package com.mohgwatch.phone.data.backup

import com.mohgwatch.phone.data.history.HistoryCsv
import java.time.LocalDateTime
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DataBackupPolicyTest {
    private fun at(day: Int, hour: Int, minute: Int = 0) =
        LocalDateTime.of(2026, 12, day, hour, minute).atZone(HistoryCsv.POLAND).toInstant().toEpochMilli()
    private val daily = DataBackupState(uri = "content://x", lastSuccessAt = at(10, 23), baselineAt = at(1, 8))
    private fun due(state: DataBackupState, now: Long) = DataBackupPolicy.exportDue(state, now)
    private fun remind(state: DataBackupState, now: Long) = DataBackupPolicy.reminderDue(state, now)

    @Test fun `daily export runs once per Polish calendar day`() {
        assertFalse(due(daily, at(10, 23, 59)))
        assertTrue(due(daily, at(11, 0, 5)))
        assertTrue(due(daily.copy(lastSuccessAt = 0L), at(1, 8)))
    }

    @Test fun `weekly export waits seven days`() {
        val weekly = daily.copy(frequency = BackupFrequency.WEEKLY)
        assertFalse(due(weekly, at(16, 23)))
        assertTrue(due(weekly, at(17, 1)))
    }

    @Test fun `nothing runs by itself without a file or in manual mode`() {
        assertFalse(due(daily.copy(uri = null), at(20, 8)))
        assertFalse(due(daily.copy(frequency = BackupFrequency.MANUAL, lastError = "WRITE_FAILED"), at(20, 8)))
    }

    @Test fun `a failed export is retried the same day because the file may be incomplete`() {
        assertTrue(due(daily.copy(lastError = "INTERRUPTED"), at(10, 23, 30)))
    }

    @Test fun `a clock that was ahead does not stop the exports`() {
        assertTrue(due(daily.copy(lastSuccessAt = at(25, 8)), at(12, 8)))
    }

    @Test fun `reminder comes after the chosen number of days without an export`() {
        val manual = daily.copy(uri = null)
        assertFalse(remind(manual, at(16, 23)))
        assertTrue(remind(manual, at(17, 1)))
        assertFalse(remind(manual.copy(reminderDays = 0), at(30, 8)))
        assertTrue(remind(manual.copy(frequency = BackupFrequency.WEEKLY), at(17, 1)))
    }

    @Test fun `before the first export the reminder counts from the first run`() {
        val fresh = DataBackupState(baselineAt = at(5, 8))
        assertFalse(remind(fresh, at(11, 8)))
        assertTrue(remind(fresh, at(12, 8)))
        assertFalse(remind(DataBackupState(), at(12, 8)))
    }

    @Test fun `reminder appears at most once a day`() {
        val reminded = daily.copy(uri = null, lastReminderAt = at(18, 1))
        assertFalse(remind(reminded, at(18, 20)))
        assertTrue(remind(reminded, at(19, 1)))
    }

    @Test fun `a weekly export gets a day to retry before the reminder`() {
        val weekly = daily.copy(frequency = BackupFrequency.WEEKLY, lastError = "WRITE_FAILED")
        assertFalse(remind(weekly, at(17, 1)))
        assertTrue(remind(weekly, at(18, 1)))
    }
}
