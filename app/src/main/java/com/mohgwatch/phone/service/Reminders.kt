package com.mohgwatch.phone.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.mohgwatch.core.model.DataSource
import com.mohgwatch.core.model.SensorLife
import com.mohgwatch.core.model.UserSettings
import com.mohgwatch.phone.MainActivity
import com.mohgwatch.phone.R
import com.mohgwatch.phone.data.Diagnostics
import com.mohgwatch.phone.data.history.HistoryDatabase
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.CancellationException

internal object ReminderPolicy {
    private const val HOUR_MS = 3_600_000L
    /** A phone switched on much later should not nag about yesterday. */
    const val BASAL_LATE_MS = 4 * HOUR_MS
    /** A basal dose taken this long before the set time still counts for that evening. */
    const val BASAL_EARLY_MS = 12 * HOUR_MS

    /** The latest passed reminder time, or null when it was more than 4 hours ago. */
    fun basalOccurrence(time: String, nowMillis: Long, zone: ZoneId): Long? {
        val now = Instant.ofEpochMilli(nowMillis).atZone(zone)
        val today = now.toLocalDate().atTime(LocalTime.parse(time)).atZone(zone)
        val last = if (today.isAfter(now)) now.toLocalDate().minusDays(1).atTime(LocalTime.parse(time)).atZone(zone) else today
        return last.toInstant().toEpochMilli().takeIf { nowMillis - it <= BASAL_LATE_MS }
    }

    /** Hours before the end whose reminder is due now: 24, then 2; null before that and after the end. */
    fun sensorStage(remainingMillis: Long): Int? = when {
        remainingMillis <= 0L -> null
        remainingMillis <= 2 * HOUR_MS -> 2
        remainingMillis <= 24 * HOUR_MS -> 24
        else -> null
    }
}

/** Ordinary notifications with the system sound; each kind has its own channel, separate from the glucose alarms. */
internal object Reminders {
    enum class Kind(val id: Int, val channel: String, val label: String) {
        PREDICTED_LOW(1201, "mohgwatch_predicted_low", "Prognoza niskiego cukru"),
        BASAL(1202, "mohgwatch_basal_reminder", "Przypomnienie o bazowej"),
        SENSOR_END(1203, "mohgwatch_sensor_end", "Koniec sensora")
    }

    private const val PREFS = "mohgwatch_reminders"
    private val endTime = DateTimeFormatter.ofPattern("dd.MM, HH:mm")

    fun show(context: Context, kind: Kind, title: String, text: String, timeoutMillis: Long? = null) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(kind.channel, kind.label, NotificationManager.IMPORTANCE_HIGH))
        val open = PendingIntent.getActivity(context, kind.id, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        manager.notify(kind.id, NotificationCompat.Builder(context, kind.channel)
            .setSmallIcon(R.drawable.ic_glucose)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .apply { timeoutMillis?.let(::setTimeoutAfter) }
            .build())
    }

    fun cancel(context: Context, kind: Kind) = context.getSystemService(NotificationManager::class.java).cancel(kind.id)

    /** Called in every sync cycle; a failure is logged and must never disturb the glucose monitoring. */
    suspend fun check(context: Context, settings: UserSettings, nowMillis: Long, zone: ZoneId = ZoneId.systemDefault()) {
        try {
            checkBasal(context, settings, nowMillis, zone)
            checkSensor(context, settings, nowMillis, zone)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Diagnostics.record(context, "REMINDER_ERROR", Diagnostics.error(error))
        }
    }

    private suspend fun checkBasal(context: Context, settings: UserSettings, nowMillis: Long, zone: ZoneId) {
        if (!settings.basalReminderEnabled) return
        val due = ReminderPolicy.basalOccurrence(settings.basalReminderTime, nowMillis, zone) ?: return
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val shown = prefs.getLong("basal", 0L) == due
        val taken = HistoryDatabase.get(context).dao().hasBasal(due - ReminderPolicy.BASAL_EARLY_MS)
        if (taken) {
            if (shown) cancel(context, Kind.BASAL)
        } else if (!shown) {
            show(context, Kind.BASAL, "Pora na insulinę bazową", "W dzienniku nie ma jeszcze dzisiejszej dawki bazowej.",
                timeoutMillis = due + ReminderPolicy.BASAL_LATE_MS - nowMillis)
            prefs.edit().putLong("basal", due).apply()
        }
    }

    private fun checkSensor(context: Context, settings: UserSettings, nowMillis: Long, zone: ZoneId) {
        if (!settings.sensorEndReminderEnabled || settings.dataSource != DataSource.XDRIP) return
        val end = SensorLife.endMillis(settings.xdripSensorStartMillis, settings.xdripSensorLifetimeHours, settings.xdripSensorEndMillis) ?: return
        val stage = ReminderPolicy.sensorStage(end - nowMillis) ?: return
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val key = "$end:$stage"
        if (prefs.getString("sensor", null) == key) return
        show(context, Kind.SENSOR_END, "Sensor niedługo się skończy",
            "Zostało: ${SensorLife.label(end - nowMillis)}. Koniec: ${Instant.ofEpochMilli(end).atZone(zone).format(endTime)}.")
        prefs.edit().putString("sensor", key).apply()
    }
}
