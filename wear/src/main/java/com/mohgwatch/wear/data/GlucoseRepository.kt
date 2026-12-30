package com.mohgwatch.wear.data

import android.content.Context
import androidx.room.withTransaction
import com.mohgwatch.core.model.GlucoseHistoryPolicy
import com.mohgwatch.core.model.GlucoseReading
import com.mohgwatch.wear.data.db.GlucoseDatabase
import com.mohgwatch.wear.data.db.GlucoseReadingEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Repozytorium danych glukozy na zegarku.
 * Zarządza lokalną bazą Room z odczytami otrzymanymi z telefonu.
 */
class GlucoseRepository(context: Context) {

    private val database = GlucoseDatabase.getInstance(context)
    private val dao = database.glucoseDao()

    /** Obserwuj dwa najnowsze odczyty, najnowszy pierwszy (Flow) */
    fun observeLatestTwo(): Flow<List<GlucoseReading>> =
        dao.observeLatestTwo().map { rows -> rows.map { it.toGlucoseReading() } }

    /** Pobierz najnowszy odczyt (one-shot) */
    suspend fun getLatest(): GlucoseReading? =
        dao.getLatest()?.toGlucoseReading()

    /** Readings from [since] on, oldest first */
    suspend fun getReadingsSince(since: Long): List<GlucoseReading> =
        dao.getReadingsSince(since).map { it.toGlucoseReading() }

    /** Zapisz pojedynczy odczyt */
    suspend fun insertReading(reading: GlucoseReading) {
        insertReadings(listOf(reading))
    }

    /** Zapisz listę odczytów (historia); [replaceAll] usuwa dane poprzedniego źródła lub konta. */
    suspend fun insertReadings(readings: List<GlucoseReading>, replaceAll: Boolean = false) {
        val now = System.currentTimeMillis()
        val retained = GlucoseHistoryPolicy.merge(emptyList(), readings, now)
            .map { GlucoseReadingEntity.fromGlucoseReading(it) }
        database.withTransaction {
            if (replaceAll) dao.deleteAll()
            dao.insertAll(retained)
            dao.deleteOlderThan(now - GlucoseHistoryPolicy.RETENTION_MILLIS)
        }
    }

}
