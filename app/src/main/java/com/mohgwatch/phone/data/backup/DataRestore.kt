package com.mohgwatch.phone.data.backup

import androidx.room.withTransaction
import com.mohgwatch.core.model.UserSettings
import com.mohgwatch.phone.data.SettingsExport
import com.mohgwatch.phone.data.history.GlucoseRecord
import com.mohgwatch.phone.data.history.HistoryCsv
import com.mohgwatch.phone.data.history.HistoryDatabase
import com.mohgwatch.phone.data.history.Injection
import java.io.InputStream
import java.util.zip.ZipInputStream

data class RestoredData(val readings: List<GlucoseRecord>, val injections: List<Injection>, val settings: UserSettings? = null,
    /** The file has settings that cannot be used, e.g. from a newer version; the rest is still fine. */
    val settingsDamaged: Boolean = false)

/** Reads the ZIP written by [DataBackup] and adds only what the phone does not have yet. */
object DataRestore {
    /** Throws when the file is damaged or was not exported by MohgWatch; nothing is stored here. */
    fun read(input: InputStream): RestoredData = ZipInputStream(input).use { zip ->
        var readings: List<GlucoseRecord>? = null
        var injections: List<Injection>? = null
        var settings: Result<UserSettings>? = null
        generateSequence { zip.nextEntry }.forEach { entry ->
            when (entry.name) {
                "glukoza.csv" -> readings = HistoryCsv.readGlucose(zip.bufferedReader(Charsets.UTF_8))
                "wstrzykniecia.csv" -> injections = HistoryCsv.readInjections(zip.bufferedReader(Charsets.UTF_8))
                "ustawienia.json" -> settings = runCatching { SettingsExport.read(zip) }
            }
        }
        RestoredData(requireNotNull(readings), requireNotNull(injections), settings?.getOrNull(), settings?.isFailure == true)
    }

    /**
     * Compared by minute, the precision of older files. An injection with the same minute and type stays as it is on
     * the phone, so a dose corrected after the export is not added a second time.
     */
    suspend fun missing(db: HistoryDatabase, data: RestoredData): RestoredData {
        fun minute(timestamp: Long) = timestamp / 60_000L
        val readings = db.dao().readingsSince(0L).mapTo(HashSet()) { minute(it.timestamp) to it.source }
        val injections = db.dao().injectionsSince(0L).mapTo(HashSet()) { minute(it.timestamp) to it.type }
        return data.copy(readings = data.readings.filter { minute(it.timestamp) to it.source !in readings },
            injections = data.injections.filter { minute(it.timestamp) to it.type !in injections })
    }

    /** The smallest retention that keeps all [readings]; otherwise the daily clean-up would soon delete the restored ones. */
    fun retentionFor(readings: List<GlucoseRecord>, currentDays: Int, nowMillis: Long): Int {
        val oldest = readings.minOfOrNull { it.timestamp } ?: return currentDays
        // One day of margin, so the oldest day is not lost right after midnight.
        val needed = (nowMillis - oldest) / (24 * 60 * 60_000L) + 1
        return maxOf(currentDays, UserSettings.HISTORY_RETENTION_DAYS.firstOrNull { it >= needed } ?: UserSettings.HISTORY_RETENTION_DAYS.last())
    }

    /** All or nothing; returns what was added. */
    suspend fun write(db: HistoryDatabase, data: RestoredData): RestoredData = db.withTransaction {
        missing(db, data).also { added ->
            added.readings.chunked(5_000).forEach { db.dao().insertReadings(it) }
            db.dao().insertInjections(added.injections)
        }
    }
}
