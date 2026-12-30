package com.mohgwatch.phone.ui.screens

import androidx.compose.foundation.Canvas
import androidx.lifecycle.compose.LifecycleStartEffect
import com.mohgwatch.core.model.ChartOverlayMode
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mohgwatch.core.model.UserSettings
import com.mohgwatch.core.util.GlucoseFormatter
import com.mohgwatch.phone.data.SettingsStore
import com.mohgwatch.phone.data.history.GlucoseRecord
import com.mohgwatch.phone.data.history.HistoryCsv
import com.mohgwatch.phone.data.history.HistoryDatabase
import com.mohgwatch.phone.data.history.Injection
import com.mohgwatch.phone.data.history.InjectionDraft
import com.mohgwatch.phone.data.history.InjectionForm
import com.mohgwatch.phone.data.history.InjectionType
import com.mohgwatch.phone.data.history.MealType
import com.mohgwatch.phone.data.history.SourceCode
import com.mohgwatch.phone.ui.chart.ChartScale
import com.mohgwatch.phone.ui.components.DaySummaryColumn
import com.mohgwatch.phone.ui.components.SettingsCard
import com.mohgwatch.phone.ui.components.rememberDaySummary
import com.mohgwatch.phone.ui.theme.GlucoseHigh
import com.mohgwatch.phone.ui.theme.Green500
import com.mohgwatch.phone.ui.theme.GlucoseLow
import com.mohgwatch.phone.ui.theme.GlucoseVeryHigh
import com.mohgwatch.phone.service.GlucoseSyncState
import com.mohgwatch.core.model.GlucoseReading
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val HOUR_MS = 60 * 60_000L
private val historyZone = HistoryCsv.POLAND
private val dayTime = DateTimeFormatter.ofPattern("dd.MM HH:mm")
private val hourMinute = DateTimeFormatter.ofPattern("HH:mm")
private val hourOnly = DateTimeFormatter.ofPattern("HH")
private val dayMonth = DateTimeFormatter.ofPattern("dd.MM")

internal fun formatLocal(millis: Long, formatter: DateTimeFormatter): String =
    Instant.ofEpochMilli(millis).atZone(historyZone).format(formatter)

/** Range value of the "Doba" option: one Polish calendar day, 00:00–24:00. */
private const val DAY_RANGE = 0

/** Midnight-to-midnight bounds of a Polish calendar day (23 or 25 h on DST changes). */
internal fun dayBounds(day: LocalDate): Pair<Long, Long> =
    day.atStartOfDay(historyZone).toInstant().toEpochMilli() to day.plusDays(1).atStartOfDay(historyZone).toInstant().toEpochMilli()

/** Queries include both ends, so a day stops 1 ms before the next one; a rolling window includes its last instant. */
internal fun lastShownMillis(end: Long, dayMode: Boolean): Long = if (dayMode) end - 1 else end

@Composable
internal fun formatDay(day: LocalDate): String =
    day.format(DateTimeFormatter.ofPattern("EEEE, dd.MM.yyyy", Locale.forLanguageTag("pl")))

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val dao = remember { HistoryDatabase.get(context).dao() }
    val settings by remember { SettingsStore(context).settingsFlow }.collectAsState(initial = UserSettings())

    /** Range picked from the list; until then the default from Settings → Home tab. */
    var chosenRange by rememberSaveable { mutableStateOf<Int?>(null) }
    /** 6, 12 or 24 hours back from [endMillis], or [DAY_RANGE] for the whole [day]. */
    val range = chosenRange ?: settings.homeChartRange
    /** null follows the current time; otherwise the window ends at this instant. */
    var endMillis by rememberSaveable { mutableStateOf<Long?>(null) }
    /** null shows today; set by the arrows and the calendar in "Doba" mode. */
    var dayOverride by rememberSaveable { mutableStateOf<LocalDate?>(null) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000L)
            now = System.currentTimeMillis()
        }
    }
    // Opening the app (or coming back to this tab) always shows the newest data, not a remembered past window.
    LifecycleStartEffect(Unit) {
        now = System.currentTimeMillis()
        dayOverride = null
        endMillis = null
        onStopOrDispose { }
    }
    val today = Instant.ofEpochMilli(now).atZone(historyZone).toLocalDate()
    val day = dayOverride ?: today
    val dayMode = range == DAY_RANGE
    val (start, end) = if (dayMode) dayBounds(day) else (endMillis ?: now).let { it - range * HOUR_MS to it }
    val source = SourceCode.of(settings.dataSource)
    val latest by GlucoseSyncState.latestReading.collectAsState()

    val lastShown = lastShownMillis(end, dayMode)

    val readings by produceState(emptyList<GlucoseRecord>(), source, start, lastShown) {
        dao.readings(source, start, lastShown).collect { value = it }
    }
    val injections by produceState(emptyList<Injection>(), start, lastShown) {
        dao.injections(start, lastShown).collect { value = it }
    }

    var adding by remember { mutableStateOf<InjectionDraft?>(null) }
    var journalOpen by remember { mutableStateOf(false) }
    var pickingDay by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.Top) {
            CurrentReading(latest, settings, now, Modifier.weight(1f))
            if (settings.daySummaryOnHome) {
                // An earlier day picked in "Doba" shows its own numbers.
                val summaryDay = if (dayMode) day else today
                rememberDaySummary(summaryDay, settings).value?.let {
                    DaySummaryColumn(if (summaryDay == today) "Dziś" else summaryDay.format(dayMonth), it, settings,
                        Modifier.padding(start = 8.dp))
                }
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = {
                if (dayMode) dayOverride = day.minusDays(1) else endMillis = end - range * HOUR_MS
            }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Wcześniej") }
            TextButton(onClick = { pickingDay = true }, modifier = Modifier.weight(1f)) {
                Text(if (dayMode) formatDay(day) else "${formatLocal(start, dayTime)} – ${formatLocal(end, dayTime)}", maxLines = 1)
            }
            IconButton(
                enabled = if (dayMode) day < today else endMillis != null,
                onClick = {
                    if (dayMode) dayOverride = day.plusDays(1).takeIf { it < today }
                    else endMillis = (end + range * HOUR_MS).takeIf { it < System.currentTimeMillis() }
                }
            ) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Później") }
            if (if (dayMode) day != today else endMillis != null) {
                TextButton(onClick = { if (dayMode) dayOverride = null else endMillis = null }) { Text("Teraz") }
            }
        }

        SettingsCard(modifier = Modifier.weight(1f)) {
            GlucoseHistoryChart(readings, injections, start, end, if (dayMode) 24 else range, settings, Modifier.fillMaxSize())
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            RangeMenu(range, Modifier.weight(1f)) { option ->
                if (option == DAY_RANGE) {
                    if (!dayMode) dayOverride = Instant.ofEpochMilli(end - 1).atZone(historyZone).toLocalDate().takeIf { it < today }
                } else if (dayMode) {
                    // Leaving "Doba" keeps looking at the same day.
                    endMillis = if (day >= today) null else dayBounds(day).second
                }
                chosenRange = option
            }
            FilledTonalButton(onClick = { journalOpen = true }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                Icon(Icons.AutoMirrored.Filled.List, "Dziennik wstrzyknięć")
            }
            FilledTonalButton(
                onClick = {
                    scope.launch {
                        val draft = InjectionDraft(type = InjectionType.BOLUS, timestamp = System.currentTimeMillis(),
                            multiplier = HistoryCsv.decimal(dao.lastMultiplier(), 2))
                        val (type, meal) = InjectionForm.nextDefault(dao.lastCycleEntry(settings.mealCycleIncludesNight),
                            settings.mealCycleIncludesNight)
                        adding = InjectionForm.withMeal(draft.copy(type = type), meal, settings.mealMultipliers())
                    }
                },
                modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer)
            ) { Icon(Icons.Filled.Add, "Dodaj wstrzyknięcie") }
        }
    }

    adding?.let { draft ->
        InjectionDialog(
            initial = draft,
            step = settings.bolusSuggestionStep,
            mealMultipliers = settings.mealMultipliers(),
            multiplierWheel = settings.multiplierWheel,
            insulinWheel = settings.insulinWheel,
            nightDose = settings.doseNight,
            onDismiss = { adding = null },
            onSave = { injection ->
                adding = null
                scope.launch { dao.insertInjection(injection) }
            }
        )
    }

    if (journalOpen) InjectionJournalDialog(settings, onDismiss = { journalOpen = false })

    if (pickingDay) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = pickerMillis(if (dayMode) day else Instant.ofEpochMilli(end).atZone(historyZone).toLocalDate()),
            selectableDates = pastDates(today)
        )
        DatePickerDialog(
            onDismissRequest = { pickingDay = false },
            confirmButton = {
                TextButton(onClick = {
                    pickingDay = false
                    state.selectedDateMillis?.let { pickerDate(it) }?.let { picked ->
                        if (dayMode) dayOverride = picked.takeIf { it < today }
                        else endMillis = if (picked >= today) null else dayBounds(picked).second
                    }
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { pickingDay = false }) { Text("Anuluj") } }
        ) { DatePicker(state) }
    }
}

/** Big current value with its trend arrow, coloured like on the Status screen; stale data is greyed out. */
@Composable
private fun CurrentReading(reading: GlucoseReading?, settings: UserSettings, now: Long, modifier: Modifier) {
    Column(modifier) {
        if (reading == null) {
            Text("---", fontSize = 64.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.outline)
            return@Column
        }
        val fresh = reading.isFreshAt(maxOf(now, System.currentTimeMillis()), settings.staleAfterMillis)
        val color = when {
            !fresh -> MaterialTheme.colorScheme.outline
            reading.value < settings.lowThreshold -> GlucoseLow
            reading.value > settings.veryHighThreshold -> GlucoseVeryHigh
            reading.value > settings.highThreshold -> GlucoseHigh
            else -> MaterialTheme.colorScheme.primary
        }
        Text("${GlucoseFormatter.format(reading.value, settings.unit)} ${reading.trendArrow.symbol}",
            fontSize = 64.sp, fontWeight = FontWeight.Bold, color = color, maxLines = 1)
        Text("${settings.unit.label} · ${GlucoseFormatter.formatMinutesAgo(reading.getMinutesAgo())}",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** One log entry; the History journal lists a single day, so it shows only the time. */
@Composable
internal fun InjectionRow(injection: Injection, onEdit: () -> Unit, onDelete: () -> Unit) {
    SettingsCard(modifier = Modifier.clickable(onClick = onEdit)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                val meal = injection.meal?.let { " · ${mealLabel(it)}" }.orEmpty()
                Text("${formatLocal(injection.timestamp, hourMinute)} · ${typeLabel(injection.type)}$meal",
                    style = MaterialTheme.typography.titleSmall)
                Text(injectionSummary(injection), style = MaterialTheme.typography.bodyMedium)
                if (injection.note.isNotBlank()) {
                    Text(injection.note, style = MaterialTheme.typography.bodySmall, maxLines = 2,
                        overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            IconButton(onClick = onDelete) { Icon(Icons.Filled.Delete, "Usuń") }
        }
    }
}

@Composable
internal fun injectionSummary(injection: Injection): String = listOfNotNull(
    "${HistoryCsv.decimal(injection.insulinUnits, 2)} j",
    injection.carbsGrams?.let { "${HistoryCsv.decimal(it, 2)} g" },
    injection.multiplier?.let { "× ${HistoryCsv.decimal(it, 2)}" }
).joinToString(" · ")

@Composable
internal fun typeLabel(type: InjectionType): String = when (type) {
    InjectionType.BOLUS -> "Bolus"
    InjectionType.NIGHT -> "Bazowa"
}

@Composable
internal fun mealLabel(meal: MealType): String = when (meal) {
    MealType.BREAKFAST -> "Śniadanie"
    MealType.LUNCH -> "Obiad"
    MealType.DINNER -> "Kolacja"
    MealType.SNACK -> "Przekąska"
}

internal fun rangeLabel(range: Int): String = if (range == DAY_RANGE) "Doba" else "$range h"

/** Drop-down list with the chart range. */
@Composable
private fun RangeMenu(range: Int, modifier: Modifier, onSelect: (Int) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier) {
        OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            contentPadding = PaddingValues(horizontal = 8.dp)) {
            Text(rangeLabel(range), maxLines = 1)
            Icon(Icons.Filled.ArrowDropDown, "Zakres wykresu")
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            UserSettings.HOME_CHART_RANGES.forEach { option ->
                DropdownMenuItem(
                    text = { Text(rangeLabel(option)) },
                    trailingIcon = if (option == range) { { Icon(Icons.Filled.Check, "Wybrany") } } else null,
                    onClick = { expanded = false; onSelect(option) }
                )
            }
        }
    }
}

/** Two horizontal label spans that would touch or cover each other. */
internal fun labelsCollide(startA: Float, widthA: Float, startB: Float, widthB: Float, gap: Float): Boolean =
    startA < startB + widthB + gap && startB < startA + widthA + gap

/**
 * Line chart with guide and threshold lines and injection markers; colours come from the app theme.
 * Holding the chart shows injection lines and times (per settings) and, while dragging, the reading under the finger.
 */
@Composable
private fun GlucoseHistoryChart(
    readings: List<GlucoseRecord>,
    injections: List<Injection>,
    from: Long,
    to: Long,
    hours: Int,
    settings: UserSettings,
    modifier: Modifier
) {
    val colors = MaterialTheme.colorScheme
    val measurer = rememberTextMeasurer()
    val haptics = LocalHapticFeedback.current
    val labelStyle = MaterialTheme.typography.labelSmall.copy(color = colors.onSurfaceVariant)
    val noData = "Brak odczytów w tym okresie"
    val unitLabel = "j"
    val scale = remember(readings, from, to, settings.lowThreshold, settings.highThreshold) {
        ChartScale.of(from, to, readings.map { it.valueMgDl }, settings.lowThreshold, settings.highThreshold)
    }
    val ticks = remember(from, to, hours) { ChartScale.hourTicks(from, to, historyZone, if (hours <= 6) 1 else hours / 6) }
    val grid = remember(scale, settings.chartGridBaseMgDl, settings.chartGridStepMgDl) {
        ChartScale.gridLines(settings.chartGridBaseMgDl, settings.chartGridStepMgDl, scale.minMgDl, scale.maxMgDl)
    }
    val timestamps = remember(readings) { readings.map { it.timestamp } }
    /** Finger position while the chart is held; null otherwise. */
    var touch by remember { mutableStateOf<Offset?>(null) }
    val held = touch != null
    val showLines = settings.chartInjectionLines == ChartOverlayMode.ALWAYS || (held && settings.chartInjectionLines == ChartOverlayMode.ON_HOLD)
    val showTimes = settings.chartInjectionTimeAlways || held

    Canvas(modifier.pointerInput(Unit) {
        detectDragGesturesAfterLongPress(
            onDragStart = { touch = it; haptics.performHapticFeedback(HapticFeedbackType.LongPress) },
            onDragEnd = { touch = null },
            onDragCancel = { touch = null }
        ) { change, _ -> touch = change.position }
    }) {
        val left = 36.dp.toPx()
        val width = size.width - left
        val thin = 1.dp.toPx()
        fun px(timestamp: Long) = left + scale.x(timestamp, width)
        fun labelStart(timestamp: Long, labelWidth: Float) =
            (px(timestamp) - labelWidth / 2f).coerceIn(left, maxOf(left, size.width - labelWidth))

        val (basals, boluses) = injections.partition { it.type == InjectionType.NIGHT }
        val bolusStyle = labelStyle.copy(color = colors.tertiary)
        val bolusLabels = boluses.map { bolus ->
            Triple(bolus, measurer.measure("${HistoryCsv.decimal(bolus.insulinUnits, 2)} $unitLabel", bolusStyle),
                measurer.measure(formatLocal(bolus.timestamp, hourMinute), bolusStyle))
        }
        // A basal dose is a filled badge "B 12 j", with its time inside, so it never looks like a bolus.
        val badgePad = 5.dp.toPx()
        val basalLabels = basals.map { basal ->
            val dose = "B ${HistoryCsv.decimal(basal.insulinUnits, 2)} $unitLabel"
            val badge = measurer.measure(if (showTimes) "$dose · ${formatLocal(basal.timestamp, hourMinute)}" else dose,
                labelStyle.copy(color = colors.onSecondary, fontWeight = FontWeight.Bold))
            val badgeWidth = badge.size.width + 2 * badgePad
            val start = labelStart(basal.timestamp, badgeWidth)
            val raised = bolusLabels.any { (bolus, doseText, time) ->
                val labelWidth = maxOf(doseText.size.width, if (showTimes) time.size.width else 0).toFloat()
                labelsCollide(start, badgeWidth, labelStart(bolus.timestamp, labelWidth), labelWidth, 2.dp.toPx())
            }
            Triple(basal, badge, raised)
        }

        // Rows above the chart: bolus time, dose, and one more for basal badges. It is reserved whenever there is
        // a basal and a bolus, so holding the chart (which shows the times) does not move it.
        val rowHeight = measurer.measure("0", labelStyle).size.height.toFloat()
        val top = when {
            injections.isEmpty() -> 16.dp.toPx()
            basals.isEmpty() || boluses.isEmpty() -> maxOf(34.dp.toPx(), 2 * rowHeight + 2.dp.toPx())
            else -> maxOf(52.dp.toPx(), 3 * rowHeight + 5.dp.toPx())
        }
        val bottom = 18.dp.toPx()
        val height = size.height - top - bottom
        fun py(value: Float) = top + scale.y(value, height)

        // Light green glow over the target range from Settings → Home tab.
        val glowTop = py(settings.chartTargetHighMgDl.toFloat())
        drawRect(Green500.copy(alpha = 0.12f), Offset(left, glowTop), Size(width, py(settings.chartTargetLowMgDl.toFloat()) - glowTop))

        val thresholds = listOf(settings.highThreshold to GlucoseHigh, settings.lowThreshold to GlucoseLow)
        grid.forEach { value ->
            val y = py(value)
            drawLine(colors.outlineVariant, Offset(left, y), Offset(size.width, y), thin)
            val text = measurer.measure(GlucoseFormatter.format(value, settings.unit), labelStyle)
            // The coloured threshold labels win when they would overlap.
            if (thresholds.none { (threshold, _) -> kotlin.math.abs(py(threshold) - y) < text.size.height }) {
                drawText(text, topLeft = Offset(0f, y - text.size.height / 2f))
            }
        }

        ticks.forEach { tick ->
            val x = px(tick)
            drawLine(colors.outlineVariant, Offset(x, top), Offset(x, top + height), thin)
            val text = measurer.measure(formatLocal(tick, hourOnly), labelStyle)
            drawText(text, topLeft = Offset((x - text.size.width / 2f).coerceIn(left, size.width - text.size.width),
                top + height + 2.dp.toPx()))
        }

        thresholds.forEach { (value, color) ->
            val y = py(value)
            drawLine(color, Offset(left, y), Offset(size.width, y), 0.75.dp.toPx())
            val text = measurer.measure(GlucoseFormatter.format(value, settings.unit), labelStyle.copy(color = color))
            drawText(text, topLeft = Offset(0f, y - text.size.height / 2f))
        }

        val doseTop = top - rowHeight - 1.dp.toPx()
        bolusLabels.forEach { (bolus, dose, time) ->
            val x = px(bolus.timestamp)
            if (showLines) drawLine(colors.tertiary.copy(alpha = 0.7f), Offset(x, top), Offset(x, top + height), thin)
            drawText(dose, topLeft = Offset(labelStart(bolus.timestamp, dose.size.width.toFloat()), doseTop))
            if (showTimes) {
                drawText(time, topLeft = Offset(labelStart(bolus.timestamp, time.size.width.toFloat()), (doseTop - rowHeight).coerceAtLeast(0f)))
            }
        }
        basalLabels.forEach { (basal, badge, raised) ->
            val x = px(basal.timestamp)
            // Next to a bolus the badge sits just above its labels.
            val badgeTop = when {
                !raised -> doseTop
                showTimes -> doseTop - 2 * rowHeight - 2.dp.toPx()
                else -> doseTop - rowHeight - 2.dp.toPx()
            }.coerceAtLeast(0f)
            if (showLines) drawLine(colors.secondary.copy(alpha = 0.7f), Offset(x, top), Offset(x, top + height), thin,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx())))
            val badgeWidth = badge.size.width + 2 * badgePad
            val start = labelStart(basal.timestamp, badgeWidth)
            drawRoundRect(colors.secondary, Offset(start, badgeTop), Size(badgeWidth, badge.size.height.toFloat()),
                CornerRadius(badge.size.height / 2f))
            drawText(badge, topLeft = Offset(start + badgePad, badgeTop))
        }

        if (readings.isEmpty()) {
            val text = measurer.measure(noData, labelStyle)
            drawText(text, topLeft = Offset(left + (width - text.size.width) / 2f, top + (height - text.size.height) / 2f))
            return@Canvas
        }
        val path = Path()
        var previous: Long? = null
        readings.forEach { reading ->
            val x = px(reading.timestamp)
            val y = py(reading.valueMgDl)
            if (previous == null || reading.timestamp - previous!! > ChartScale.GAP_MS) path.moveTo(x, y) else path.lineTo(x, y)
            previous = reading.timestamp
            drawCircle(colors.primary, 1.5.dp.toPx(), Offset(x, y))
        }
        drawPath(path, colors.primary, style = Stroke(width = 2.5.dp.toPx()))

        val finger = touch
        if (finger != null && settings.chartScrubEnabled) {
            val target = from + ((finger.x - left) / width * (to - from)).toLong()
            val reading = ChartScale.nearestIndex(timestamps, target)?.let { readings[it] } ?: return@Canvas
            val x = px(reading.timestamp)
            val y = py(reading.valueMgDl)
            drawLine(colors.onSurface, Offset(x, top), Offset(x, top + height), thin)
            drawCircle(colors.surface, 5.dp.toPx(), Offset(x, y))
            drawCircle(colors.primary, 4.dp.toPx(), Offset(x, y))
            val text = measurer.measure(
                "${GlucoseFormatter.format(reading.valueMgDl, settings.unit)} ${settings.unit.label} · ${formatLocal(reading.timestamp, hourMinute)}",
                labelStyle.copy(color = colors.onSurface, fontWeight = FontWeight.Bold))
            val pad = 4.dp.toPx()
            val boxWidth = text.size.width + 2 * pad
            val boxLeft = (x - boxWidth / 2f).coerceIn(left, size.width - boxWidth)
            val boxTop = top + pad
            drawRoundRect(colors.surfaceVariant, Offset(boxLeft, boxTop), Size(boxWidth, text.size.height + 2 * pad),
                CornerRadius(pad, pad))
            drawText(text, topLeft = Offset(boxLeft + pad, boxTop + pad))
        }
    }
}
