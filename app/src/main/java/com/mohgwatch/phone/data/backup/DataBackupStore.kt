package com.mohgwatch.phone.data.backup

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/** Kept out of Google backup and of the settings export: access to the chosen file belongs to this phone only. */
object DataBackupStore {
    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences("mohgwatch_data_backup", Context.MODE_PRIVATE)

    private fun edit(context: Context, change: SharedPreferences.Editor.() -> Unit) {
        // commit(): the process may be frozen or killed right after a background export.
        prefs(context).edit().apply(change).commit()
    }

    fun read(context: Context): DataBackupState = prefs(context).let { p ->
        DataBackupState(
            uri = p.getString("uri", null),
            label = p.getString("label", null).orEmpty(),
            frequency = BackupFrequency.entries.firstOrNull { it.name == p.getString("frequency", null) } ?: BackupFrequency.DAILY,
            reminderDays = p.getInt("reminder_days", 7),
            lastSuccessAt = p.getLong("last_success_at", 0L),
            lastError = p.getString("last_error", null),
            baselineAt = p.getLong("baseline_at", 0L),
            lastReminderAt = p.getLong("last_reminder_at", 0L)
        )
    }

    fun observe(context: Context): Flow<DataBackupState> = callbackFlow {
        val p = prefs(context)
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> trySend(read(context)) }
        p.registerOnSharedPreferenceChangeListener(listener)
        trySend(read(context))
        awaitClose { p.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    fun setTarget(context: Context, uri: String, label: String) = edit(context) {
        putString("uri", uri); putString("label", label); remove("last_success_at"); remove("last_error")
    }

    fun clearTarget(context: Context) = edit(context) { remove("uri"); remove("label"); remove("last_error") }
    fun setFrequency(context: Context, frequency: BackupFrequency) = edit(context) { putString("frequency", frequency.name) }
    fun setReminderDays(context: Context, days: Int) = edit(context) { putInt("reminder_days", days) }

    fun ensureBaseline(context: Context, now: Long) {
        if (!prefs(context).contains("baseline_at")) edit(context) { putLong("baseline_at", now) }
    }

    fun recordReminder(context: Context, now: Long) = edit(context) { putLong("last_reminder_at", now) }

    /** Stays as the error when the process dies while the file is being written. */
    fun recordStart(context: Context) = edit(context) { putString("last_error", DataBackup.INTERRUPTED) }
    fun recordSuccess(context: Context, now: Long) = edit(context) { putLong("last_success_at", now); remove("last_error") }
    fun recordFailure(context: Context, reason: String) = edit(context) { putString("last_error", reason) }
}
