package com.mohgwatch.phone.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.mohgwatch.phone.BuildConfig
import com.mohgwatch.phone.ui.components.NightTestCard
import com.mohgwatch.phone.ui.navigation.Screen

@Composable
fun SettingsScreen(onNavigate: (Screen) -> Unit) {
    SettingsMenu("Ustawienia", listOf(
        MenuGroup("Cukrzyca", listOf(
            MenuDestination(Screen.SettingsDiabetes, "Glukoza i progi", "Jednostka i progi alarmowe", Icons.Filled.WaterDrop),
            MenuDestination(Screen.SettingsDoses, "Dawki i miejsca wkłuć", "Dzisiejsze dawki i sugerowane miejsca", Icons.Filled.MedicalServices),
            MenuDestination(Screen.SettingsInjections, "Wstrzyknięcia", "Pokrętła, krok pena i kolejka posiłków", Icons.Filled.Vaccines))),
        MenuGroup("Działanie w tle", listOf(
            MenuDestination(Screen.SettingsSync, "Synchronizacja i bateria", "Interwał, gotowość na noc i uprawnienia Androida", Icons.Filled.Sync))),
        MenuGroup("Wygląd", listOf(
            MenuDestination(Screen.SettingsTheme, "Telefon", "Motyw i kolory", Icons.Filled.Palette),
            MenuDestination(Screen.SettingsWidgets, "Widżety", "Kolory widżetów i wartości glukozy", Icons.Filled.Widgets),
            MenuDestination(Screen.SettingsHome, "Karta Główna", "Wykres, zielony zakres, podsumowanie dnia i linie", Icons.Filled.Home),
            MenuDestination(Screen.SettingsStatus, "Status", "Nagłówek i przyciski ekranu Status", Icons.Filled.Dashboard),
            MenuDestination(Screen.SettingsOngoingNotification, "Stałe powiadomienie", "Odczyt w tytule, delta, zegarek i wykres", Icons.Filled.NotificationsActive))),
        MenuGroup("Konto", listOf(
            MenuDestination(Screen.SettingsAccount, "Profil", "Dane pacjenta, źródło danych, konto, eksport i import ustawień", Icons.Filled.Person),
            MenuDestination(Screen.SettingsExport, "Eksport danych", "Automatyczny eksport, przywracanie, raport PDF i pliki CSV", Icons.Filled.Description))),
        MenuGroup("Diagnostyka", listOf(
            MenuDestination(Screen.Diagnostics, "Diagnostyka i testy", "Pomiar nocny, logi, testy i symulacje", Icons.Filled.Science)))
    ), onNavigate, footer = "Wersja v${BuildConfig.VERSION_NAME}", sourceCodeUrl = SOURCE_CODE_URL)
}

@Composable
fun NotificationsMenuScreen(onNavigate: (Screen) -> Unit) {
    SettingsMenu("Powiadomienia", listOf(MenuGroup(null, listOf(
        MenuDestination(Screen.NotificationGlucose, "Alarmy glukozy", "Alarmy, pilny niski cukier i prognoza", Icons.Filled.NotificationsActive),
        MenuDestination(Screen.NotificationHaptics, "Wibracje zegarka", "Niski, wysoki cukier i powrót do zakresu", Icons.Filled.Vibration),
        MenuDestination(Screen.NotificationSounds, "Dźwięki telefonu", "Wybór dźwięków, głośność i opóźnienie", Icons.AutoMirrored.Filled.VolumeUp),
        MenuDestination(Screen.NotificationNight, "Tryb nocny", "Godziny nocy i nocne alarmy telefonu", Icons.Filled.Bedtime),
        MenuDestination(Screen.NotificationConnection, "Brak danych i rozłączenia", "Alarmy utraty połączenia i starych pomiarów", Icons.Filled.WifiOff),
        MenuDestination(Screen.NotificationWrist, "Nadgarstek i wyciszanie", "Zdjęcie zegarka i wyciszanie telefonu", Icons.Filled.Watch),
        MenuDestination(Screen.NotificationReminders, "Przypomnienia", "Insulina bazowa i koniec sensora", Icons.Filled.Alarm)
    ))), onNavigate)
}

/** One place for everything that checks the app: overnight measurement, logs, tests and simulations. */
@Composable
fun DiagnosticsMenuScreen(onBack: () -> Unit, onNavigate: (Screen) -> Unit) {
    SettingsMenu("Diagnostyka i testy", listOf(
        MenuGroup("Diagnostyka", listOf(
            MenuDestination(Screen.Logs, "Logi i diagnostyka", "Historia, kopiowanie raportu i eksport", Icons.AutoMirrored.Filled.List))),
        MenuGroup("Testy i symulacje", listOf(
            MenuDestination(Screen.SettingsTestSounds, "Testy dźwięków telefonu", "Niski, wysoki cukier i rozłączenie: dzień oraz noc", Icons.AutoMirrored.Filled.VolumeUp),
            MenuDestination(Screen.SettingsTestWatch, "Testy zegarka", "Podgląd wzorów wibracji i stan nadgarstka", Icons.Filled.Vibration),
            MenuDestination(Screen.SettingsTestSimulation, "Symulacja pomiarów i Demo", "Własna wartość glukozy lub dane demonstracyjne", Icons.Filled.Science)))
    ), onNavigate, onBack, top = { NightTestCard() })
}

private const val SOURCE_CODE_URL = "https://github.com/matiziompl/MohgWatch"

private data class MenuGroup(val title: String?, val destinations: List<MenuDestination>)
private data class MenuDestination(val screen: Screen, val title: String, val description: String, val icon: ImageVector)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsMenu(title: String, groups: List<MenuGroup>, onNavigate: (Screen) -> Unit, onBack: (() -> Unit)? = null,
                         footer: String? = null, top: (@Composable () -> Unit)? = null, sourceCodeUrl: String? = null) {
    val context = LocalContext.current
    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(title) },
            navigationIcon = {
                if (onBack != null) IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Wstecz")
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
        )
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (top != null) item(key = "top") { top() }
            groups.forEach { group ->
                if (group.title != null) item(key = "group:${group.title}") {
                    Text(group.title.uppercase(), style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(start = 4.dp, top = 12.dp, bottom = 2.dp).semantics { heading() })
                }
                items(group.destinations, key = { it.screen.route }) { destination ->
                    Card(
                        onClick = { onNavigate(destination.screen) },
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                Modifier.size(48.dp).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.1f), RoundedCornerShape(12.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(destination.icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            }
                            Spacer(Modifier.width(16.dp))
                            Column(Modifier.weight(1f)) {
                                Text(destination.title, style = MaterialTheme.typography.titleMedium)
                                Spacer(Modifier.height(4.dp))
                                Text(destination.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Icon(Icons.Filled.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            if (footer != null) {
                item(key = "version") {
                    Text(
                        text = footer,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
                    )
                    if (sourceCodeUrl != null) {
                        TextButton(
                            onClick = {
                                try {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(sourceCodeUrl)))
                                } catch (_: ActivityNotFoundException) {
                                    // No browser installed; nothing else to open.
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Kod źródłowy na GitHubie") }
                    }
                }
            }
        }
    }
}
