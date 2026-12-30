package com.mohgwatch.phone.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.mohgwatch.core.util.InjectionSiteHelper
import com.mohgwatch.phone.data.history.BolusSuggestion
import com.mohgwatch.phone.data.history.FieldError
import com.mohgwatch.phone.data.history.HistoryCsv
import com.mohgwatch.phone.data.history.Injection
import com.mohgwatch.phone.data.history.InjectionDraft
import com.mohgwatch.phone.data.history.InjectionField
import com.mohgwatch.phone.data.history.InjectionForm
import com.mohgwatch.phone.data.history.InjectionType
import com.mohgwatch.phone.data.history.MealType
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

private val zone = HistoryCsv.POLAND
private val fullDateTime = DateTimeFormatter.ofPattern("dd.MM.yyyy, HH:mm")

/** Material date pickers work on UTC midnights. */
internal fun pickerMillis(date: LocalDate): Long = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
internal fun pickerDate(millis: Long): LocalDate = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()

@OptIn(ExperimentalMaterial3Api::class)
internal fun pastDates(today: LocalDate) = object : SelectableDates {
    override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis <= pickerMillis(today)
    override fun isSelectableYear(year: Int) = year <= today.year
}

/** [DATE_THEN_TIME] is the field tap; the icons pick only the date or only the time. */
private enum class Picker { DATE, TIME, DATE_THEN_TIME, MULTIPLIER, INSULIN }

/** Per-meal multipliers from Settings → Doses ("Dzisiejsze dawki"); the snack has none. */
internal fun com.mohgwatch.core.model.UserSettings.mealMultipliers(): Map<MealType, String> = mapOf(
    MealType.BREAKFAST to DoseInputFormatter.editingText(doseBreakfast),
    MealType.LUNCH to DoseInputFormatter.editingText(doseLunch),
    MealType.DINNER to DoseInputFormatter.editingText(doseDinner)
).filterValues { it.isNotBlank() }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InjectionDialog(
    initial: InjectionDraft,
    step: Float,
    mealMultipliers: Map<MealType, String>,
    multiplierWheel: Boolean,
    insulinWheel: Boolean,
    /** Settings → Doses "Bazowa" (units), offered as the hint for a basal injection. */
    nightDose: String,
    onDismiss: () -> Unit,
    onSave: (Injection) -> Unit
) {
    var draft by remember { mutableStateOf(initial) }
    var errors by remember { mutableStateOf(emptyMap<InjectionField, FieldError>()) }
    var picker by remember { mutableStateOf<Picker?>(null) }
    val hint = InjectionForm.suggestion(draft, step)
    val hintTooLarge = InjectionForm.suggestionTooLarge(draft, step)
    val basalHint = InjectionForm.basalHint(draft, DoseInputFormatter.editingText(nightDose))

    fun update(field: InjectionField, change: (InjectionDraft) -> InjectionDraft) {
        draft = change(draft)
        errors = errors - field
    }

    com.mohgwatch.phone.ui.components.FullScreenDialog(onDismiss) {
        Column(Modifier.fillMaxSize().imePadding()) {
            Row(Modifier.padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, "Zamknij") }
                Text(
                    if (initial.id == 0L) "Nowe wstrzyknięcie" else "Edytuj wstrzyknięcie",
                    style = MaterialTheme.typography.titleLarge
                )
            }
            TabRow(selectedTabIndex = draft.type.ordinal) {
                InjectionType.entries.forEach { type ->
                    Tab(
                        selected = draft.type == type,
                        onClick = { draft = draft.copy(type = type); errors = emptyMap() },
                        text = { Text(typeLabel(type).uppercase()) }
                    )
                }
            }
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                InjectionForm.fields(draft.type).forEach { field ->
                    when (field) {
                        InjectionField.TIME -> DateTimeField(draft.timestamp, errors[field], onPick = { picker = it })
                        InjectionField.MEAL -> MealField(draft.meal) { meal ->
                            update(field) { InjectionForm.withMeal(it, meal, mealMultipliers) }
                            errors = errors - InjectionField.MULTIPLIER
                        }
                        InjectionField.CARBS -> NumberField(draft.carbs, "Węglowodany", "g", errors[field], field) {
                            text -> update(field) { it.copy(carbs = text) }
                        }
                        InjectionField.INSULIN -> {
                            InsulinField(draft.insulin, hint?.units ?: basalHint,
                            when {
                                hint != null -> hintExplanation(hint, step, "j")
                                basalHint != null && draft.insulin.isBlank() ->
                                    "Dawka bazowa z Ustawień → Dawki."
                                else -> null
                            },
                            hintTooLarge, errors[field],
                            onOpenWheel = if (insulinWheel) { { picker = Picker.INSULIN } } else null,
                            onAccept = { units -> update(field) { InjectionForm.accept(it, units) } },
                            onChange = { text -> update(field) { it.copy(insulin = text) } })
                            // Only a reminder for a new injection; it is not part of the log.
                            if (initial.id == 0L) SiteHint(basal = draft.type == InjectionType.NIGHT)
                        }
                        InjectionField.MULTIPLIER -> if (multiplierWheel) {
                            TapField(draft.multiplier, "Aktualny mnożnik",
                                errors[field]?.let { errorText(field, it) }) { picker = Picker.MULTIPLIER }
                        } else NumberField(draft.multiplier, "Aktualny mnożnik", null, errors[field], field) {
                            text -> update(field) { it.copy(multiplier = text) }
                        }
                        InjectionField.NOTE -> OutlinedTextField(
                            value = draft.note,
                            onValueChange = { text -> update(field) { it.copy(note = text) } },
                            label = { Text("Notatka") },
                            isError = errors[field] != null,
                            supportingText = errors[field]?.let { { Text(errorText(field, it)) } },
                            minLines = 3,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
                // Right under the last field, scrolling with the form, so the system bars can never cover it.
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                    TextButton(onClick = onDismiss) { Text("Anuluj") }
                    Button(onClick = {
                        val result = InjectionForm.validate(draft, System.currentTimeMillis())
                        errors = result.errors
                        result.injection?.let(onSave)
                    }) { Text("Zapisz") }
                }
            }
        }
    }

    when (picker) {
        Picker.DATE, Picker.DATE_THEN_TIME -> {
            val then = if (picker == Picker.DATE_THEN_TIME) Picker.TIME else null
            val today = LocalDate.now(zone)
            val local = Instant.ofEpochMilli(draft.timestamp).atZone(zone)
            val state = rememberDatePickerState(initialSelectedDateMillis = pickerMillis(local.toLocalDate()),
                selectableDates = pastDates(today))
            DatePickerDialog(
                onDismissRequest = { picker = null },
                confirmButton = {
                    TextButton(onClick = {
                        state.selectedDateMillis?.let { millis ->
                            val date = pickerDate(millis)
                            update(InjectionField.TIME) {
                                it.copy(timestamp = ZonedDateTime.of(date, local.toLocalTime(), zone).toInstant().toEpochMilli())
                            }
                        }
                        picker = then
                    }) { Text(if (then != null) "Dalej" else "OK") }
                },
                dismissButton = { TextButton(onClick = { picker = null }) { Text("Anuluj") } }
            ) { DatePicker(state) }
        }
        Picker.TIME -> {
            val local = Instant.ofEpochMilli(draft.timestamp).atZone(zone)
            TimePickDialog(local.hour, local.minute, onDismiss = { picker = null }) { hour, minute ->
                picker = null
                update(InjectionField.TIME) {
                    it.copy(timestamp = local.withHour(hour).withMinute(minute).withSecond(0).withNano(0).toInstant().toEpochMilli())
                }
            }
        }
        Picker.INSULIN -> {
            val penStep = step.toString().toDouble()
            val values = remember(penStep) { InjectionForm.stepValues(penStep, InjectionForm.INSULIN_RANGE.endInclusive) }
            val start = InjectionForm.parseDecimal(draft.insulin) ?: hint?.units
                ?: basalHint ?: 1.0
            WheelDialog("Insulina",
                listOf(WheelSpec(values, InjectionForm.wheelIndex(penStep, InjectionForm.INSULIN_RANGE.endInclusive, start), "j")),
                onDismiss = { picker = null }) { picked ->
                picker = null
                update(InjectionField.INSULIN) { it.copy(insulin = values[picked[0]]) }
            }
        }
        Picker.MULTIPLIER -> MultiplierWheelDialog(draft.multiplier, onDismiss = { picker = null }) { value ->
            picker = null
            update(InjectionField.MULTIPLIER) { it.copy(multiplier = value) }
        }
        null -> Unit
    }
}

/** Today's place from the rotation, drawn like on the widget: seen when looking down at your own body. */
@Composable
private fun SiteHint(basal: Boolean) {
    val today = InjectionSiteHelper.getTodayCycleIndex()
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            InjectionSiteHelper.GRID_SLOTS.forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                    row.forEach { slot ->
                        Box(Modifier.size(20.dp, 13.dp).background(
                            if (slot == today) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                            RoundedCornerShape(3.dp)))
                    }
                }
            }
        }
        Column(Modifier.weight(1f)) {
            Text("Miejsce wkłucia na dziś", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(InjectionSiteHelper.getSiteName(today, basal), style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Composable
private fun DateTimeField(timestamp: Long, error: FieldError?, onPick: (Picker) -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    LaunchedEffect(interaction) {
        interaction.interactions.collect { if (it is PressInteraction.Release) onPick(Picker.DATE_THEN_TIME) }
    }
    OutlinedTextField(
        value = Instant.ofEpochMilli(timestamp).atZone(zone).format(fullDateTime),
        onValueChange = {},
        readOnly = true,
        label = { Text("Data i godzina") },
        trailingIcon = {
            Row {
                IconButton(onClick = { onPick(Picker.TIME) }) { Icon(Icons.Filled.Schedule, "Wybierz godzinę") }
                IconButton(onClick = { onPick(Picker.DATE) }) { Icon(Icons.Filled.Event, "Wybierz datę") }
            }
        },
        isError = error != null,
        supportingText = error?.let { { Text(errorText(InjectionField.TIME, it)) } },
        interactionSource = interaction,
        modifier = Modifier.fillMaxWidth()
    )
}

/** Read-only field that opens a picker when tapped. */
@Composable
internal fun TapField(value: String, label: String, error: String?, modifier: Modifier = Modifier.fillMaxWidth(), onTap: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    LaunchedEffect(interaction) {
        interaction.interactions.collect { if (it is PressInteraction.Release) onTap() }
    }
    OutlinedTextField(
        value = value,
        onValueChange = {},
        readOnly = true,
        label = { Text(label) },
        isError = error != null,
        supportingText = error?.let { { Text(it) } },
        interactionSource = interaction,
        singleLine = true,
        modifier = modifier
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MealField(meal: MealType?, onSelect: (MealType?) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val none = "Brak"
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
        OutlinedTextField(
            value = meal?.let { mealLabel(it) } ?: none,
            onValueChange = {},
            readOnly = true,
            label = { Text("Typ posiłku") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
            modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth()
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            (listOf<MealType?>(null) + MealType.entries).forEach { option ->
                DropdownMenuItem(
                    text = { Text(option?.let { mealLabel(it) } ?: none) },
                    onClick = { onSelect(option); expanded = false }
                )
            }
        }
    }
}

@Composable
private fun NumberField(
    value: String,
    label: String,
    suffix: String?,
    error: FieldError?,
    field: InjectionField,
    onChange: (String) -> Unit
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        suffix = suffix?.let { { Text(it) } },
        isError = error != null,
        supportingText = error?.let { { Text(errorText(field, it)) } },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        singleLine = true,
        modifier = Modifier.fillMaxWidth()
    )
}

/**
 * The hint is only a grey placeholder (in the resting label too, since Material shows placeholders only when
 * focused); it becomes a value only through "Use".
 */
@Composable
private fun InsulinField(
    value: String,
    /** Units offered by the hint, and where they come from. */
    hint: Double?,
    explanation: String?,
    hintTooLarge: Boolean,
    error: FieldError?,
    /** Non-null: the field is read-only and a tap opens the insulin wheel. */
    onOpenWheel: (() -> Unit)?,
    onAccept: (Double) -> Unit,
    onChange: (String) -> Unit
) {
    val interaction = remember { MutableInteractionSource() }
    val openWheel by rememberUpdatedState(onOpenWheel)
    LaunchedEffect(interaction) {
        interaction.interactions.collect { if (it is PressInteraction.Release) openWheel?.invoke() }
    }
    val unit = "j"
    // The hint is offered only while the field is empty.
    val offered = hint?.takeIf { value.isBlank() }
    val showHint = offered != null
    val hintValue = hint?.let { HistoryCsv.decimal(it, 2) }
    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = value,
            onValueChange = onChange,
            label = { Text(if (showHint) "Insulina (podpowiedź $hintValue $unit)" else "Insulina") },
            placeholder = if (showHint) { { Text(hintValue.orEmpty()) } } else null,
            suffix = { Text(unit) },
            isError = error != null,
            supportingText = when {
                error != null -> { { Text(errorText(InjectionField.INSULIN, error)) } }
                explanation != null -> { { Text(explanation) } }
                hintTooLarge -> { {
                    Text("Brak podpowiedzi: wynik przekracza 100 j. Sprawdź węglowodany i mnożnik.",
                        color = MaterialTheme.colorScheme.error)
                } }
                else -> null
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            readOnly = onOpenWheel != null,
            interactionSource = interaction,
            singleLine = true,
            modifier = Modifier.weight(1f)
        )
        if (offered != null) {
            FilledTonalButton(onClick = { onAccept(offered) }, modifier = Modifier.padding(top = 8.dp)) {
                Text("Użyj")
            }
        }
    }
}

@Composable
private fun hintExplanation(hint: BolusSuggestion, step: Float, unit: String): String {
    val base = "${HistoryCsv.decimal(hint.exchanges, 2)} WW × ${HistoryCsv.decimal(hint.multiplier, 2)} = " +
        "${HistoryCsv.decimal(hint.exact, 2)} $unit"
    val rounded = if (hint.units != hint.exact) {
        " → ${HistoryCsv.decimal(hint.units, 2)} $unit (krok ${HistoryCsv.decimal(step, 1)} $unit)"
    } else ""
    return base + rounded + ". Bez korekty i aktywnej insuliny."
}

@Composable
private fun errorText(field: InjectionField, error: FieldError): String = when (error) {
    FieldError.REQUIRED -> "Podaj liczbę jednostek."
    FieldError.INVALID_NUMBER -> "Wpisz liczbę, np. 6,5 (najwyżej 2 miejsca po przecinku)."
    FieldError.OUT_OF_RANGE -> when (field) {
        InjectionField.CARBS -> "Dozwolone 0–500 g."
        InjectionField.MULTIPLIER -> "Dozwolone 0,1–10."
        else -> "Dozwolone 0,05–100 j."
    }
    FieldError.IN_FUTURE -> "Data i godzina nie mogą być w przyszłości."
    FieldError.TOO_LONG -> "Notatka może mieć najwyżej ${InjectionForm.MAX_NOTE_LENGTH} znaków."
}

/** 24-hour dial like the alarm clock, with a keyboard toggle. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TimePickDialog(hour: Int, minute: Int, onDismiss: () -> Unit, onConfirm: (Int, Int) -> Unit) {
    val state = rememberTimePickerState(initialHour = hour, initialMinute = minute, is24Hour = true)
    var keyboard by remember { mutableStateOf(false) }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(shape = MaterialTheme.shapes.extraLarge, tonalElevation = 6.dp, modifier = Modifier.padding(16.dp).width(328.dp)) {
            Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Określ czas", style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.align(Alignment.Start).padding(bottom = 20.dp))
                if (keyboard) TimeInput(state) else TimePicker(state)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { keyboard = !keyboard }) {
                        Icon(if (keyboard) Icons.Filled.Schedule else Icons.Filled.Keyboard,
                            "Przełącz sposób wpisywania")
                    }
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = onDismiss) { Text("Anuluj") }
                    TextButton(onClick = { onConfirm(state.hour, state.minute) }) { Text("OK") }
                }
            }
        }
    }
}
