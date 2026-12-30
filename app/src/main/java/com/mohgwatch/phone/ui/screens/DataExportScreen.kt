package com.mohgwatch.phone.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.mohgwatch.core.model.GlucoseUnit
import com.mohgwatch.phone.data.SettingsStore
import com.mohgwatch.phone.data.history.HistoryCsv
import com.mohgwatch.phone.data.report.ReportExporter
import com.mohgwatch.phone.data.report.ReportSection
import com.mohgwatch.phone.data.report.ReportStats
import com.mohgwatch.phone.data.report.TargetRange
import com.mohgwatch.phone.ui.components.CsvExportCard
import com.mohgwatch.phone.ui.components.DataBackupCard
import com.mohgwatch.phone.ui.components.SettingsCard
import com.mohgwatch.phone.util.tr
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DataExportScreen(onBack: () -> Unit) {
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        TopAppBar(
            title = { Text(tr("Eksport danych", "Data export")) },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, tr("Wstecz", "Back")) } },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
        )
        Column(
            Modifier.fillMaxSize().padding(horizontal = 24.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Spacer(Modifier.height(0.dp))
            DataBackupCard()
            PdfReportCard()
            CsvExportCard()
            Spacer(Modifier.height(16.dp))
        }
    }
}

/** Days above which the report gets a warning about its size and generation time. */
private const val LONG_RANGE_DAYS = 90

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PdfReportCard() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by remember { SettingsStore(context).settingsFlow }.collectAsState(initial = null)
    val today = LocalDate.now(HistoryCsv.POLAND)
    var fromDay by rememberSaveable { mutableStateOf(today.minusDays(14).toEpochDay()) }
    var toDay by rememberSaveable { mutableStateOf(today.minusDays(1).toEpochDay()) }
    var selected by rememberSaveable { mutableStateOf(ReportSection.entries.map { it.name }.toSet()) }
    var expanded by rememberSaveable { mutableStateOf(false) }
    var picking by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }
    val from = LocalDate.ofEpochDay(fromDay)
    val to = LocalDate.ofEpochDay(toDay)
    val sections = ReportSection.entries.filter { it.name in selected }.toSet()
    val days = (toDay - fromDay + 1).toInt()
    val pages = ReportStats.estimatePages(from, to, sections)
    // Time-in-range bounds for this report only; shown in the user's unit, kept as typed until it parses.
    val unit = settings?.unit ?: GlucoseUnit.MG_DL
    var lowText by rememberSaveable { mutableStateOf<String?>(null) }
    var highText by rememberSaveable { mutableStateOf<String?>(null) }
    val lowShown = lowText ?: TargetRange.format(TargetRange.DEFAULT_LOW, unit)
    val highShown = highText ?: TargetRange.format(TargetRange.DEFAULT_HIGH, unit)
    // Untouched fields use the exact defaults, so rounding in mmol/L cannot move the consensus bounds.
    val targetLow = lowText?.let { TargetRange.parse(it, unit) } ?: TargetRange.DEFAULT_LOW.takeIf { lowText == null }
    val targetHigh = highText?.let { TargetRange.parse(it, unit) } ?: TargetRange.DEFAULT_HIGH.takeIf { highText == null }
    val veryHigh = settings?.veryHighThreshold ?: 250f
    val rangeValid = TargetRange.isValid(targetLow, targetHigh, veryHigh)

    val preparing = tr("Przygotowuję raport…", "Preparing the report…")
    val failed = tr("Nie udało się zapisać raportu PDF. Spróbuj ponownie.", "Could not save the PDF report. Please try again.")
    val savedPages = tr("Zapisano raport PDF, stron:", "PDF report saved, pages:")

    fun export(uri: Uri?) {
        if (uri == null) { busy = false; return }
        status = preparing
        scope.launch {
            try {
                val count = context.contentResolver.openOutputStream(uri)?.use {
                    ReportExporter.write(context, it, from, to, sections, targetLow ?: TargetRange.DEFAULT_LOW, targetHigh ?: TargetRange.DEFAULT_HIGH)
                }
                    ?: error("Cannot open PDF target")
                status = "$savedPages $count."
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                status = failed
            } finally {
                busy = false
            }
        }
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { export(it) }

    SettingsCard(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(tr("Raport PDF", "PDF report"), style = MaterialTheme.typography.titleMedium)
        val source = settings?.let { " (${it.dataSource.displayName})" }.orEmpty()
        Text(
            tr("Raport w układzie LibreView z odczytów i dziennika wstrzyknięć zapisanych na telefonie. Zawiera tylko odczyty z aktualnie wybranego źródła$source. Imię, nazwisko i datę urodzenia ustawisz w Profilu.",
                "A LibreView-style report from the readings and injection log stored on this phone. It contains only readings from the currently selected source$source. Set the name and birth date in Profile."),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Button(
            enabled = !busy && sections.isNotEmpty() && settings != null && rangeValid,
            onClick = {
                busy = true
                status = null
                runCatching { launcher.launch(ReportExporter.fileName(from, to)) }.onFailure { busy = false; status = failed }
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Filled.PictureAsPdf, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(tr("Raport PDF", "PDF report"))
        }
        status?.let { Text(it, style = MaterialTheme.typography.bodySmall, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }

        Text(tr("Zakres dat (pełne dni)", "Date range (full days)"), style = MaterialTheme.typography.labelLarge)
        val format = DateTimeFormatter.ofPattern("dd.MM.yyyy")
        OutlinedButton(onClick = { picking = true }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Filled.DateRange, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("${from.format(format)} – ${to.format(format)} · ${tr("$days dni", "$days days")}")
        }
        rangeWarning(days, pages, from, today, settings?.historyRetentionDays)?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }

        Text(tr("Zakres docelowy (czas w zakresie, TIR)", "Target range (time in range, TIR)"), style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = lowShown, onValueChange = { lowText = it.take(5) }, enabled = !busy, singleLine = true,
                label = { Text(tr("Od", "From")) }, suffix = { Text(unit.label) }, isError = !rangeValid,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
            OutlinedTextField(
                value = highShown, onValueChange = { highText = it.take(5) }, enabled = !busy, singleLine = true,
                label = { Text(tr("Do", "To")) }, suffix = { Text(unit.label) }, isError = !rangeValid,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
        }
        if (!rangeValid) {
            Text(tr("Dolna granica musi być wyższa niż ${TargetRange.format(ReportStats.VERY_LOW, unit)}, niższa od górnej, a górna niższa niż próg bardzo wysoki (${TargetRange.format(veryHigh, unit)}).",
                "The lower bound must be above ${TargetRange.format(ReportStats.VERY_LOW, unit)} and below the upper one, and the upper one below the very high threshold (${TargetRange.format(veryHigh, unit)})."),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
        if (lowText != null || highText != null) {
            TextButton(onClick = { lowText = null; highText = null }, enabled = !busy) {
                Text(tr("Przywróć ${TargetRange.format(TargetRange.DEFAULT_LOW, unit)}–${TargetRange.format(TargetRange.DEFAULT_HIGH, unit)}",
                    "Restore ${TargetRange.format(TargetRange.DEFAULT_LOW, unit)}–${TargetRange.format(TargetRange.DEFAULT_HIGH, unit)}"))
            }
        }

        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp)
                .toggleable(value = expanded, role = Role.Button, onValueChange = { expanded = it }),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(tr("Zawartość raportu", "Report contents") + " (${sections.size}/${ReportSection.entries.size})",
                style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
            Icon(if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ChevronRight,
                contentDescription = if (expanded) tr("Zwiń", "Collapse") else tr("Rozwiń", "Expand"))
        }
        if (expanded) {
            ReportSection.entries.forEach { section ->
                val checked = section.name in selected
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(value = checked, role = Role.Checkbox, enabled = !busy,
                        onValueChange = { selected = if (it) selected + section.name else selected - section.name }),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(checked = checked, onCheckedChange = null, enabled = !busy)
                    Spacer(Modifier.width(8.dp))
                    Text(section.title, style = MaterialTheme.typography.bodyMedium)
                }
            }
            if (sections.isEmpty()) {
                Text(tr("Zaznacz co najmniej jeden temat.", "Select at least one topic."),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
        }
    }

    if (picking) {
        val todayUtc = today.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val state = rememberDateRangePickerState(
            initialSelectedStartDateMillis = from.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            initialSelectedEndDateMillis = to.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis <= todayUtc
            }
        )
        DatePickerDialog(
            onDismissRequest = { picking = false },
            confirmButton = {
                TextButton(
                    enabled = state.selectedStartDateMillis != null,
                    onClick = {
                        val start = state.selectedStartDateMillis
                        if (start != null) {
                            fromDay = Math.floorDiv(start, DAY_MS)
                            toDay = Math.floorDiv(state.selectedEndDateMillis ?: start, DAY_MS)
                        }
                        picking = false
                    }
                ) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { picking = false }) { Text(tr("Anuluj", "Cancel")) } }
        ) {
            DateRangePicker(state = state, modifier = Modifier.weight(1f),
                title = { Text(tr("Zakres raportu", "Report range"), modifier = Modifier.padding(start = 24.dp, top = 16.dp)) })
        }
    }
}

private const val DAY_MS = 86_400_000L

@Composable
private fun rangeWarning(days: Int, pages: Int, from: LocalDate, today: LocalDate, retentionDays: Int?): String? {
    val parts = mutableListOf<String>()
    if (days > LONG_RANGE_DAYS) parts += tr(
        "Długi zakres: $days dni, raport będzie miał ok. $pages stron. Przygotowanie może potrwać kilkanaście sekund, a plik będzie duży. Najwięcej stron zajmuje dziennik dobowy (1 strona na 2 dni) — możesz go odznaczyć w zawartości raportu.",
        "Long range: $days days, about $pages pages. It may take several seconds and the file will be large. The daily log takes the most pages (1 page per 2 days); you can deselect it below.")
    if (retentionDays != null && from.isBefore(today.minusDays(retentionDays.toLong()))) parts += tr(
        "Odczyty glukozy starsze niż $retentionDays dni są usuwane (Profil → Historia i wstrzyknięcia), więc początek zakresu nie będzie miał odczytów.",
        "Glucose readings older than $retentionDays days are removed (Profile → History and injections), so the start of the range will have no readings.")
    return parts.takeIf { it.isNotEmpty() }?.joinToString("\n\n")
}
