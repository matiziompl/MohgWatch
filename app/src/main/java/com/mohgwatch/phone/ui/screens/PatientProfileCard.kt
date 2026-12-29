package com.mohgwatch.phone.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cake
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.mohgwatch.core.model.UserSettings
import com.mohgwatch.phone.data.PatientProfile
import com.mohgwatch.phone.data.SettingsStore
import com.mohgwatch.phone.ui.components.SettingsCard
import com.mohgwatch.phone.util.tr
import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Name and birth date for the PDF report header; kept on the phone only. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PatientProfileCard(settings: UserSettings, save: ((UserSettings) -> UserSettings) -> Unit) {
    var name by rememberSaveable { mutableStateOf(settings.patientName) }
    var picking by remember { mutableStateOf(false) }
    // Typing is saved after a short pause, not on every key press.
    LaunchedEffect(name) {
        if (name == settings.patientName) return@LaunchedEffect
        delay(600)
        save { it.copy(patientName = name) }
    }
    // Leaving the screen within the pause cancels the screen's scope, so the last edit is written here.
    val context = LocalContext.current
    val latestName by rememberUpdatedState(name)
    val savedName by rememberUpdatedState(settings.patientName)
    DisposableEffect(Unit) {
        onDispose {
            if (latestName != savedName) {
                val store = SettingsStore(context.applicationContext)
                CoroutineScope(Dispatchers.IO).launch { store.saveSettings(store.getSettings().copy(patientName = latestName)) }
            }
        }
    }

    SettingsCard(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(tr("Dane pacjenta", "Patient details"), style = MaterialTheme.typography.titleMedium)
        Text(
            tr("Pojawiają się tylko w nagłówku raportu PDF (Ustawienia → Eksport danych). Nie są wysyłane na zegarek.",
                "Shown only in the PDF report header (Settings → Data export). They are not sent to the watch."),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        OutlinedTextField(
            value = name,
            onValueChange = { name = it.replace('\n', ' ').take(UserSettings.PATIENT_NAME_MAX_LENGTH) },
            label = { Text(tr("Imię i nazwisko", "Full name")) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
            modifier = Modifier.fillMaxWidth()
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = { picking = true }, modifier = Modifier.weight(1f)) {
                Icon(Icons.Filled.Cake, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(PatientProfile.formatBirthDate(settings.patientBirthDate).ifEmpty { tr("Ustaw datę urodzenia", "Set birth date") }
                    .let { if (settings.patientBirthDate.isEmpty()) it else tr("Data urodzenia: $it", "Birth date: $it") })
            }
            if (settings.patientBirthDate.isNotEmpty()) {
                TextButton(onClick = { save { it.copy(patientBirthDate = "") } }) { Text(tr("Usuń", "Remove")) }
            }
        }
    }

    if (picking) {
        val today = LocalDate.now()
        val todayUtc = today.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val initial = PatientProfile.birthDate(settings.patientBirthDate) ?: today.minusYears(20)
        val state = rememberDatePickerState(
            initialSelectedDateMillis = initial.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            yearRange = 1900..today.year,
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis <= todayUtc
            }
        )
        DatePickerDialog(
            onDismissRequest = { picking = false },
            confirmButton = {
                TextButton(enabled = state.selectedDateMillis != null, onClick = {
                    state.selectedDateMillis?.let { millis ->
                        val date = LocalDate.ofEpochDay(Math.floorDiv(millis, 86_400_000L))
                        save { it.copy(patientBirthDate = date.toString()) }
                    }
                    picking = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { picking = false }) { Text(tr("Anuluj", "Cancel")) } }
        ) { DatePicker(state = state) }
    }
}
