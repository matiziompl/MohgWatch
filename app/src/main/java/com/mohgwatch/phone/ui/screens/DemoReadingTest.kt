package com.mohgwatch.phone.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.mohgwatch.core.model.TrendArrow
import com.mohgwatch.core.model.UserSettings
import com.mohgwatch.phone.data.SettingsStore
import com.mohgwatch.phone.service.DataLayerSender
import com.mohgwatch.phone.service.GlucoseSyncService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlin.random.Random

@Composable
internal fun DemoReadingTest() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val dataLayerSender = remember { DataLayerSender(context) }
    val settingsStore = remember { SettingsStore(context) }
    val loadedSettings by settingsStore.settingsFlow.collectAsState(initial = null)
    val settings = loadedSettings ?: UserSettings()
    var savingVisibility by remember { mutableStateOf(false) }
    var visibilityError by remember { mutableStateOf(false) }

    com.mohgwatch.phone.ui.components.SettingsCard {
        Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            Text("Pokaż przycisk Demo", modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            Switch(
                checked = settings.showDemoButton,
                enabled = loadedSettings != null && !savingVisibility,
                onCheckedChange = { visible ->
                    savingVisibility = true
                    visibilityError = false
                    scope.launch {
                        try {
                            val updated = settingsStore.getSettings().copy(showDemoButton = visible)
                            settingsStore.saveSettings(updated)
                            dataLayerSender.sendSettings(updated)
                        } catch (cancelled: CancellationException) {
                            throw cancelled
                        } catch (_: Exception) {
                            visibilityError = true
                        } finally {
                            savingVisibility = false
                        }
                    }
                }
            )
        }
        if (visibilityError) {
            Text("Nie udało się zapisać widoczności Demo. Spróbuj ponownie.", color = MaterialTheme.colorScheme.error)
        }

        if (loadedSettings != null && settings.showDemoButton) {
            Text("Dane demonstracyjne", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(4.dp))
            Text(
                "Demo losuje odczyt do podglądu ekranu Status, powiadomienia i aplikacji na zegarku, z oznaczeniem TEST i bez alarmów. Odczyt nie jest zapisywany. Do sprawdzania progów użyj symulacji pomiaru powyżej.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(12.dp))
            OutlinedButton(
                onClick = {
                    val mockValue = Random.nextInt(75, 195).toFloat()
                    GlucoseSyncService.injectReading(context, mockValue,
                        TrendArrow.entries.filter { it != TrendArrow.UNKNOWN }.random(), alarms = false)
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            ) {
                Text("Wyślij testowy odczyt (Demo)")
            }
        }
    }
}
