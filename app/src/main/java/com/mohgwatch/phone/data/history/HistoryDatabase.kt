package com.mohgwatch.phone.data.history

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import com.mohgwatch.core.model.DataSource
import com.mohgwatch.core.model.TrendArrow
import kotlinx.coroutines.flow.Flow

/** Stable on-disk codes: enum order may change, stored rows must not. */
internal object SourceCode {
    fun of(source: DataSource): Int = when (source) {
        DataSource.LIBRE_LINK_UP -> 0
        DataSource.XDRIP -> 1
    }
    fun toSource(code: Int): DataSource? = DataSource.entries.firstOrNull { of(it) == code }
}

/** One stored measurement; (timestamp, source) is the deduplication key. */
@Entity(tableName = "glucose_readings", primaryKeys = ["timestamp", "source"])
data class GlucoseRecord(
    val timestamp: Long,
    val source: Int,
    val valueMgDl: Float,
    /** [TrendArrow.apiValue]. */
    val trend: Int
) {
    val trendArrow: TrendArrow get() = TrendArrow.fromApiValue(trend)
    val dataSource: DataSource? get() = SourceCode.toSource(source)
}

enum class InjectionType { BOLUS, NIGHT }

enum class MealType { BREAKFAST, LUNCH, DINNER, SNACK }

/** Type and meal of the last injection in the automatic cycle. */
data class CycleEntry(val type: InjectionType, val meal: MealType?)

@Entity(tableName = "injections", indices = [Index("timestamp")])
data class Injection(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestamp: Long,
    val type: InjectionType,
    val meal: MealType? = null,
    val carbsGrams: Double? = null,
    val insulinUnits: Double,
    val multiplier: Double? = null,
    val note: String = ""
)

@Dao
interface HistoryDao {
    /** The first stored value of a measurement wins; later copies of the same reading are ignored. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertReadings(readings: List<GlucoseRecord>)

    @Query("SELECT * FROM glucose_readings WHERE source = :source AND timestamp BETWEEN :from AND :to ORDER BY timestamp")
    fun readings(source: Int, from: Long, to: Long): Flow<List<GlucoseRecord>>

    @Query("SELECT * FROM glucose_readings WHERE timestamp >= :from ORDER BY timestamp, source")
    suspend fun readingsSince(from: Long): List<GlucoseRecord>

    @Query("DELETE FROM glucose_readings WHERE timestamp < :cutoff")
    suspend fun deleteReadingsBefore(cutoff: Long): Int

    @Insert
    suspend fun insertInjection(injection: Injection): Long

    @Insert
    suspend fun insertInjections(injections: List<Injection>)

    @Update
    suspend fun updateInjection(injection: Injection)

    @Delete
    suspend fun deleteInjection(injection: Injection)

    @Query("SELECT * FROM injections WHERE timestamp BETWEEN :from AND :to ORDER BY timestamp DESC")
    fun injections(from: Long, to: Long): Flow<List<Injection>>

    @Query("SELECT * FROM injections WHERE timestamp BETWEEN :from AND :to ORDER BY timestamp")
    suspend fun injectionList(from: Long, to: Long): List<Injection>

    @Query("SELECT * FROM injections WHERE timestamp >= :from ORDER BY timestamp")
    suspend fun injectionsSince(from: Long): List<Injection>

    @Query("SELECT EXISTS(SELECT 1 FROM injections WHERE type = 'NIGHT' AND timestamp >= :from)")
    suspend fun hasBasal(from: Long): Boolean

    @Query("SELECT multiplier FROM injections WHERE type = 'BOLUS' AND multiplier IS NOT NULL ORDER BY timestamp DESC, id DESC LIMIT 1")
    suspend fun lastMultiplier(): Double?

    /** Last breakfast, lunch or dinner (and night injection when it is part of the cycle); snacks do not move the cycle. */
    @Query("SELECT type, meal FROM injections WHERE (type = 'BOLUS' AND meal IN ('BREAKFAST', 'LUNCH', 'DINNER')) " +
        "OR (:includeNight AND type = 'NIGHT') ORDER BY timestamp DESC, id DESC LIMIT 1")
    suspend fun lastCycleEntry(includeNight: Boolean): CycleEntry?
}

/**
 * Long-term local history. It is part of Android Auto Backup (backup rules only exclude credentials and
 * device state), so it uses a rollback journal: a WAL file copied separately could restore an older state.
 */
@Database(entities = [GlucoseRecord::class, Injection::class], version = 1, exportSchema = false)
abstract class HistoryDatabase : RoomDatabase() {
    abstract fun dao(): HistoryDao

    companion object {
        const val FILE_NAME = "mohgwatch_history.db"
        @Volatile private var instance: HistoryDatabase? = null

        fun get(context: Context): HistoryDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, HistoryDatabase::class.java, FILE_NAME)
                .setJournalMode(JournalMode.TRUNCATE)
                .build().also { instance = it }
        }
    }
}
