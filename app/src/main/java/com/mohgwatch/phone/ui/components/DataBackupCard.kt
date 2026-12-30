package com.mohgwatch.phone.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.mohgwatch.phone.data.backup.BackupFrequency
import com.mohgwatch.phone.data.backup.DataBackup
import com.mohgwatch.phone.data.backup.DataBackupReminder
import com.mohgwatch.phone.data.backup.DataBackupState
import com.mohgwatch.phone.data.backup.DataBackupStore
import com.mohgwatch.phone.data.history.HistoryCsv
import com.mohgwatch.phone.util.tr
import java.time.Instant
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val DRIVE_AUTHORITY = "com.google.android.apps.docs.storage"
private val exportTime = DateTimeFormatter.ofPattern("dd.MM.yyyy, HH:mm")

/** Automatic export of all data to one file picked by the user, with reminders (Eksport danych). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DataBackupCard() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by remember { DataBackupStore.observe(context) }.collectAsState(initial = DataBackupStore.read(context))
    val running by DataBackup.running.collectAsState()
    var pickError by remember { mutableStateOf<String?>(null) }
    val pickFailed = tr("Nie udało się użyć tego miejsca. Wybierz inne, np. Dysk Google.",
        "This place cannot be used. Choose another one, e.g. Google Drive.")

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(DataBackup.MIME_TYPE)) { uri ->
        if (uri != null) scope.launch {
            val accepted = withContext(Dispatchers.IO) { runCatching { useTarget(context, uri) }.isSuccess }
            pickError = if (accepted) null else pickFailed
            if (accepted) DataBackup.start(context)
        }
    }
    fun pick() {
        pickError = null
        runCatching { picker.launch(DataBackup.FILE_NAME) }.onFailure { pickError = pickFailed }
    }

    SettingsCard(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(tr("Automatyczny eksport", "Automatic export"), style = MaterialTheme.typography.titleMedium)
        Text(
            tr("Wybierz raz miejsce pliku, np. Dysk Google. MohgWatch będzie sam nadpisywać go aktualnymi danymi: glukozą, wstrzyknięciami i ustawieniami. Bez hasła, imienia, nazwiska i daty urodzenia.",
                "Choose a file location once, e.g. Google Drive. MohgWatch then keeps overwriting it with current data: glucose, injections and settings. Without the password, name and birth date."),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (state.uri != null) Text(tr("Plik", "File") + ": ${state.label}", style = MaterialTheme.typography.bodyMedium)
        Text(statusText(state, running), style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        (pickError ?: errorText(state).takeIf { !running })?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
        Button(enabled = !running, onClick = { if (state.uri == null) pick() else DataBackup.start(context) }, modifier = Modifier.fillMaxWidth()) {
            Text(if (state.uri == null) tr("Wybierz miejsce i eksportuj", "Choose a place and export") else tr("Eksportuj teraz", "Export now"))
        }
        if (state.uri != null) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(enabled = !running, onClick = { pick() }) { Text(tr("Zmień miejsce", "Change place")) }
                TextButton(enabled = !running, onClick = {
                    release(context, state.uri)
                    DataBackupStore.clearTarget(context)
                }) { Text(tr("Odłącz plik", "Disconnect file")) }
            }
            Text(tr("Jak często", "How often"), style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BackupFrequency.entries.forEach { option ->
                    FilterChip(selected = state.frequency == option, onClick = { DataBackupStore.setFrequency(context, option) },
                        label = {
                            Text(when (option) {
                                BackupFrequency.DAILY -> tr("Codziennie", "Daily")
                                BackupFrequency.WEEKLY -> tr("Co tydzień", "Weekly")
                                BackupFrequency.MANUAL -> tr("Tylko ręcznie", "Only manually")
                            })
                        })
                }
            }
        }
        Text(tr("Przypomnij, gdy nie było eksportu przez", "Remind me when there was no export for"), style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(7, 14, 30, 0).forEach { days ->
                FilterChip(selected = state.reminderDays == days, onClick = {
                    DataBackupStore.setReminderDays(context, days)
                    if (days == 0) DataBackupReminder.cancel(context)
                }, label = { Text(if (days == 0) tr("Nie przypominaj", "Never") else tr("$days dni", "$days days")) })
            }
        }
    }
}

@Composable
private fun statusText(state: DataBackupState, running: Boolean): String = when {
    running -> tr("Eksportuję…", "Exporting…")
    state.lastSuccessAt > 0L -> tr("Ostatni udany eksport", "Last successful export") + ": " +
        Instant.ofEpochMilli(state.lastSuccessAt).atZone(HistoryCsv.POLAND).format(exportTime)
    else -> tr("Jeszcze nie eksportowano.", "Not exported yet.")
}

@Composable
private fun errorText(state: DataBackupState): String? = when (state.lastError) {
    null -> null
    DataBackup.NO_ACCESS -> tr("Nie udało się otworzyć pliku. Sprawdź internet, a jeśli to nie pomoże, wybierz „Zmień miejsce”.",
        "The file could not be opened. Check the internet connection; if that does not help, use \"Change place\".")
    DataBackup.INTERRUPTED -> tr("Ostatni eksport został przerwany. Plik może być niepełny, wyeksportuj ponownie.",
        "The last export was interrupted. The file may be incomplete, export again.")
    else -> tr("Ostatni eksport się nie udał. Plik może być niepełny, wyeksportuj ponownie.",
        "The last export failed. The file may be incomplete, export again.")
}

/** Throws when the place does not allow lasting access, because later exports would then fail. */
private fun useTarget(context: Context, uri: Uri) {
    context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
    val name = runCatching {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) it.getString(0) else null
        }
    }.getOrNull() ?: DataBackup.FILE_NAME
    val previous = DataBackupStore.read(context).uri
    DataBackupStore.setTarget(context, uri.toString(), if (uri.authority == DRIVE_AUTHORITY) "$name (Google Drive)" else name)
    if (previous != uri.toString()) release(context, previous)
}

private fun release(context: Context, uri: String?) {
    if (uri != null) runCatching {
        context.contentResolver.releasePersistableUriPermission(Uri.parse(uri), Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
    }
}
