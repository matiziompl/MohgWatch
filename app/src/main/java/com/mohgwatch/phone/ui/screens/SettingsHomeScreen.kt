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
import com.mohgwatch.phone.util.tr
import kotlinx.coroutines.launch

/** Loads settings once and saves changes on top of the latest stored value. */
@Composable
private fun rememberSettingsEditor(): Pair<UserSettings?, ((UserSettings) -> UserSettings) -> Unit> {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = remember { SettingsStore(context) }
    val loaded by store.settingsFlow.collectAsState(initial = null)
    return loaded to { change -> scope.launch { store.saveSettings(change(store.getSettings())) } }
}

/** Appearance → Home tab: the tab itself and its chart. */
@Composable
fun SettingsHomeScreen(onBack: () -> Unit) {
    val (loaded, save) = rememberSettingsEditor()
    val settings = loaded ?: UserSettings()
    val ready = loaded != null

    SettingsPage(title = tr("Karta Główna", "Home tab"), onBack = onBack) {
        SettingsCard {
            Toggle(tr("Zakładka Główna", "Home tab"),
                tr("Odczyt, wykres i dziennik wstrzyknięć; otwiera się po uruchomieniu aplikacji. Po wyłączeniu startuje Status, a dane zostają zapisane.",
                    "Reading, chart and injection log; opens when the app starts. When off, the app starts on Status and the data is kept."),
                settings.historyTabEnabled, ready) { value -> save { it.copy(historyTabEnabled = value) } }
        }
        SettingsCard(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(tr("Wykres", "Chart"), style = MaterialTheme.typography.titleMedium)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(tr("Domyślny zakres", "Default range"), style = MaterialTheme.typography.bodyLarge)
                Text(tr("Z tym zakresem otwiera się wykres; przyciski pod wykresem zmieniają go tylko do zamknięcia aplikacji.",
                    "The chart opens with this range; the buttons under the chart change it only until the app is closed."),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    UserSettings.HOME_CHART_RANGES.forEach { option ->
                        FilterChip(
                            selected = settings.homeChartRange == option,
                            enabled = ready,
                            onClick = { save { it.copy(homeChartRange = option) } },
                            label = { Text(if (option == 0) tr("Doba", "Day") else "$option h", Modifier.fillMaxWidth(),
                                textAlign = TextAlign.Center, maxLines = 1) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
            Toggle(tr("Odczyt po przytrzymaniu", "Reading on hold"),
                tr("Przytrzymaj wykres i przesuwaj palcem: pionowa kreska pokaże wartość i godzinę najbliższego pomiaru.",
                    "Hold the chart and drag: a vertical line shows the value and time of the nearest reading."),
                settings.chartScrubEnabled, ready) { value -> save { it.copy(chartScrubEnabled = value) } }
            InjectionLinesField(settings.chartInjectionLines, ready) { mode -> save { it.copy(chartInjectionLines = mode) } }
            Toggle(tr("Godzina wstrzyknięcia zawsze widoczna", "Injection time always visible"),
                tr("Godzina nad liczbą jednostek. Wyłączone: tylko podczas przytrzymania wykresu.",
                    "The time above the dose. Off: only while the chart is held."),
                settings.chartInjectionTimeAlways, ready) { value -> save { it.copy(chartInjectionTimeAlways = value) } }
        }
        SettingsCard(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(tr("Linie pomocnicze", "Guide lines"), style = MaterialTheme.typography.titleMedium)
            Text(tr("Cienkie poziome linie z wartością po lewej: od wartości bazowej w górę co podany odstęp, np. 100, 150, 200…",
                "Thin horizontal lines labelled on the left: from the base value up by the given step, e.g. 100, 150, 200…"),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (ready) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    MgDlField(tr("Wartość bazowa", "Base value"), settings.chartGridBaseMgDl, UserSettings.CHART_GRID_BASE_RANGE,
                        Modifier.weight(1f)) { value -> save { it.copy(chartGridBaseMgDl = value) } }
                    MgDlField(tr("Odstęp", "Step"), settings.chartGridStepMgDl, UserSettings.CHART_GRID_STEP_RANGE,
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

    SettingsPage(title = tr("Wstrzyknięcia", "Injections"), onBack = onBack) {
        SettingsCard(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(tr("Pokrętło czy klawiatura", "Wheel or keyboard"), style = MaterialTheme.typography.titleMedium)
            Text(tr("Pokrętło: dotknięcie pola otwiera przewijaną listę (wyżej większe, niżej mniejsze), a dotknięcie środkowej wartości ją zapisuje. Klawiatura: wpisywanie liczby.",
                "Wheel: tapping the field opens a scrolling list (larger above, smaller below); tapping the middle value saves it. Keyboard: type the number."),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            WheelChoice(tr("Wybór mnożnika (co 0,1)", "Multiplier input (0.1 steps)"), settings.multiplierWheel, ready) { wheel ->
                save { it.copy(multiplierWheel = wheel) }
            }
            WheelChoice(tr("Wybór insuliny (co krok pena)", "Insulin input (pen steps)"), settings.insulinWheel, ready) { wheel ->
                save { it.copy(insulinWheel = wheel) }
            }
        }
        SettingsCard(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(tr("Krok pena", "Pen step"), style = MaterialTheme.typography.titleMedium)
            Text(
                tr("Co tyle jednostek przesuwa się pokrętło insuliny. Do tego kroku zaokrąglana jest też podpowiedź bolusa (węglowodany / 10 × mnożnik), którą trzeba zaakceptować przyciskiem „Użyj”.",
                    "The insulin wheel moves by this many units. The bolus hint (carbs / 10 × multiplier) is rounded to it too and must be accepted with “Use”."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                UserSettings.BOLUS_SUGGESTION_STEPS.forEach { step ->
                    FilterChip(
                        selected = settings.bolusSuggestionStep == step,
                        enabled = ready,
                        onClick = { save { it.copy(bolusSuggestionStep = step) } },
                        label = { Text("${HistoryCsv.decimal(step, 1)} ${tr("j", "u")}") },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
        SettingsCard(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(tr("Kolejka wstrzyknięć", "Injection cycle"), style = MaterialTheme.typography.titleMedium)
            Text(tr("Nowe wstrzyknięcie samo wybiera następny posiłek po ostatnio zapisanym. Przekąski nie zmieniają kolejki. Wybór można zmienić w oknie.",
                "A new injection picks the meal after the last saved one. Snacks do not move the cycle. You can change it in the form."),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Toggle(tr("Bazowa w kolejce", "Basal in the cycle"),
                if (settings.mealCycleIncludesNight) tr("Śniadanie → obiad → kolacja → bazowa.", "Breakfast → lunch → dinner → basal.")
                else tr("Śniadanie → obiad → kolacja.", "Breakfast → lunch → dinner."),
                settings.mealCycleIncludesNight, ready) { value -> save { it.copy(mealCycleIncludesNight = value) } }
        }
    }
}

@Composable
private fun WheelChoice(title: String, wheel: Boolean, enabled: Boolean, onSelect: (Boolean) -> Unit) {
    Text(title, style = MaterialTheme.typography.bodyLarge)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(true to tr("Pokrętło", "Wheel"), false to tr("Klawiatura", "Keyboard")).forEach { (option, label) ->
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
        ChartOverlayMode.NEVER -> tr("Nigdy", "Never")
        ChartOverlayMode.ON_HOLD -> tr("Po przytrzymaniu", "While held")
        ChartOverlayMode.ALWAYS -> tr("Zawsze", "Always")
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { if (enabled) expanded = it }) {
            OutlinedTextField(
                value = label(mode),
                onValueChange = {},
                readOnly = true,
                enabled = enabled,
                label = { Text(tr("Linie wstrzyknięć", "Injection lines")) },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
                modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth()
            )
            ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                ChartOverlayMode.entries.forEach { option ->
                    DropdownMenuItem(text = { Text(label(option)) }, onClick = { onSelect(option); expanded = false })
                }
            }
        }
        Text(tr("Cienka pionowa linia pod dawką, w miejscu wstrzyknięcia.", "A thin vertical line under the dose, at the injection time."),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Whole mg/dL; saved only while the number is inside [range], otherwise the field shows the allowed range. */
@Composable
private fun MgDlField(label: String, value: Int, range: IntRange, modifier: Modifier, onSave: (Int) -> Unit) {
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
