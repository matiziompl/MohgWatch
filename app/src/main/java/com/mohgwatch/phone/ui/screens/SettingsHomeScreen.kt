package com.mohgwatch.phone.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.mohgwatch.core.model.ChartOverlayMode
import com.mohgwatch.core.model.UserSettings
import com.mohgwatch.phone.data.SettingsStore
import com.mohgwatch.phone.data.history.HistoryCsv
import com.mohgwatch.phone.ui.components.SettingsCard
import com.mohgwatch.phone.ui.components.SettingsPage
import kotlinx.coroutines.launch

/** Loads settings once and saves changes on top of the latest stored value. */
@Composable
private fun rememberSettingsEditor(): Pair<UserSettings?, ((UserSettings) -> UserSettings) -> Unit> {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = remember { SettingsStore(context) }
    val loaded by store.settingsFlow.collectAsState(initial = null)
    return loaded to { change -> scope.launch { store.update(change) } }
}

/** Appearance → Home tab: the tab itself and its chart. */
@Composable
fun SettingsHomeScreen(onBack: () -> Unit) {
    val (loaded, save) = rememberSettingsEditor()
    val settings = loaded ?: UserSettings()
    val ready = loaded != null

    SettingsPage(title = "Karta Główna", onBack = onBack) {
        SettingsCard {
            Toggle("Zakładka Główna",
                "Odczyt, wykres i dziennik wstrzyknięć; otwiera się po uruchomieniu aplikacji. Po wyłączeniu startuje Status, a dane zostają zapisane.",
                settings.historyTabEnabled, ready) { value -> save { it.copy(historyTabEnabled = value) } }
        }
        SettingsCard(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text("Wykres", style = MaterialTheme.typography.titleMedium)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Domyślny zakres", style = MaterialTheme.typography.bodyLarge)
                Text("Z tym zakresem otwiera się wykres; lista pod wykresem zmienia go tylko do zamknięcia aplikacji.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    UserSettings.HOME_CHART_RANGES.forEach { option ->
                        FilterChip(
                            selected = settings.homeChartRange == option,
                            enabled = ready,
                            onClick = { save { it.copy(homeChartRange = option) } },
                            label = { Text(rangeLabel(option), Modifier.fillMaxWidth(),
                                textAlign = TextAlign.Center, maxLines = 1) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
            Toggle("Odczyt po przytrzymaniu",
                "Przytrzymaj wykres i przesuwaj palcem: pionowa kreska pokaże wartość i godzinę najbliższego pomiaru.",
                settings.chartScrubEnabled, ready) { value -> save { it.copy(chartScrubEnabled = value) } }
            InjectionLinesField(settings.chartInjectionLines, ready) { mode -> save { it.copy(chartInjectionLines = mode) } }
            Toggle("Godzina wstrzyknięcia zawsze widoczna",
                "Godzina nad liczbą jednostek. Wyłączone: tylko podczas przytrzymania wykresu.",
                settings.chartInjectionTimeAlways, ready) { value -> save { it.copy(chartInjectionTimeAlways = value) } }
        }
        SettingsCard(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Zielony zakres", style = MaterialTheme.typography.titleMedium)
            Text("Zielone tło wykresu. Z tego zakresu liczone jest też podsumowanie dnia. Progi alarmów są osobno w Ustawienia → Glukoza i progi.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (ready) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    MgDlField("Od", settings.chartTargetLowMgDl, UserSettings.CHART_TARGET_LOW_RANGE,
                        Modifier.weight(1f)) { value -> save { it.copy(chartTargetLowMgDl = value) } }
                    MgDlField("Do", settings.chartTargetHighMgDl, UserSettings.CHART_TARGET_HIGH_RANGE,
                        Modifier.weight(1f)) { value -> save { it.copy(chartTargetHighMgDl = value) } }
                }
            }
        }
        SettingsCard(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Podsumowanie dnia", style = MaterialTheme.typography.titleMedium)
            Text("Czas w zielonym zakresie, średnia i liczba spadków poniżej zakresu trwających co najmniej 15 min.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Toggle("Na karcie Główna", "W prawym górnym rogu, obok odczytu.",
                settings.daySummaryOnHome, ready) { value -> save { it.copy(daySummaryOnHome = value) } }
            Toggle("Na karcie Status", "Osobny kafelek pod odczytem.",
                settings.daySummaryOnStatus, ready) { value -> save { it.copy(daySummaryOnStatus = value) } }
        }
        SettingsCard(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Linie pomocnicze", style = MaterialTheme.typography.titleMedium)
            Text("Cienkie poziome linie z wartością po lewej: od wartości bazowej w górę co podany odstęp, np. 100, 150, 200…",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (ready) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    MgDlField("Wartość bazowa", settings.chartGridBaseMgDl, UserSettings.CHART_GRID_BASE_RANGE,
                        Modifier.weight(1f)) { value -> save { it.copy(chartGridBaseMgDl = value) } }
                    MgDlField("Odstęp", settings.chartGridStepMgDl, UserSettings.CHART_GRID_STEP_RANGE,
                        Modifier.weight(1f)) { value -> save { it.copy(chartGridStepMgDl = value) } }
                }
            }
        }
    }
}

/** Settings → Injections: how the injection form is filled in. */
@Composable
fun SettingsInjectionsScreen(onBack: () -> Unit) {
    val (loaded, save) = rememberSettingsEditor()
    val settings = loaded ?: UserSettings()
    val ready = loaded != null

    SettingsPage(title = "Wstrzyknięcia", onBack = onBack) {
        SettingsCard(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Pokrętło czy klawiatura", style = MaterialTheme.typography.titleMedium)
            Text("Pokrętło: dotknięcie pola otwiera przewijaną listę (wyżej większe, niżej mniejsze), a dotknięcie środkowej wartości ją zapisuje. Klawiatura: wpisywanie liczby.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            WheelChoice("Wybór mnożnika (co 0,1)", settings.multiplierWheel, ready) { wheel ->
                save { it.copy(multiplierWheel = wheel) }
            }
            WheelChoice("Wybór insuliny (co krok pena)", settings.insulinWheel, ready) { wheel ->
                save { it.copy(insulinWheel = wheel) }
            }
        }
        SettingsCard(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Krok pena", style = MaterialTheme.typography.titleMedium)
            Text(
                "Co tyle jednostek przesuwa się pokrętło insuliny. Do tego kroku zaokrąglana jest też podpowiedź bolusa (węglowodany / 10 × mnożnik), którą trzeba zaakceptować przyciskiem „Użyj”.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                UserSettings.BOLUS_SUGGESTION_STEPS.forEach { step ->
                    FilterChip(
                        selected = settings.bolusSuggestionStep == step,
                        enabled = ready,
                        onClick = { save { it.copy(bolusSuggestionStep = step) } },
                        label = { Text("${HistoryCsv.decimal(step, 1)} j") },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
        SettingsCard(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Kolejka wstrzyknięć", style = MaterialTheme.typography.titleMedium)
            Text("Nowe wstrzyknięcie samo wybiera następny posiłek po ostatnio zapisanym. Przekąski nie zmieniają kolejki. Wybór można zmienić w oknie.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Toggle("Bazowa w kolejce",
                if (settings.mealCycleIncludesNight) "Śniadanie → obiad → kolacja → bazowa."
                else "Śniadanie → obiad → kolacja.",
                settings.mealCycleIncludesNight, ready) { value -> save { it.copy(mealCycleIncludesNight = value) } }
        }
    }
}

@Composable
private fun WheelChoice(title: String, wheel: Boolean, enabled: Boolean, onSelect: (Boolean) -> Unit) {
    Text(title, style = MaterialTheme.typography.bodyLarge)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(true to "Pokrętło", false to "Klawiatura").forEach { (option, label) ->
            FilterChip(
                selected = wheel == option,
                enabled = enabled,
                onClick = { onSelect(option) },
                label = { Text(label) },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun InjectionLinesField(mode: ChartOverlayMode, enabled: Boolean, onSelect: (ChartOverlayMode) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    @Composable fun label(option: ChartOverlayMode) = when (option) {
        ChartOverlayMode.NEVER -> "Nigdy"
        ChartOverlayMode.ON_HOLD -> "Po przytrzymaniu"
        ChartOverlayMode.ALWAYS -> "Zawsze"
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { if (enabled) expanded = it }) {
            OutlinedTextField(
                value = label(mode),
                onValueChange = {},
                readOnly = true,
                enabled = enabled,
                label = { Text("Linie wstrzyknięć") },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
                modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth()
            )
            ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                ChartOverlayMode.entries.forEach { option ->
                    DropdownMenuItem(text = { Text(label(option)) }, onClick = { onSelect(option); expanded = false })
                }
            }
        }
        Text("Cienka pionowa linia pod dawką, w miejscu wstrzyknięcia.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Whole mg/dL; saved only while the number is inside [range], otherwise the field shows the allowed range. */
@Composable
internal fun MgDlField(label: String, value: Int, range: IntRange, modifier: Modifier, onSave: (Int) -> Unit) {
    var text by remember { mutableStateOf(value.toString()) }
    val number = text.toIntOrNull()
    val valid = number != null && number in range
    OutlinedTextField(
        value = text,
        onValueChange = { raw ->
            text = raw.filter(Char::isDigit).take(3)
            text.toIntOrNull()?.takeIf { it in range }?.let(onSave)
        },
        label = { Text(label) },
        suffix = { Text("mg/dL") },
        isError = !valid,
        supportingText = { Text("${range.first}–${range.last}") },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        singleLine = true,
        modifier = modifier
    )
}
