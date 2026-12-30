package com.mohgwatch.phone.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.mohgwatch.core.model.UserSettings
import com.mohgwatch.phone.data.SettingsStore
import com.mohgwatch.phone.data.history.HistoryCsv
import com.mohgwatch.phone.data.history.HistoryDatabase
import com.mohgwatch.phone.data.history.HistoryRecorder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class CsvKind { GLUCOSE, INJECTIONS }

/** Retention of the local history (Profil). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HistoryRetentionCard(settings: UserSettings?) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settingsStore = remember { SettingsStore(context) }
    SettingsCard(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Historia i wstrzyknięcia", style = MaterialTheme.typography.titleMedium)
        Text(
            "Odczyty glukozy i dziennik wstrzyknięć są zapisywane na telefonie, w jego kopii zapasowej Google i w pliku automatycznego eksportu, jeśli go włączysz (Ustawienia → Eksport danych). Nie trafiają do eksportu ustawień.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text("Przechowuj odczyty glukozy", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            UserSettings.HISTORY_RETENTION_DAYS.forEach { days ->
                FilterChip(
                    selected = settings?.historyRetentionDays == days,
                    enabled = settings != null,
                    onClick = {
                        scope.launch { settingsStore.update { it.copy(historyRetentionDays = days) } }
                    },
                    label = { Text(retentionLabel(days)) }
                )
            }
        }
        Text(
            "Starsze odczyty są usuwane raz na dobę. Wstrzyknięcia nie są usuwane automatycznie.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/** CSV export of the local history (Eksport danych); files are written only where the user picks. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CsvExportCard() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var rangeDays by rememberSaveable { mutableStateOf<Int?>(30) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }

    val failed = "Nie udało się zapisać pliku CSV. Spróbuj ponownie."
    val readingsLabel = "odczytów"
    val injectionsLabel = "wstrzyknięć"
    val saved = "Zapisano"

    fun export(kind: CsvKind, uri: Uri?) {
        if (uri == null) { busy = false; return }
        scope.launch {
            try {
                val since = rangeDays?.let { System.currentTimeMillis() - it * HistoryRecorder.DAY_MS } ?: 0L
                val count = withContext(Dispatchers.IO) {
                    val dao = HistoryDatabase.get(context).dao()
                    val output = context.contentResolver.openOutputStream(uri) ?: error("Cannot open CSV target")
                    output.bufferedWriter(Charsets.UTF_8).use { writer ->
                        when (kind) {
                            CsvKind.GLUCOSE -> dao.readingsSince(since).also { HistoryCsv.writeGlucose(writer, it) }.size
                            CsvKind.INJECTIONS -> dao.injectionsSince(since).also { HistoryCsv.writeInjections(writer, it) }.size
                        }
                    }
                }
                status = "$saved: $count ${if (kind == CsvKind.GLUCOSE) readingsLabel else injectionsLabel}."
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                status = failed
            } finally {
                busy = false
            }
        }
    }

    val glucoseLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) {
        export(CsvKind.GLUCOSE, it)
    }
    val injectionsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) {
        export(CsvKind.INJECTIONS, it)
    }

    SettingsCard(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Eksport CSV (Excel)", style = MaterialTheme.typography.titleMedium)
        Text(
            "Pliki z odczytami glukozy i dziennikiem wstrzyknięć do otwarcia w Excelu.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(7, 30, 90, null).forEach { days ->
                FilterChip(
                    selected = rangeDays == days,
                    onClick = { rangeDays = days },
                    label = { Text(days?.let { "$it dni" } ?: "Wszystko") }
                )
            }
        }
        val now = System.currentTimeMillis()
        OutlinedButton(
            enabled = !busy,
            onClick = {
                busy = true
                status = null
                runCatching { glucoseLauncher.launch(HistoryCsv.fileName("glukoza", now)) }.onFailure { busy = false; status = failed }
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Eksportuj historię glukozy") }
        OutlinedButton(
            enabled = !busy,
            onClick = {
                busy = true
                status = null
                runCatching { injectionsLauncher.launch(HistoryCsv.fileName("wstrzykniecia", now)) }.onFailure { busy = false; status = failed }
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Eksportuj wstrzyknięcia") }
        status?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        }
    }
}

@Composable
private fun retentionLabel(days: Int): String = when (days) {
    365 -> "1 rok"
    730 -> "2 lata"
    else -> "$days dni"
}
