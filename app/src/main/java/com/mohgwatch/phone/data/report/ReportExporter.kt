package com.mohgwatch.phone.data.report

import android.content.Context
import android.os.Build
import com.mohgwatch.core.model.UserSettings
import com.mohgwatch.phone.BuildConfig
import com.mohgwatch.phone.data.PatientProfile
import com.mohgwatch.phone.data.SettingsStore
import com.mohgwatch.phone.data.history.HistoryCsv
import com.mohgwatch.phone.data.history.HistoryDao
import com.mohgwatch.phone.data.history.HistoryDatabase
import com.mohgwatch.phone.data.history.SourceCode
import java.io.OutputStream
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/** Loads the chosen full days from the local history and writes the PDF report; returns the page count. */
internal object ReportExporter {
    suspend fun write(context: Context, out: OutputStream, from: LocalDate, to: LocalDate, sections: Set<ReportSection>,
              targetLow: Float, targetHigh: Float): Int =
        withContext(Dispatchers.IO) {
            require(!to.isBefore(from) && sections.isNotEmpty())
            val settings = SettingsStore(context).getSettings()
            require(TargetRange.isValid(targetLow, targetHigh, settings.veryHighThreshold))
            val stats = ReportStats(input(HistoryDatabase.get(context).dao(), settings, from, to, targetLow, targetHigh))
            val meta = ReportMeta(
                patientName = settings.patientName.trim(),
                birthDate = PatientProfile.formatBirthDate(settings.patientBirthDate),
                unit = settings.unit,
                sourceName = settings.dataSource.displayName,
                appVersion = BuildConfig.VERSION_NAME,
                androidVersion = Build.VERSION.RELEASE.orEmpty(),
                deviceModel = listOf(Build.MANUFACTURER, Build.MODEL).filter { !it.isNullOrBlank() }.joinToString(" "),
                generatedOn = LocalDate.now(stats.input.zone),
                alarmsEnabled = settings.notifyOutOfRange,
                alarmLow = settings.lowThreshold,
                alarmHigh = settings.highThreshold,
                disconnectAlarmEnabled = settings.notifyDisconnect,
                staleDataMinutes = settings.activeStaleDataMinutes)
            ReportPdf(stats, meta).write(out, sections)
        }

    internal suspend fun input(dao: HistoryDao, settings: UserSettings, from: LocalDate, to: LocalDate,
                               targetLow: Float, targetHigh: Float): ReportInput {
        // The same zone as the history screens and the CSV export.
        val zone = HistoryCsv.POLAND
        val start = from.atStartOfDay(zone).toInstant().toEpochMilli()
        val end = to.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1
        // A reading just before the range fills its first slots; those just after it complete the last meal.
        val readings = dao.readings(SourceCode.of(settings.dataSource), start - ReportStats.HOLD_MS, end + ReportStats.POST_MEAL_MS).first()
        return ReportInput(from, to, zone, readings, dao.injectionList(start, end),
            targetLow, targetHigh, settings.veryHighThreshold, System.currentTimeMillis())
    }

    fun fileName(from: LocalDate, to: LocalDate) = "mohgwatch-raport-$from-$to.pdf"
}
