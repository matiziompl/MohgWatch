package com.mohgwatch.phone.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.mohgwatch.core.model.DataSource
import com.mohgwatch.core.model.SensorLife
import com.mohgwatch.core.model.UserSettings
import com.mohgwatch.phone.data.history.HistoryCsv
import com.mohgwatch.phone.ui.components.SettingsCard
import com.mohgwatch.phone.ui.theme.GlucoseHigh
import com.mohgwatch.phone.util.tr
import java.time.Instant
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.delay

private val sensorZone = HistoryCsv.POLAND
private val sensorDateTime = DateTimeFormatter.ofPattern("dd.MM.yyyy, HH:mm")
private const val HOUR_MS = 3_600_000L

@Composable
private fun isPolish() = tr("pl", "en") == "pl"

/** Status card, right of the reading: "Pozostało:" over e.g. "9 dni"; only for xDrip+ with a sensor start set. */
@Composable
internal fun SensorRemaining(settings: UserSettings, compact: Boolean, modifier: Modifier = Modifier) {
    if (settings.dataSource != DataSource.XDRIP || settings.xdripSensorStartMillis <= 0L) return
    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            delay(60_000L)
            value = System.currentTimeMillis()
        }
    }
    val remaining = SensorLife.remainingMillis(settings.xdripSensorStartMillis, settings.xdripSensorLifetimeHours, now) ?: return
    val polish = isPolish()
    val color = when {
        remaining <= 0L -> MaterialTheme.colorScheme.error
        remaining < 24 * HOUR_MS -> GlucoseHigh
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val textStyle = if (compact) MaterialTheme.typography.labelLarge else MaterialTheme.typography.titleMedium
    Column(modifier) {
        if (remaining <= 0L) {
            Text(tr("Sensor", "Sensor"), style = MaterialTheme.typography.labelMedium, color = color)
            Text(tr("wygasł", "expired"), style = textStyle, color = color)
        } else {
            Text(tr("Pozostało:", "Remaining:"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(SensorLife.label(remaining, polish), style = textStyle, color = color)
        }
    }
}

/** Settings → Profile, xDrip+ only: manual sensor start and lifetime (xDrip+ does not report them). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun XDripSensorCard(settings: UserSettings, save: ((UserSettings) -> UserSettings) -> Unit) {
    var picking by remember { mutableStateOf<String?>(null) }
    val polish = isPolish()
    val start = settings.xdripSensorStartMillis.takeIf { it > 0L }
    val local = Instant.ofEpochMilli(start ?: System.currentTimeMillis()).atZone(sensorZone)

    SettingsCard(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(tr("Sensor (xDrip+)", "Sensor (xDrip+)"), style = MaterialTheme.typography.titleMedium)
        Text(tr("xDrip+ nie podaje daty założenia sensora. Wpisz ją, a ekran Status pokaże, ile zostało do końca jego działania.",
            "xDrip+ does not report when the sensor was started. Enter it and the Status screen shows how much time is left."),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(tr("Data założenia", "Started"), style = MaterialTheme.typography.bodyLarge)
                Text(start?.let { Instant.ofEpochMilli(it).atZone(sensorZone).format(sensorDateTime) } ?: tr("Nie ustawiono", "Not set"),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = { picking = "time" }) { Icon(Icons.Filled.Schedule, tr("Wybierz godzinę", "Pick time")) }
            IconButton(onClick = { picking = "date" }) { Icon(Icons.Filled.Event, tr("Wybierz datę", "Pick date")) }
        }
        FilledTonalButton(onClick = { save { it.copy(xdripSensorStartMillis = System.currentTimeMillis()) } },
            modifier = Modifier.fillMaxWidth()) { Text(tr("Nowy sensor założony teraz", "New sensor started now")) }
        TapField(SensorLife.durationLabel(settings.xdripSensorLifetimeHours, polish), tr("Czas działania sensora", "Sensor lifetime"),
            null) { picking = "lifetime" }
    }

    when (picking) {
        "date" -> {
            val today = LocalDate.now(sensorZone)
            val state = rememberDatePickerState(initialSelectedDateMillis = pickerMillis(local.toLocalDate()), selectableDates = pastDates(today))
            DatePickerDialog(
                onDismissRequest = { picking = null },
                confirmButton = {
                    TextButton(onClick = {
                        picking = null
                        state.selectedDateMillis?.let { millis ->
                            val time = ZonedDateTime.of(pickerDate(millis), local.toLocalTime(), sensorZone).toInstant().toEpochMilli()
                            save { it.copy(xdripSensorStartMillis = minOf(time, System.currentTimeMillis())) }
                        }
                    }) { Text("OK") }
                },
                dismissButton = { TextButton(onClick = { picking = null }) { Text(tr("Anuluj", "Cancel")) } }
            ) { DatePicker(state) }
        }
        "time" -> TimePickDialog(local.hour, local.minute, onDismiss = { picking = null }) { hour, minute ->
            picking = null
            val time = local.withHour(hour).withMinute(minute).withSecond(0).withNano(0).toInstant().toEpochMilli()
            save { it.copy(xdripSensorStartMillis = minOf(time, System.currentTimeMillis())) }
        }
        "lifetime" -> {
            val days = (30 downTo 0).map { it.toString() }
            val hours = (23 downTo 0).map { it.toString() }
            val total = settings.xdripSensorLifetimeHours
            WheelDialog(tr("Czas działania sensora", "Sensor lifetime"), listOf(
                WheelSpec(days, 30 - total / 24, tr("dni", "d")),
                WheelSpec(hours, 23 - total % 24, tr("godz.", "h"))
            ), onDismiss = { picking = null }) { picked ->
                picking = null
                val chosen = days[picked[0]].toInt() * 24 + hours[picked[1]].toInt()
                save { it.copy(xdripSensorLifetimeHours = chosen.coerceIn(1, SensorLife.MAX_LIFETIME_HOURS)) }
            }
        }
    }
}
