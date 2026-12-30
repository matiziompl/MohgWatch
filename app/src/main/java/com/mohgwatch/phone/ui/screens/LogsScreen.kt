package com.mohgwatch.phone.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.Icons
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.core.content.FileProvider
import com.mohgwatch.core.model.DisconnectLog
import com.mohgwatch.phone.data.LogsStore
import com.mohgwatch.phone.data.Diagnostics
import com.mohgwatch.phone.data.DiagnosticCategory
import com.mohgwatch.phone.data.DiagnosticFilter
import com.mohgwatch.phone.ui.components.SettingsCard
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.ResolverStyle
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LogsScreen(onBack: () -> Unit = {}) {
    val context = LocalContext.current
    val logsStore = remember { LogsStore(context) }
    val logs by logsStore.logsFlow.collectAsState(initial = emptyList())
    val scope = rememberCoroutineScope()
    var reportHours by rememberSaveable { mutableIntStateOf(24) }
    var reportCategory by rememberSaveable { mutableStateOf(DiagnosticCategory.ALL) }
    var reportErrorsOnly by rememberSaveable { mutableStateOf(false) }
    var reportCycleId by rememberSaveable { mutableStateOf("") }
    var reportRunId by rememberSaveable { mutableStateOf("") }
    var reportFrom by rememberSaveable { mutableStateOf("") }
    var reportTo by rememberSaveable { mutableStateOf("") }
    var advancedFiltersExpanded by rememberSaveable { mutableStateOf(false) }
    var categoryMenuExpanded by remember { mutableStateOf(false) }
    var preparingReport by remember { mutableStateOf(false) }
    var reportStatus by remember { mutableStateOf<String?>(null) }
    val categoryLabels = mapOf(
        DiagnosticCategory.ALL to "Wszystkie",
        DiagnosticCategory.SYNC to "Synchronizacja",
        DiagnosticCategory.NETWORK to "Sieć",
        DiagnosticCategory.API to "API"
    )
    val invalidRange = "Nieprawidłowy zakres dat. Użyj ISO z przesunięciem strefy lub yyyy-MM-dd HH:mm. Początek nie może być późniejszy niż koniec."
    val preparingExport = "Przygotowuję pełne logi…"
    val preparingSummary = "Przygotowuję raport…"
    val exportTitle = "Eksportuj pełne logi"
    val exportReady = "Przygotowano logi dla wybranego zakresu i filtrów. Faktyczny zakres i ewentualne braki opisano w pliku."
    val reportReady = "Skopiowano raport dla wybranego zakresu i filtrów. Wklej go do rozmowy."
    val reportFailed = "Nie udało się przygotować lub udostępnić raportu. Spróbuj ponownie; możesz też wybrać krótszy okres."

    fun prepareReport(exportFull: Boolean) {
        if (preparingReport) return
        val range = parseDiagnosticReportRange(reportFrom, reportTo, reportHours, System.currentTimeMillis())
        if (range == null) {
            reportStatus = invalidRange
            return
        }
        val filter = DiagnosticFilter(
            category = reportCategory,
            cycleId = reportCycleId.trim().takeIf(String::isNotEmpty),
            runId = reportRunId.trim().takeIf(String::isNotEmpty),
            errorsOnly = reportErrorsOnly
        )
        val (fromMillis, toMillis) = range
        preparingReport = true
        reportStatus = if (exportFull) preparingExport else preparingSummary
        scope.launch {
            try {
                if (exportFull) {
                    val file = withContext(Dispatchers.IO) { Diagnostics.export(context, fromMillis, toMillis, filter) }
                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.diagnostics.files", file)
                    val share = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        clipData = ClipData.newRawUri("Logi MohgWatch", uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(Intent.createChooser(share, exportTitle))
                    reportStatus = exportReady
                } else {
                    val report = withContext(Dispatchers.IO) { Diagnostics.report(context, fromMillis, toMillis, filter) }
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("Raport diagnostyczny MohgWatch", report))
                    reportStatus = reportReady
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                reportStatus = reportFailed
            } finally {
                preparingReport = false
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("Logi i diagnostyka") },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Wstecz")
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
        )
        
        LazyColumn(modifier = Modifier.fillMaxSize().imePadding().padding(horizontal = 16.dp)) {
            item {
                SettingsCard(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Raport diagnostyczny", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Krótki raport zawiera konfigurację, ostatnią awarię i oś zdarzeń. Pełne logi zachowują szczegóły. Wybierz okres obejmujący nocną przerwę.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(24, 72, 168).forEach { hours ->
                            FilterChip(
                                selected = reportHours == hours && reportFrom.isBlank() && reportTo.isBlank(),
                                onClick = {
                                    reportHours = hours
                                    reportFrom = ""
                                    reportTo = ""
                                    reportStatus = null
                                },
                                enabled = !preparingReport,
                                label = { Text(if (hours == 168) "7 dni" else "$hours godz.") }
                            )
                        }
                    }
                    Box {
                        OutlinedButton(onClick = { categoryMenuExpanded = true }, enabled = !preparingReport,
                            modifier = Modifier.fillMaxWidth()) {
                            val label = categoryLabels.getValue(reportCategory)
                            Text("Kategoria: $label")
                        }
                        DropdownMenu(expanded = categoryMenuExpanded, onDismissRequest = { categoryMenuExpanded = false }) {
                            DiagnosticCategory.entries.forEach { category ->
                                DropdownMenuItem(text = { Text(categoryLabels.getValue(category)) }, onClick = {
                                    reportCategory = category
                                    categoryMenuExpanded = false
                                    reportStatus = null
                                })
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(
                            value = reportErrorsOnly, enabled = !preparingReport, role = Role.Switch,
                            onValueChange = { reportErrorsOnly = it; reportStatus = null }
                        ),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Tylko błędy", modifier = Modifier.weight(1f))
                        Switch(checked = reportErrorsOnly, onCheckedChange = null, enabled = !preparingReport)
                    }
                    TextButton(onClick = { advancedFiltersExpanded = !advancedFiltersExpanded },
                        enabled = !preparingReport, modifier = Modifier.fillMaxWidth()) {
                        Text(if (advancedFiltersExpanded) "Ukryj dodatkowe filtry"
                            else "Dodatkowe filtry i zakres dat")
                    }
                    if (!advancedFiltersExpanded && listOf(reportCycleId, reportRunId, reportFrom, reportTo).any(String::isNotBlank)) {
                        Text("Dodatkowe filtry są aktywne.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (advancedFiltersExpanded) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(value = reportCycleId, onValueChange = { reportCycleId = it; reportStatus = null },
                                label = { Text("Identyfikator cyklu (opcjonalnie)") },
                                enabled = !preparingReport, singleLine = true, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(value = reportRunId, onValueChange = { reportRunId = it; reportStatus = null },
                                label = { Text("Identyfikator pomiaru (opcjonalnie)") },
                                enabled = !preparingReport, singleLine = true, modifier = Modifier.fillMaxWidth())
                            Text("Daty: ISO z przesunięciem strefy (np. 2026-10-25T08:00+01:00) lub yyyy-MM-dd HH:mm w bieżącej strefie. Puste pola korzystają z wybranego okresu do chwili naciśnięcia przycisku.",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            OutlinedTextField(value = reportFrom, onValueChange = { reportFrom = it; reportStatus = null },
                                label = { Text("Od (opcjonalnie)") },
                                enabled = !preparingReport, singleLine = true, modifier = Modifier.fillMaxWidth())
                            OutlinedTextField(value = reportTo, onValueChange = { reportTo = it; reportStatus = null },
                                label = { Text("Do (opcjonalnie)") },
                                enabled = !preparingReport, singleLine = true, modifier = Modifier.fillMaxWidth())
                        }
                    }
                    Button(
                        onClick = { prepareReport(exportFull = false) },
                        enabled = !preparingReport,
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Kopiuj raport diagnostyczny") }
                    OutlinedButton(
                        onClick = { prepareReport(exportFull = true) },
                        enabled = !preparingReport,
                        modifier = Modifier.fillMaxWidth()
                    ) { Text(exportTitle) }
                    Text(
                        "Logi przetrwają restart procesu. Retencja: do 7 dni i 8 MiB. Raport podaje faktyczny zakres i ewentualne obcięcie; luka w logach sama nie dowodzi zabicia procesu.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    reportStatus?.let { status ->
                        Text(
                            status,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                        )
                    }
                }
                Spacer(Modifier.height(24.dp))
                Text("Historia rozłączeń", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(12.dp))
            }
            if (logs.isEmpty()) {
                item {
                    Box(modifier = Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
                        Text("Brak zapisanych rozłączeń (>5 min).")
                    }
                }
            } else {
                items(logs.reversed()) { log ->
                    LogCard(log)
                    Spacer(modifier = Modifier.height(8.dp))
                }
            }

            item {
                Spacer(modifier = Modifier.height(16.dp))
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("Słownik powodów rozłączeń:", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.height(8.dp))
                        com.mohgwatch.core.model.DisconnectReason.entries.forEach { reason ->
                            val desc = when (reason) {
                                com.mohgwatch.core.model.DisconnectReason.NETWORK_ERROR -> "Brak połączenia z internetem (Wi-Fi lub dane komórkowe)."
                                com.mohgwatch.core.model.DisconnectReason.ANDROID_NETWORK_BLOCKED -> "Android ograniczył sieć aplikacji. Sprawdź wyjątek od optymalizacji baterii i ustawienia danych w tle."
                                com.mohgwatch.core.model.DisconnectReason.AUTH_ERROR -> "Nieprawidłowe dane logowania (zmieniono hasło lub wygasła sesja)."
                                com.mohgwatch.core.model.DisconnectReason.API_ERROR -> "Źródło nie dostarczyło nowych odczytów: błąd lub przerwa serwerów LibreLinkUp albo brak potwierdzonych odczytów z xDrip+."
                                com.mohgwatch.core.model.DisconnectReason.SYSTEM_KILLED -> "Historyczna klasyfikacja przerwy. Sama luka w logach nie potwierdza zabicia procesu; sprawdź raport diagnostyczny i zapis poprzedniego zakończenia procesu."
                                com.mohgwatch.core.model.DisconnectReason.UNKNOWN -> "Nieznany powód utraty łączności."
                            }
                            Text("- ${reason.label}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                            Text(desc, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(start = 8.dp, bottom = 4.dp))
                        }
                    }
                }
                Spacer(modifier = Modifier.height(24.dp))
            }
        }
    }
}

internal fun parseDiagnosticReportRange(
    fromText: String,
    toText: String,
    hours: Int,
    nowMillis: Long,
    zoneId: ZoneId = ZoneId.systemDefault()
): Pair<Long, Long>? {
    fun parse(text: String): Long? {
        val value = text.trim()
        val instant = runCatching { Instant.parse(value) }.getOrNull()
            ?: runCatching { OffsetDateTime.parse(value).toInstant() }.getOrNull()
            ?: runCatching {
                LocalDateTime.parse(value, DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm", Locale.ROOT)
                    .withResolverStyle(ResolverStyle.STRICT)).atZone(zoneId).toInstant()
            }.getOrNull()
        return instant?.let { runCatching { it.toEpochMilli() }.getOrNull() }
    }
    val from = if (fromText.isBlank()) nowMillis - hours.coerceIn(1, 168) * 3_600_000L
        else parse(fromText) ?: return null
    val to = if (toText.isBlank()) nowMillis else parse(toText) ?: return null
    return if (from <= to) Pair(from, to) else null
}

@Composable
fun LogCard(log: DisconnectLog) {
    val sdf = SimpleDateFormat("dd.MM HH:mm", Locale.getDefault())
    val startStr = sdf.format(Date(log.disconnectTime))
    val endStr = log.reconnectTime?.let { sdf.format(Date(it)) } ?: "Trwa..."
    
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(verticalArrangement = Arrangement.Center) {
                Box(modifier = Modifier.size(12.dp).background(Color(0xFFE53935), RoundedCornerShape(6.dp)))
                Spacer(modifier = Modifier.height(10.dp))
                Box(modifier = Modifier.size(12.dp).background(Color(0xFF43A047), RoundedCornerShape(6.dp)))
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(text = "Od: $startStr", style = MaterialTheme.typography.bodyMedium)
                Spacer(modifier = Modifier.height(2.dp))
                Text(text = "Do: $endStr", style = MaterialTheme.typography.bodyMedium)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(text = log.reason.label, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold)
                log.source?.let { Text(text = it.displayName, style = MaterialTheme.typography.bodySmall) }
                if (log.reconnectTime != null) {
                    Text(text = "${log.getDurationMinutes()} min", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}
