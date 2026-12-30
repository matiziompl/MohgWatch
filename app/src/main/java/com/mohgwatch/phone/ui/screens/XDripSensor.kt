package com.mohgwatch.phone.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.mohgwatch.core.model.DataSource
import com.mohgwatch.core.model.SensorLife
import com.mohgwatch.core.model.UserSettings
import com.mohgwatch.core.model.withSensorEnd
import com.mohgwatch.core.model.withSensorStart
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

/** Status card, right of the reading: "Pozostało:" over e.g. "9 dni"; only for xDrip+ with a sensor start or end set. */
@Composable
internal fun SensorRemaining(settings: UserSettings, compact: Boolean, modifier: Modifier = Modifier) {
    if (settings.dataSource != DataSource.XDRIP) return
    val now by produceState(System.currentTimeMillis()) {
        while (true) {
            delay(60_000L)
            value = System.currentTimeMillis()
        }
    }
    val remaining = SensorLife.remainingMillis(settings.xdripSensorStartMillis, settings.xdripSensorLifetimeHours, now,
        settings.xdripSensorEndMillis) ?: return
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
            Text(if (settings.xdripSensorEndMillis > 0L) tr("zakończony", "ended") else tr("wygasł", "expired"), style = textStyle, color = color)
        } else {
            Text(tr("Pozostało:", "Remaining:"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(SensorLife.label(remaining, polish), style = textStyle, color = color)
        }
    }
}

/** Settings → Profile, xDrip+ only: manual sensor start, lifetime and end (xDrip+ does not report them). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun XDripSensorCard(settings: UserSettings, save: ((UserSettings) -> UserSettings) -> Unit) {
    var picking by remember { mutableStateOf<String?>(null) }
    var endRejected by remember { mutableStateOf(false) }
    val polish = isPolish()
    val start = settings.xdripSensorStartMillis.takeIf { it > 0L }
    val local = Instant.ofEpochMilli(start ?: System.currentTimeMillis()).atZone(sensorZone)
    val manualEnd = settings.xdripSensorEndMillis > 0L
    val end = SensorLife.endMillis(settings.xdripSensorStartMillis, settings.xdripSensorLifetimeHours, settings.xdripSensorEndMillis)
    val endLocal = Instant.ofEpochMilli(end ?: System.currentTimeMillis()).atZone(sensorZone)
    fun saveStart(millis: Long) {
        endRejected = false
        save { it.withSensorStart(minOf(millis, System.currentTimeMillis())) }
    }
    fun saveEnd(millis: Long) {
        endRejected = settings.withSensorEnd(millis) == null
        if (!endRejected) save { it.withSensorEnd(millis) ?: it }
    }

    SettingsCard(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(tr("Sensor (xDrip+)", "Sensor (xDrip+)"), style = MaterialTheme.typography.titleMedium)
        Text(tr("xDrip+ nie podaje daty założenia sensora. Wpisz ją, a ekran Status pokaże, ile zostało do końca jego działania.",
            "xDrip+ does not report when the sensor was started. Enter it and the Status screen shows how much time is left."),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        SensorMoment(tr("Data założenia", "Started"), start?.let { local.format(sensorDateTime) } ?: tr("Nie ustawiono", "Not set"),
            onTime = { picking = "time" }, onDate = { picking = "date" })
        FilledTonalButton(onClick = { saveStart(System.currentTimeMillis()) },
            modifier = Modifier.fillMaxWidth()) { Text(tr("Nowy sensor założony teraz", "New sensor started now")) }
        TapField(SensorLife.durationLabel(settings.xdripSensorLifetimeHours, polish), tr("Czas działania sensora", "Sensor lifetime"),
            null) { picking = "lifetime" }
        HorizontalDivider()
        SensorMoment(tr("Data zakończenia", "Ends"),
            when {
                end == null -> tr("Nie ustawiono", "Not set")
                manualEnd -> endLocal.format(sensorDateTime) + tr(" (wpisana ręcznie)", " (entered manually)")
                else -> endLocal.format(sensorDateTime) + tr(" (z czasu działania)", " (from the lifetime)")
            },
            onTime = { picking = "endTime" }, onDate = { picking = "endDate" })
        if (endRejected) {
            Text(tr("Zakończenie musi być później niż założenie sensora. Nie zapisano zmiany.",
                "The end must be after the sensor start. The change was not saved."),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        }
        FilledTonalButton(onClick = { saveEnd(System.currentTimeMillis()) },
            modifier = Modifier.fillMaxWidth()) { Text(tr("Sensor zakończony teraz", "Sensor ended now")) }
        if (manualEnd) {
            TextButton(onClick = { saveEnd(0L) }, modifier = Modifier.fillMaxWidth()) {
                Text(tr("Usuń wpisaną datę zakończenia", "Remove the entered end date"))
            }
        }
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
                            saveStart(time)
                        }
                    }) { Text("OK") }
                },
                dismissButton = { TextButton(onClick = { picking = null }) { Text(tr("Anuluj", "Cancel")) } }
            ) { DatePicker(state) }
        }
        "time" -> TimePickDialog(local.hour, local.minute, onDismiss = { picking = null }) { hour, minute ->
            picking = null
            val time = local.withHour(hour).withMinute(minute).withSecond(0).withNano(0).toInstant().toEpochMilli()
            saveStart(time)
        }
        "endDate" -> {
            // A planned end may be in the future, so every day can be picked.
            val state = rememberDatePickerState(initialSelectedDateMillis = pickerMillis(endLocal.toLocalDate()))
            DatePickerDialog(
                onDismissRequest = { picking = null },
                confirmButton = {
                    TextButton(onClick = {
                        picking = null
                        state.selectedDateMillis?.let { millis ->
                            saveEnd(ZonedDateTime.of(pickerDate(millis), endLocal.toLocalTime(), sensorZone).toInstant().toEpochMilli())
                        }
                    }) { Text("OK") }
                },
                dismissButton = { TextButton(onClick = { picking = null }) { Text(tr("Anuluj", "Cancel")) } }
            ) { DatePicker(state) }
        }
        "endTime" -> TimePickDialog(endLocal.hour, endLocal.minute, onDismiss = { picking = null }) { hour, minute ->
            picking = null
            saveEnd(endLocal.withHour(hour).withMinute(minute).withSecond(0).withNano(0).toInstant().toEpochMilli())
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

/** One date with its time and date pickers. */
@Composable
private fun SensorMoment(label: String, value: String, onTime: () -> Unit, onDate: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        IconButton(onClick = onTime) { Icon(Icons.Filled.Schedule, "$label: " + tr("wybierz godzinę", "pick time")) }
        IconButton(onClick = onDate) { Icon(Icons.Filled.Event, "$label: " + tr("wybierz datę", "pick date")) }
    }
}
