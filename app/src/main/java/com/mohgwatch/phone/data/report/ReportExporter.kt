package com.mohgwatch.phone.data.report

import android.content.Context
import android.os.Build
import com.mohgwatch.phone.BuildConfig
import com.mohgwatch.phone.data.PatientProfile
import com.mohgwatch.phone.data.SettingsStore
import com.mohgwatch.phone.data.history.HistoryDatabase
import java.io.OutputStream
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Loads the chosen full days from the local history and writes the PDF report; returns the page count. */
internal object ReportExporter {
    suspend fun write(context: Context, out: OutputStream, from: LocalDate, to: LocalDate, sections: Set<ReportSection>,
              targetLow: Float, targetHigh: Float): Int =
        withContext(Dispatchers.IO) {
            require(!to.isBefore(from) && sections.isNotEmpty())
            val settings = SettingsStore(context).getSettings()
            require(TargetRange.isValid(targetLow, targetHigh, settings.veryHighThreshold))
            val zone = ZoneId.systemDefault()
            val start = from.atStartOfDay(zone).toInstant().toEpochMilli()
            val end = to.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1
            val dao = HistoryDatabase.get(context).dao()
            // A reading just before midnight still fills the first slots of the range.
            val readings = dao.readingsBetween(start - ReportStats.HOLD_MS, end)
            val injections = dao.injectionList(start, end)
            val stats = ReportStats(ReportInput(from, to, zone, readings, injections,
                targetLow, targetHigh, settings.veryHighThreshold, System.currentTimeMillis()))
            val meta = ReportMeta(
                patientName = settings.patientName.trim(),
                birthDate = PatientProfile.formatBirthDate(settings.patientBirthDate),
                unit = settings.unit,
                sourceName = settings.dataSource.displayName,
                appVersion = BuildConfig.VERSION_NAME,
                androidVersion = Build.VERSION.RELEASE.orEmpty(),
                deviceModel = listOf(Build.MANUFACTURER, Build.MODEL).filter { !it.isNullOrBlank() }.joinToString(" "),
                generatedOn = LocalDate.now(zone),
                alarmsEnabled = settings.notifyOutOfRange,
                alarmLow = settings.lowThreshold,
                alarmHigh = settings.highThreshold,
                disconnectAlarmEnabled = settings.notifyDisconnect,
                staleDataMinutes = settings.activeStaleDataMinutes)
            ReportPdf(stats, meta).write(out, sections)
        }

    fun fileName(from: LocalDate, to: LocalDate) = "mohgwatch-raport-$from-$to.pdf"
}
