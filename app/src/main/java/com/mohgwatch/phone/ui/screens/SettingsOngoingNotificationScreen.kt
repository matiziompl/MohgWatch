package com.mohgwatch.phone.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.mohgwatch.core.model.UserSettings
import com.mohgwatch.phone.data.SettingsStore
import com.mohgwatch.phone.ui.components.SettingsCard
import com.mohgwatch.phone.ui.components.SettingsPage
import com.mohgwatch.phone.util.tr
import kotlinx.coroutines.launch

/** Appearance → Ongoing notification; the sync service redraws the notification when these change. */
@Composable
fun SettingsOngoingNotificationScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settingsStore = remember { SettingsStore(context) }
    val loaded by settingsStore.settingsFlow.collectAsState(initial = null)
    val settings = loaded ?: UserSettings()
    fun save(change: (UserSettings) -> UserSettings) {
        scope.launch { settingsStore.saveSettings(change(settingsStore.getSettings())) }
    }

    SettingsPage(title = tr("Stałe powiadomienie", "Ongoing notification"), onBack = onBack) {
        SettingsCard {
            Text(
                tr("Tytuł powiadomienia to aktualny odczyt ze strzałką trendu, np. „154 →”. Bez świeżych danych pokazuje ostatnią wartość i jej wiek. Powiadomienie jest ciche, a błędy i brak danych zawsze widać pod tytułem.",
                    "The notification title is the current reading with its trend arrow, e.g. “154 →”. Without fresh data it shows the last value and its age. The notification is silent; errors and missing data always appear below the title."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        SettingsCard(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(tr("Treść", "Content"), style = MaterialTheme.typography.titleMedium)
            Toggle(tr("Delta od poprzedniego pomiaru", "Delta from previous reading"),
                tr("Np. „Δ : −3”, gdy poprzedni pomiar ma najwyżej 15 minut.", "E.g. “Δ : −3” when the previous reading is at most 15 minutes old."),
                settings.notificationShowDelta, loaded != null) { value -> save { it.copy(notificationShowDelta = value) } }
            Toggle(tr("Status zegarka", "Watch status"),
                tr("Na ręku, Zdjęty albo Brak danych z zegarka.", "On wrist, Off wrist or No watch data."),
                settings.showWristStatusInNotification, loaded != null) { value -> save { it.copy(showWristStatusInNotification = value) } }
            Toggle(tr("Źródło danych w powiadomieniu", "Data source in notification"),
                tr("Nazwa źródła (LibreLinkUp lub xDrip+). Komunikaty o braku danych zawsze ją podają.",
                    "The source name (LibreLinkUp or xDrip+). Missing-data messages always include it."),
                settings.showSourceInNotification, loaded != null) { value -> save { it.copy(showSourceInNotification = value) } }
        }
        SettingsCard(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Toggle(tr("Wykres w powiadomieniu", "Chart in notification"),
                tr("Rozwinięte powiadomienie pokazuje ostatnie odczyty z liniami progów, w kolorach zakresu.",
                    "The expanded notification shows recent readings with threshold lines, coloured by range."),
                settings.notificationChartEnabled, loaded != null) { value -> save { it.copy(notificationChartEnabled = value) } }
            if (settings.notificationChartEnabled) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    UserSettings.NOTIFICATION_CHART_HOURS.forEach { hours ->
                        FilterChip(
                            selected = settings.notificationChartHours == hours,
                            onClick = { save { it.copy(notificationChartHours = hours) } },
                            label = { Text("$hours h") }
                        )
                    }
                }
                Toggle(tr("Podgląd wykresu zawsze widoczny", "Chart preview always visible"),
                    tr("Mały wykres także w zwiniętym powiadomieniu, pełny po rozwinięciu. Android nie pozwala aplikacji trzymać powiadomienia stale rozwiniętego.",
                        "A small chart also in the collapsed notification, the full one when expanded. Android does not let apps keep a notification expanded."),
                    settings.notificationChartAlwaysVisible, loaded != null) { value -> save { it.copy(notificationChartAlwaysVisible = value) } }
            }
        }
    }
}

@Composable
internal fun Toggle(title: String, description: String, checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, enabled = enabled, onCheckedChange = onChange)
    }
}
