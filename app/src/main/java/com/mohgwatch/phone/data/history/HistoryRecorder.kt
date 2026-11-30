package com.mohgwatch.phone.data.history

import com.mohgwatch.core.model.DataSource
import com.mohgwatch.core.model.GlucoseReading

/** Writes confirmed source readings to the long-term history and prunes it at most once a day. */
internal class HistoryRecorder(private val dao: HistoryDao) {
    private var lastPrune = 0L

    suspend fun record(source: DataSource, readings: List<GlucoseReading>, retentionDays: Int, nowMillis: Long) {
        val rows = toRecords(source, readings)
        if (rows.isNotEmpty()) dao.insertReadings(rows)
        if (nowMillis - lastPrune >= DAY_MS) {
            lastPrune = nowMillis
            dao.deleteReadingsBefore(nowMillis - retentionDays * DAY_MS)
        }
    }

    companion object {
        const val DAY_MS = 24 * 60 * 60_000L

        fun toRecords(source: DataSource, readings: List<GlucoseReading>): List<GlucoseRecord> =
            readings.filter { it.timestamp > 0 && it.value.isFinite() }
                .map { GlucoseRecord(it.timestamp, SourceCode.of(source), it.value, it.trendArrow.apiValue) }
    }
}
