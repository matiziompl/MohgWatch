package com.mohgwatch.phone.ui.components

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.mohgwatch.phone.data.SettingsStore
import com.mohgwatch.phone.data.backup.DataBackup
import com.mohgwatch.phone.data.backup.DataRestore
import com.mohgwatch.phone.data.backup.RestoredData
import com.mohgwatch.phone.data.history.HistoryDatabase
import com.mohgwatch.phone.service.SettingsImport
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Adds glucose and injections from an exported ZIP (Eksport danych); nothing changes before the confirmation. */
@Composable
fun DataRestoreCard() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    /** What the phone does not have yet. */
    var pending by remember { mutableStateOf<RestoredData?>(null) }
    var withSettings by remember { mutableStateOf(false) }

    fun work(failed: String, block: suspend () -> Unit) {
        busy = true
        scope.launch {
            try {
                block()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                status = failed
            } finally {
                busy = false
            }
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) work("Nie udało się odczytać pliku. Wybierz plik ZIP z automatycznego eksportu MohgWatch. Danych w telefonie nie zmieniono.") {
            status = "Sprawdzam plik…"
            withSettings = false
            pending = withContext(Dispatchers.IO) {
                val data = context.contentResolver.openInputStream(uri)?.use(DataRestore::read) ?: error("Cannot open the file")
                DataRestore.missing(HistoryDatabase.get(context), data)
            }
            status = null
        }
    }

    SettingsCard(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Przywracanie danych", style = MaterialTheme.typography.titleMedium)
        Text(
            "Wczytaj plik ZIP z automatycznego eksportu, np. na nowym telefonie. Dodawane są tylko brakujące odczyty i wstrzyknięcia, a obecne wpisy zostają bez zmian. Wrócą też wpisy usunięte po zrobieniu tego eksportu.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        OutlinedButton(
            enabled = !busy,
            onClick = {
                status = null
                runCatching { picker.launch(arrayOf(DataBackup.MIME_TYPE, "application/x-zip-compressed", "application/octet-stream")) }
                    .onFailure { status = "Nie znaleziono aplikacji do wybierania plików." }
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Wybierz plik do przywrócenia") }
        status?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        }
    }

    pending?.let { data ->
        val nothingNew = data.readings.isEmpty() && data.injections.isEmpty()
        AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text("Przywrócić dane?") },
            text = {
                Column {
                    Text(if (nothingNew) "Telefon ma już wszystkie odczyty i wstrzyknięcia z tego pliku."
                        else "Do dodania: odczyty glukozy ${data.readings.size}, wstrzyknięcia ${data.injections.size}.")
                    if (data.settingsDamaged) Text("Ustawień z tego pliku nie da się odczytać. Pozostaną obecne.", Modifier.padding(top = 8.dp))
                    if (data.settings != null) Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(top = 8.dp)
                            .toggleable(withSettings, role = Role.Checkbox) { withSettings = it },
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(checked = withSettings, onCheckedChange = null)
                        Text("Zastąp też ustawienia, w tym progi, alarmy i synchronizację", Modifier.padding(start = 8.dp))
                    }
                }
            },
            confirmButton = {
                TextButton(enabled = !nothingNew || withSettings, onClick = {
                    pending = null
                    work("Nie udało się przywrócić wszystkich danych. Spróbuj ponownie.") {
                        status = "Przywracam…"
                        // Settings first: the retention must already cover the old readings when they arrive.
                        val store = SettingsStore(context)
                        val imported = data.settings.takeIf { withSettings }
                        val currentDays = imported?.historyRetentionDays ?: store.getSettings().historyRetentionDays
                        val days = DataRestore.retentionFor(data.readings, currentDays, System.currentTimeMillis())
                        if (imported != null) SettingsImport.apply(context, imported.copy(historyRetentionDays = days))
                        else if (days != currentDays) withContext(Dispatchers.IO) { store.update { it.copy(historyRetentionDays = days) } }
                        val added = withContext(Dispatchers.IO) { DataRestore.write(HistoryDatabase.get(context), data) }
                        status = "Dodano odczyty: ${added.readings.size}, wstrzyknięcia: ${added.injections.size}." +
                            (if (imported != null) " Przywrócono ustawienia." else "") +
                            if (days != currentDays) " Odczyty będą teraz przechowywane przez ${retentionLabel(days)}, żeby nie usunąć przywróconych." else ""
                    }
                }) { Text("Przywróć") }
            },
            dismissButton = { TextButton(onClick = { pending = null }) { Text("Anuluj") } }
        )
    }
}
