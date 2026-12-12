package com.mohgwatch.phone.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.mohgwatch.core.model.UserSettings
import com.mohgwatch.phone.data.history.HistoryCsv
import com.mohgwatch.phone.data.history.HistoryDatabase
import com.mohgwatch.phone.data.history.Injection
import com.mohgwatch.phone.data.history.InjectionDraft
import com.mohgwatch.phone.ui.components.FullScreenDialog
import com.mohgwatch.phone.util.tr
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.launch

/** Full-screen log of one day's injections, newest at the top (e.g. dinner above breakfast). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InjectionJournalDialog(settings: UserSettings, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val dao = remember { HistoryDatabase.get(context).dao() }
    val zone = HistoryCsv.POLAND
    val today = LocalDate.now(zone)
    var day by rememberSaveable { mutableStateOf(today) }
    val (from, to) = dayBounds(day)
    // The DAO orders by time descending, so the latest entry of the day comes first.
    val injections by produceState(emptyList<Injection>(), from, to) {
        dao.injections(from, to - 1).collect { value = it }
    }
    var editing by remember { mutableStateOf<InjectionDraft?>(null) }
    var deleting by remember { mutableStateOf<Injection?>(null) }
    var pickingDay by remember { mutableStateOf(false) }

    FullScreenDialog(onDismiss) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, tr("Zamknij", "Close")) }
                Text(tr("Dziennik wstrzyknięć", "Injection log"), style = MaterialTheme.typography.titleLarge)
            }
            Surface(color = MaterialTheme.colorScheme.surface) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { day = day.minusDays(1) }) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, tr("Poprzedni dzień", "Previous day"))
                    }
                    TextButton(onClick = { pickingDay = true }, modifier = Modifier.weight(1f)) {
                        Text(formatDay(day), maxLines = 1)
                    }
                    IconButton(enabled = day < today, onClick = { day = day.plusDays(1) }) {
                        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, tr("Następny dzień", "Next day"))
                    }
                }
            }
            if (injections.isEmpty()) {
                Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                    Text(tr("Brak wstrzyknięć tego dnia.", "No injections on this day."),
                        style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else {
                LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(injections, key = { it.id }) { injection ->
                        InjectionRow(injection, onEdit = { editing = InjectionDraft.of(injection) }, onDelete = { deleting = injection })
                    }
                }
            }
        }
    }

    editing?.let { draft ->
        InjectionDialog(
            initial = draft,
            step = settings.bolusSuggestionStep,
            mealMultipliers = settings.mealMultipliers(),
            multiplierWheel = settings.multiplierWheel,
            insulinWheel = settings.insulinWheel,
            nightDose = settings.doseNight,
            onDismiss = { editing = null },
            onSave = { injection ->
                editing = null
                scope.launch { dao.updateInjection(injection) }
            }
        )
    }

    deleting?.let { injection ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(tr("Usunąć wstrzyknięcie?", "Delete injection?")) },
            text = { Text("${formatLocal(injection.timestamp, DateTimeFormatter.ofPattern("dd.MM HH:mm"))} · ${injectionSummary(injection)}") },
            confirmButton = {
                TextButton(onClick = {
                    deleting = null
                    scope.launch { dao.deleteInjection(injection) }
                }) { Text(tr("Usuń", "Delete"), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text(tr("Anuluj", "Cancel")) } }
        )
    }

    if (pickingDay) {
        val state = rememberDatePickerState(initialSelectedDateMillis = pickerMillis(day), selectableDates = pastDates(today))
        DatePickerDialog(
            onDismissRequest = { pickingDay = false },
            confirmButton = {
                TextButton(onClick = {
                    pickingDay = false
                    state.selectedDateMillis?.let { day = minOf(pickerDate(it), today) }
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { pickingDay = false }) { Text(tr("Anuluj", "Cancel")) } }
        ) { DatePicker(state) }
    }
}
