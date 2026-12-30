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
        scope.launch { settingsStore.update(change) }
    }

    SettingsPage(title = "Stałe powiadomienie", onBack = onBack) {
        SettingsCard {
            Text(
                "Tytuł powiadomienia to aktualny odczyt ze strzałką trendu, np. „154 →”. Bez świeżych danych pokazuje ostatnią wartość i jej wiek. Powiadomienie jest ciche, a błędy i brak danych zawsze widać pod tytułem.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        SettingsCard(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text("Treść", style = MaterialTheme.typography.titleMedium)
            Toggle("Delta od poprzedniego pomiaru",
                "Np. „Δ : −3”, gdy poprzedni pomiar ma najwyżej 15 minut.",
                settings.notificationShowDelta, loaded != null) { value -> save { it.copy(notificationShowDelta = value) } }
            Toggle("Status zegarka",
                "Na ręku, Zdjęty albo Brak danych z zegarka.",
                settings.showWristStatusInNotification, loaded != null) { value -> save { it.copy(showWristStatusInNotification = value) } }
            Toggle("Źródło danych w powiadomieniu",
                "Nazwa źródła (LibreLinkUp lub xDrip+). Komunikaty o braku danych zawsze ją podają.",
                settings.showSourceInNotification, loaded != null) { value -> save { it.copy(showSourceInNotification = value) } }
        }
        SettingsCard(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Toggle("Wykres w powiadomieniu",
                "Rozwinięte powiadomienie pokazuje ostatnie odczyty z liniami progów, w kolorach zakresu.",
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
                Toggle("Podgląd wykresu zawsze widoczny",
                    "Mały wykres także w zwiniętym powiadomieniu, pełny po rozwinięciu. Android nie pozwala aplikacji trzymać powiadomienia stale rozwiniętego.",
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
