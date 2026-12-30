package com.mohgwatch.phone.data.backup

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.mohgwatch.phone.MainActivity
import com.mohgwatch.phone.R
import com.mohgwatch.phone.data.SettingsStore
import com.mohgwatch.phone.data.history.HistoryCsv
import com.mohgwatch.phone.util.trStr
import java.time.Instant
import java.time.format.DateTimeFormatter

/** Silent on its own channel: it must never sound like, or be mistaken for, a glucose alarm. */
object DataBackupReminder {
    private const val CHANNEL_ID = "mohgwatch_data_backup"
    const val NOTIFICATION_ID = 1101
    private val date = DateTimeFormatter.ofPattern("dd.MM.yyyy")

    suspend fun show(context: Context, state: DataBackupState) {
        val lang = SettingsStore(context).getSettings().language
        val title = trStr(lang, "Wyeksportuj dane MohgWatch", "Export your MohgWatch data")
        val last = state.lastSuccessAt.takeIf { it > 0L }?.let { Instant.ofEpochMilli(it).atZone(HistoryCsv.POLAND).format(date) }
        val text = when {
            state.uri != null && state.lastError != null -> trStr(lang,
                "Automatyczny eksport się nie udaje. Dotknij, aby sprawdzić przyczynę.",
                "The automatic export keeps failing. Tap to see why.")
            last == null -> trStr(lang, "Dane nie były jeszcze eksportowane. Dotknij, aby wybrać miejsce, np. Dysk Google.",
                "Your data has not been exported yet. Tap to choose a place, e.g. Google Drive.")
            else -> trStr(lang, "Ostatni eksport: $last. Dotknij, aby zrobić nowy.", "Last export: $last. Tap to make a new one.")
        }
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL_ID,
            trStr(lang, "Przypomnienia o eksporcie danych", "Data export reminders"), NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(context, NOTIFICATION_ID,
            Intent(context, MainActivity::class.java).putExtra(MainActivity.EXTRA_OPEN_EXPORT, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        manager.notify(NOTIFICATION_ID, NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_glucose)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .build())
    }

    fun cancel(context: Context) = context.getSystemService(NotificationManager::class.java).cancel(NOTIFICATION_ID)
}
