package com.mohgwatch.phone.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.mohgwatch.core.model.UserSettings
import com.mohgwatch.core.util.GlucoseFormatter
import com.mohgwatch.phone.data.history.HistoryCsv
import com.mohgwatch.phone.data.history.HistoryDatabase
import com.mohgwatch.phone.data.history.SourceCode
import com.mohgwatch.phone.data.report.DaySummary
import com.mohgwatch.phone.data.report.ReportStats
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withContext

/** Recomputed with every stored reading of [day]. */
@Composable
internal fun rememberDaySummary(day: LocalDate, settings: UserSettings): State<DaySummary?> {
    val context = LocalContext.current
    val dao = remember { HistoryDatabase.get(context).dao() }
    return produceState<DaySummary?>(null, day, settings.dataSource, settings.chartTargetLowMgDl, settings.chartTargetHighMgDl) {
        value = null
        val zone = HistoryCsv.POLAND
        val start = day.atStartOfDay(zone).toInstant().toEpochMilli()
        val end = day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1
        // The last reading before midnight still stands for the first minutes of the day.
        dao.readings(SourceCode.of(settings.dataSource), start - ReportStats.HOLD_MS, end).collectLatest { readings ->
            value = withContext(Dispatchers.Default) { DaySummary.of(day, zone, readings, settings, System.currentTimeMillis()) }
        }
    }
}

/** Home, top right, next to the current reading. */
@Composable
internal fun DaySummaryColumn(label: String, summary: DaySummary, settings: UserSettings, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.End) {
        val small = MaterialTheme.typography.bodySmall
        val muted = MaterialTheme.colorScheme.onSurfaceVariant
        Text(label, style = MaterialTheme.typography.labelMedium, color = muted)
        Text("${summary.inRangePercent}%", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary)
        Text("w zakresie", style = small, color = muted)
        Text("średnia ${GlucoseFormatter.format(summary.meanMgDl, settings.unit)}", style = small, color = muted)
        Text("niskie: ${summary.lows}", style = small, color = muted)
    }
}

/** Status: the same numbers as a card of their own. */
@Composable
internal fun DaySummaryCard(summary: DaySummary, settings: UserSettings) {
    SettingsCard {
        Text("Dziś", style = MaterialTheme.typography.titleMedium)
        Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
            listOf("${summary.inRangePercent}%" to "w zakresie",
                GlucoseFormatter.format(summary.meanMgDl, settings.unit) to "średnia",
                "${summary.lows}" to "niskie").forEach { (value, label) ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center)
                }
            }
        }
    }
}
