package com.mohgwatch.phone.data.backup

import com.mohgwatch.phone.data.history.HistoryCsv
import java.time.Instant
import java.time.temporal.ChronoUnit

/** How often the chosen file is overwritten; [days] are Polish calendar days, 0 = only on request. */
enum class BackupFrequency(val days: Int) { DAILY(1), WEEKLY(7), MANUAL(0) }

data class DataBackupState(
    val uri: String? = null,
    val label: String = "",
    val frequency: BackupFrequency = BackupFrequency.DAILY,
    /** Days without a successful export before a reminder; 0 = off. */
    val reminderDays: Int = 7,
    val lastSuccessAt: Long = 0L,
    val lastError: String? = null,
    /** First run with this feature: reminders count from here until the first export. */
    val baselineAt: Long = 0L,
    val lastReminderAt: Long = 0L
)

object DataBackupPolicy {
    /** After an error the file may be incomplete, so the export is repeated without waiting for the next day. */
    fun exportDue(state: DataBackupState, nowMillis: Long): Boolean {
        if (state.uri == null || state.frequency == BackupFrequency.MANUAL) return false
        val days = daysBetween(state.lastSuccessAt, nowMillis)
        return state.lastError != null || days < 0 || days >= state.frequency.days
    }

    /** At most one reminder a day; automatic exports get a day to retry first. */
    fun reminderDue(state: DataBackupState, nowMillis: Long): Boolean {
        val since = maxOf(state.lastSuccessAt, state.baselineAt)
        if (state.reminderDays <= 0 || since <= 0L || daysBetween(state.lastReminderAt, nowMillis) == 0L) return false
        val automatic = state.uri != null && state.frequency != BackupFrequency.MANUAL
        val limit = if (automatic) maxOf(state.reminderDays, state.frequency.days + 1) else state.reminderDays
        return daysBetween(since, nowMillis) >= limit
    }

    private fun daysBetween(from: Long, to: Long): Long = ChronoUnit.DAYS.between(day(from), day(to))

    private fun day(millis: Long) = Instant.ofEpochMilli(millis).atZone(HistoryCsv.POLAND).toLocalDate()
}
