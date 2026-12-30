package com.mohgwatch.phone.ui.screens

import android.app.Activity
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mohgwatch.core.model.AlarmSoundType
import com.mohgwatch.core.model.DataSource
import com.mohgwatch.core.model.LowPrediction
import com.mohgwatch.core.model.SoundRepeat
import com.mohgwatch.core.model.soundRepeat
import com.mohgwatch.core.model.withSoundRepeat
import com.mohgwatch.core.model.TrendDirection
import com.mohgwatch.core.model.TrendHaptics
import com.mohgwatch.core.model.TrendVibrationPattern
import com.mohgwatch.core.model.UserSettings
import com.mohgwatch.phone.data.SettingsStore
import com.mohgwatch.phone.ui.components.SettingsCard
import com.mohgwatch.phone.ui.components.SettingsPage
import java.time.LocalTime
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

enum class NotificationSettingsSection(val title: String) {
    GLUCOSE("Alarmy glukozy"),
    HAPTICS("Wibracje zegarka"),
    SOUNDS("Dźwięki telefonu"),
    NIGHT("Tryb nocny"),
    CONNECTION("Brak danych i rozłączenia"),
    WRIST("Nadgarstek i wyciszanie"),
    REMINDERS("Przypomnienia")
}

@Composable
fun SettingsNotificationsScreen(
    section: NotificationSettingsSection,
    onBack: () -> Unit = {},
    onChangeThresholds: () -> Unit = {},
    onTestHaptics: () -> Unit = {},
    onTestSounds: () -> Unit = {},
    onOpenDiagnostics: () -> Unit = {},
    onOpenOngoingNotification: () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settingsStore = remember { SettingsStore(context) }
    val dataLayerSender = remember { com.mohgwatch.phone.service.DataLayerSender(context) }
    val settings by settingsStore.settingsFlow.collectAsState(initial = null)

    SettingsPage(title = section.title, onBack = onBack) {
        val currentSettings = settings
        if (currentSettings == null) {
            CircularProgressIndicator()
        } else {
            fun save(syncWithWatch: Boolean = false, change: (UserSettings) -> UserSettings) {
                scope.launch {
                    val updated = settingsStore.update(change)
                    if (syncWithWatch) dataLayerSender.sendSettings(updated)
                }
            }

            val disconnectSoundLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
                if (result.resultCode == Activity.RESULT_OK) {
                    @Suppress("DEPRECATION")
                    val uri = result.data?.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
                    save { it.copy(disconnectSoundUri = uri?.toString()) }
                }
            }
            val lowGlucoseSoundLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
                if (result.resultCode == Activity.RESULT_OK) {
                    @Suppress("DEPRECATION")
                    val uri = result.data?.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
                    save { it.copy(lowGlucoseSoundUri = uri?.toString()) }
                }
            }
            val highGlucoseSoundLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
                if (result.resultCode == Activity.RESULT_OK) {
                    @Suppress("DEPRECATION")
                    val uri = result.data?.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
                    save { it.copy(highGlucoseSoundUri = uri?.toString()) }
                }
            }

            when (section) {
                NotificationSettingsSection.GLUCOSE -> {
                    SettingsCard {
                        NotificationToggle(
                            title = "Alarmy poza zakresem",
                            description = "Włącz alarmy telefonu i zegarka po przekroczeniu progów z Ustawienia → Glukoza i progi.",
                            checked = currentSettings.notifyOutOfRange,
                            onCheckedChange = { checked -> save(syncWithWatch = true) { it.copy(notifyOutOfRange = checked) } }
                        )
                        HorizontalDivider(Modifier.padding(vertical = 16.dp))
                        NotificationToggle(
                            title = "Zwykłe powiadomienia na zegarku",
                            description = "Wyświetlaj powiadomienie z odczytem glukozy na zegarku. Wibracje można ustawić osobno.",
                            checked = currentSettings.watchNotifyOutOfRange,
                            onCheckedChange = { checked -> save(syncWithWatch = true) { it.copy(watchNotifyOutOfRange = checked) } }
                        )
                        Spacer(Modifier.height(16.dp))
                        OutlinedButton(onClick = onChangeThresholds, modifier = Modifier.fillMaxWidth()) {
                            Text("Zmień progi")
                        }
                    }
                    if (currentSettings.notifyOutOfRange) {
                        SettingsCard {
                            NotificationToggle(
                                title = "Pilny niski cukier",
                                description = "Dodatkowy alarm przy bardzo niskim cukrze. Działa także podczas wyciszenia z ekranu Status i powtarza się, dopóki cukier nie wzrośnie. „Pomiń” przerywa dźwięk tylko do następnej powtórki.",
                                checked = currentSettings.urgentLowEnabled,
                                onCheckedChange = { checked -> save { it.copy(urgentLowEnabled = checked) } }
                            )
                            if (currentSettings.urgentLowEnabled) {
                                Spacer(Modifier.height(16.dp))
                                MgDlField("Alarm poniżej", currentSettings.urgentLowMgDl, UserSettings.URGENT_LOW_RANGE,
                                    Modifier.fillMaxWidth()) { value -> save { it.copy(urgentLowMgDl = value) } }
                                Spacer(Modifier.height(16.dp))
                                var repeat by remember(currentSettings.urgentLowRepeatMinutes) {
                                    mutableIntStateOf(currentSettings.urgentLowRepeatMinutes)
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text("Powtarzaj co", modifier = Modifier.weight(1f))
                                    Text("$repeat min", fontWeight = FontWeight.Bold)
                                }
                                Slider(value = repeat.toFloat(), onValueChange = { repeat = it.roundToInt() },
                                    onValueChangeFinished = { save { it.copy(urgentLowRepeatMinutes = repeat) } },
                                    valueRange = UserSettings.URGENT_LOW_REPEAT_RANGE.first.toFloat()..UserSettings.URGENT_LOW_REPEAT_RANGE.last.toFloat(),
                                    steps = UserSettings.URGENT_LOW_REPEAT_RANGE.last - UserSettings.URGENT_LOW_REPEAT_RANGE.first - 1)
                            }
                        }
                        SettingsCard {
                            NotificationToggle(
                                title = "Prognoza niskiego cukru",
                                description = "Zwykłe powiadomienie, gdy przy obecnym tempie cukier spadnie poniżej progu niskiego cukru w ciągu ${LowPrediction.HORIZON_MINUTES} min. Najwyżej raz na pół godziny. To szacunek z ostatnich 15 min, a nie prognoza sensora.",
                                checked = currentSettings.predictLowEnabled,
                                onCheckedChange = { checked -> save { it.copy(predictLowEnabled = checked) } }
                            )
                        }
                    }
                }

                NotificationSettingsSection.HAPTICS -> {
                    SettingsCard {
                        Text(
                            "Wibracje uruchamia wejście poniżej lub powyżej progów alarmowych z Ustawienia → Glukoza i progi. Wartości równe progom są w zakresie. Sama zmiana strzałki nie wibruje. Mocne i długie wzory używają maksymalnej siły silnika.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (!currentSettings.notifyOutOfRange) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "Niski i wysoki cukier nie wibrują, gdy „Alarmy poza zakresem” są wyłączone. Ich indywidualne ustawienia pozostają zapisane.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    TrendDirection.entries.forEach { direction ->
                        SettingsCard {
                            val enabled = when (direction) {
                                TrendDirection.RISING -> currentSettings.alertHighHapticEnabled
                                TrendDirection.FALLING -> currentSettings.alertLowHapticEnabled
                                TrendDirection.STABLE -> currentSettings.trendStableEnabled
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(direction.label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                                Switch(checked = enabled, onCheckedChange = { checked ->
                                    save(syncWithWatch = true) {
                                        when (direction) {
                                            TrendDirection.RISING -> it.copy(alertHighHapticEnabled = checked)
                                            TrendDirection.FALLING -> it.copy(alertLowHapticEnabled = checked)
                                            TrendDirection.STABLE -> it.copy(trendStableEnabled = checked)
                                        }
                                    }
                                })
                            }
                            TrendVibrationPattern.entries.forEach { pattern ->
                                val selected = TrendHaptics.patternFor(currentSettings, direction) == pattern
                                Row(
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(
                                        selected = selected,
                                        enabled = enabled || direction != TrendDirection.STABLE,
                                        role = Role.RadioButton,
                                        onClick = {
                                            save(syncWithWatch = true) {
                                                when (direction) {
                                                    TrendDirection.RISING -> it.copy(trendRisingPattern = pattern)
                                                    TrendDirection.FALLING -> it.copy(trendFallingPattern = pattern)
                                                    TrendDirection.STABLE -> it.copy(trendStablePattern = pattern)
                                                }
                                            }
                                        }
                                    ),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    RadioButton(
                                        selected = selected,
                                        enabled = enabled || direction != TrendDirection.STABLE,
                                        onClick = null
                                    )
                                    Text(pattern.label, style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                    }
                    SettingsCard {
                        Text(
                            "Dotychczasowy wzór „Spada” oznacza niski cukier, „Rośnie” wysoki, a „Stabilnie” powrót do zakresu. Powrót do zakresu jest opcjonalny i nie przerywa trwającego alarmu.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(16.dp))
                        OutlinedButton(onClick = onTestHaptics, modifier = Modifier.fillMaxWidth()) {
                            Text("Testuj wibracje")
                        }
                    }
                }

                NotificationSettingsSection.SOUNDS -> {
                    if (currentSettings.notifyOutOfRange) {
                        SettingsCard {
                            SoundPickerButton("Wybierz dźwięk dla niskiego cukru") {
                                launchRingtonePicker(lowGlucoseSoundLauncher, currentSettings.lowGlucoseSoundUri)
                            }
                            SoundRepeatControl(AlarmSoundType.LOW, currentSettings) { save(change = it) }
                        }
                        SettingsCard {
                            SoundPickerButton("Wybierz dźwięk dla wysokiego cukru") {
                                launchRingtonePicker(highGlucoseSoundLauncher, currentSettings.highGlucoseSoundUri)
                            }
                            SoundRepeatControl(AlarmSoundType.HIGH, currentSettings) { save(change = it) }
                        }
                    } else {
                        SettingsCard {
                            Text("Wybór dźwięków glukozy jest dostępny po włączeniu „Alarmy poza zakresem”.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    if (currentSettings.notifyDisconnect) {
                        SettingsCard {
                            SoundPickerButton("Wybierz dźwięk rozłączenia") {
                                launchRingtonePicker(disconnectSoundLauncher, currentSettings.disconnectSoundUri)
                            }
                            SoundRepeatControl(AlarmSoundType.DISCONNECT, currentSettings) { save(change = it) }
                        }
                    }
                    Text("Powtarzanie dotyczy jednego alarmu: dźwięk gra kolejno do wybranej liczby odtworzeń albo do upływu czasu, najdłużej ${SoundRepeat.MAX_SECONDS / 60} min. Przerywają go „Przerwij wszystkie alerty”, wyciszenie, „Pomiń”, przycisk na zegarku oraz założenie zegarka, jeśli wtedy telefon ma milczeć. Testy dźwięków używają tych ustawień.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    SettingsCard {
                        var volume by remember(currentSettings.notificationVolume) {
                            mutableFloatStateOf(currentSettings.notificationVolume)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Głośność dzienna", modifier = Modifier.weight(1f))
                            Text("${(volume * 100).roundToInt()}%", fontWeight = FontWeight.Bold)
                        }
                        Slider(value = volume, onValueChange = { volume = it },
                            onValueChangeFinished = { save { it.copy(notificationVolume = volume) } },
                            valueRange = 0f..1f, steps = 99)
                    }
                    SettingsCard {
                        Text("Opóźnienie głośnego alarmu", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(8.dp))
                        Text("Czas po którym aplikacja zagra głośny alarm, jeśli nie pominiesz cichego powiadomienia.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        var delaySeconds by remember(currentSettings.notificationSoundDelaySeconds) {
                            mutableIntStateOf(currentSettings.notificationSoundDelaySeconds)
                        }
                        Spacer(Modifier.height(16.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Opóźnienie:", modifier = Modifier.weight(1f))
                            Text("$delaySeconds s", fontWeight = FontWeight.Bold)
                        }
                        Slider(value = delaySeconds.toFloat(), onValueChange = { delaySeconds = it.roundToInt() },
                            onValueChangeFinished = { save { it.copy(notificationSoundDelaySeconds = delaySeconds) } },
                            valueRange = 0f..30f, steps = 29)
                        Spacer(Modifier.height(16.dp))
                        OutlinedButton(onClick = onTestSounds, modifier = Modifier.fillMaxWidth()) {
                            Text("Testuj dźwięki")
                        }
                    }
                }

                NotificationSettingsSection.NIGHT -> {
                    SettingsCard {
                        NotificationToggle("Tryb nocny głośności", checked = currentSettings.nightModeEnabled,
                            onCheckedChange = { checked -> save { it.copy(nightModeEnabled = checked) } })
                        if (currentSettings.nightModeEnabled) {
                            /** Which end is being picked: true is "Od", false is "Do", null is none. */
                            var pickingStart by remember { mutableStateOf<Boolean?>(null) }
                            pickingStart?.let { start ->
                                val shown = LocalTime.parse(if (start) currentSettings.nightStartTime else currentSettings.nightEndTime)
                                TimePickDialog(shown.hour, shown.minute, onDismiss = { pickingStart = null }) { hour, minute ->
                                    pickingStart = null
                                    val time = LocalTime.of(hour, minute).toString()
                                    save { if (start) it.copy(nightStartTime = time) else it.copy(nightEndTime = time) }
                                }
                            }
                            Spacer(Modifier.height(16.dp))
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                TapField(currentSettings.nightStartTime, "Od", null, Modifier.weight(1f)) { pickingStart = true }
                                TapField(currentSettings.nightEndTime, "Do", null, Modifier.weight(1f)) { pickingStart = false }
                            }
                            Spacer(Modifier.height(24.dp))
                            var nightVolume by remember(currentSettings.nightNotificationVolume) {
                                mutableFloatStateOf(currentSettings.nightNotificationVolume)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Głośność nocna", modifier = Modifier.weight(1f))
                                Text("${(nightVolume * 100).roundToInt()}%", fontWeight = FontWeight.Bold)
                            }
                            Slider(value = nightVolume, onValueChange = { nightVolume = it },
                                onValueChangeFinished = { save { it.copy(nightNotificationVolume = nightVolume) } },
                                valueRange = 0f..1f, steps = 99)
                        }
                    }
                    if (currentSettings.nightModeEnabled) {
                        SettingsCard {
                            NotificationToggle(
                                title = "Zwykłe powiadomienia telefonu w nocy",
                                description = "Odtwarzaj alerty telefonu w czasie nocy nawet wtedy, gdy zegarek jest założony na ręku (pomija wyciszanie przez zegarek).",
                                checked = currentSettings.nightPhoneNotificationsEnabled,
                                onCheckedChange = { checked -> save { it.copy(nightPhoneNotificationsEnabled = checked) } }
                            )
                        }
                    }
                }

                NotificationSettingsSection.CONNECTION -> {
                    SettingsCard {
                        NotificationToggle(
                            title = "Rozłączenie / Błędy sieci",
                            description = "Informacja o braku nowych odczytów. Dźwięk respektuje ustawienia „Nadgarstek i wyciszanie”, tak jak alarmy glukozy. Szczegóły błędów pozostają w diagnostyce.",
                            checked = currentSettings.notifyDisconnect,
                            onCheckedChange = { checked -> save { it.copy(notifyDisconnect = checked) } }
                        )
                    }
                    SettingsCard {
                        // Each source keeps its own limit, so tuning xDrip+ never changes the LibreLinkUp value.
                        val xdrip = currentSettings.dataSource == DataSource.XDRIP
                        var staleMinutes by remember(currentSettings.activeStaleDataMinutes, xdrip) {
                            mutableFloatStateOf(currentSettings.activeStaleDataMinutes.toFloat())
                        }
                        Text("Dane przeterminowane po: ${staleMinutes.roundToInt()} min (${currentSettings.dataSource.displayName})", style = MaterialTheme.typography.titleMedium)
                        Slider(
                            value = staleMinutes,
                            onValueChange = { staleMinutes = it },
                            onValueChangeFinished = {
                                val minutes = staleMinutes.roundToInt().coerceIn(1, 60)
                                save(syncWithWatch = true) { if (xdrip) it.copy(xdripStaleDataMinutes = minutes) else it.copy(staleDataMinutes = minutes) }
                            },
                            valueRange = 1f..60f,
                            steps = 58
                        )
                        Text(
                            "Po tym czasie komplikacje zegarka pokazują - -. Ten sam limit obowiązuje dla aktualności pomiarów i alarmu braku danych. Każde źródło ma własny limit; dla xDrip+ domyślnie 15 min, bo G7 wysyła odczyt co 5 min.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        HorizontalDivider(Modifier.padding(vertical = 16.dp))
                        NotificationToggle(
                            title = "Brak nowych danych na zegarku",
                            description = "Powiadom na zegarku po upływie wybranego limitu aktualności. Zegarek sprawdza to także bez telefonu.",
                            checked = currentSettings.notifyStaleDataWatch,
                            onCheckedChange = { checked -> save(syncWithWatch = true) { it.copy(notifyStaleDataWatch = checked) } }
                        )
                        Spacer(Modifier.height(16.dp))
                        OutlinedButton(onClick = onOpenDiagnostics, modifier = Modifier.fillMaxWidth()) {
                            Text("Otwórz diagnostykę")
                        }
                    }
                }

                NotificationSettingsSection.REMINDERS -> {
                    SettingsCard {
                        NotificationToggle(
                            title = "Insulina bazowa",
                            description = "Przypomnij, gdy o wybranej godzinie w dzienniku nie ma dawki bazowej z ostatnich 12 godzin.",
                            checked = currentSettings.basalReminderEnabled,
                            onCheckedChange = { checked -> save { it.copy(basalReminderEnabled = checked) } }
                        )
                        if (currentSettings.basalReminderEnabled) {
                            var picking by remember { mutableStateOf(false) }
                            if (picking) {
                                val shown = LocalTime.parse(currentSettings.basalReminderTime)
                                TimePickDialog(shown.hour, shown.minute, onDismiss = { picking = false }) { hour, minute ->
                                    picking = false
                                    save { it.copy(basalReminderTime = LocalTime.of(hour, minute).toString()) }
                                }
                            }
                            Spacer(Modifier.height(16.dp))
                            TapField(currentSettings.basalReminderTime, "Godzina", null) { picking = true }
                        }
                    }
                    SettingsCard {
                        NotificationToggle(
                            title = "Koniec sensora",
                            description = "Przypomnij dzień i 2 godziny przed końcem. Działa dla xDrip+, gdy w Ustawienia → Profil wpisana jest data założenia lub zakończenia sensora.",
                            checked = currentSettings.sensorEndReminderEnabled,
                            onCheckedChange = { checked -> save { it.copy(sensorEndReminderEnabled = checked) } }
                        )
                    }
                    Text("Przypomnienia działają, gdy włączona jest synchronizacja, i mogą przyjść kilka minut po czasie.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }

                NotificationSettingsSection.WRIST -> {
                    SettingsCard {
                        Text("Stałe powiadomienie", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Status zegarka, źródło danych i pozostałe opcje stałego powiadomienia są teraz w Wygląd → Stałe powiadomienie.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(8.dp))
                        OutlinedButton(onClick = onOpenOngoingNotification) {
                            Text("Otwórz ustawienia powiadomienia")
                        }
                    }
                    SettingsCard {
                        val watchWristEnabled = currentSettings.watchWristNotifyMode != "none"
                        NotificationToggle(
                            title = "Powiadomienia na zegarku o zdjęciu z ręki",
                            description = "Wysyłaj powiadomienie na zegarek informujące o zdjęciu zegarka z ręki.",
                            checked = watchWristEnabled,
                            onCheckedChange = { checked -> save(syncWithWatch = true) { it.copy(watchWristNotifyMode = if (checked) "both" else "none") } }
                        )
                        if (watchWristEnabled) {
                            Spacer(Modifier.height(8.dp))
                            // Wrap the two choices vertically so long labels fit at larger font sizes.
                            listOf("both" to "Założenie i zdjęcie", "off_only" to "Tylko zdjęcie").forEach { (mode, label) ->
                                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(
                                    selected = currentSettings.watchWristNotifyMode == mode,
                                    role = Role.RadioButton,
                                    onClick = { save(syncWithWatch = true) { it.copy(watchWristNotifyMode = mode) } }
                                ), verticalAlignment = Alignment.CenterVertically) {
                                    RadioButton(selected = currentSettings.watchWristNotifyMode == mode, onClick = null)
                                    Text(label)
                                }
                            }
                        }
                    }
                    SettingsCard {
                        NotificationToggle(
                            title = "Wycisz telefon przy obecności zegarka",
                            description = "Telefon milczy tylko wtedy, gdy zegarek jest połączony, założony na ręku i potwierdzi wibrację tego alarmu. W przeciwnym razie telefon zadzwoni.",
                            checked = currentSettings.mutePhoneWhenWatchConnected,
                            onCheckedChange = { checked -> save { it.copy(mutePhoneWhenWatchConnected = checked) } }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NotificationToggle(
    title: String,
    description: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (description != null) {
                Text(description, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

/** Repetition of one alarm sound: whole plays or a looping duration (the last play may be cut short). */
@Composable
private fun SoundRepeatControl(type: AlarmSoundType, settings: UserSettings, onChange: ((UserSettings) -> UserSettings) -> Unit) {
    val repeat = settings.soundRepeat(type)
    Column(Modifier.fillMaxWidth().padding(top = 8.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(SoundRepeat.COUNT to "Liczba odtworzeń", SoundRepeat.DURATION to "Czas trwania").forEach { (mode, label) ->
                FilterChip(
                    selected = repeat.mode == mode,
                    onClick = { onChange { it.withSoundRepeat(type, it.soundRepeat(type).copy(mode = mode)) } },
                    label = { Text(label) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
        if (repeat.isDuration) {
            var seconds by remember(repeat.seconds) { mutableFloatStateOf(repeat.seconds.toFloat()) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Graj przez", modifier = Modifier.weight(1f))
                Text("${seconds.roundToInt()} s", fontWeight = FontWeight.Bold)
            }
            Slider(value = seconds, onValueChange = { seconds = it },
                onValueChangeFinished = { onChange { it.withSoundRepeat(type, it.soundRepeat(type).copy(seconds = seconds.roundToInt())) } },
                valueRange = SoundRepeat.MIN_SECONDS.toFloat()..SoundRepeat.MAX_SECONDS.toFloat(),
                steps = (SoundRepeat.MAX_SECONDS - SoundRepeat.MIN_SECONDS) / SoundRepeat.SECONDS_STEP - 1)
        } else {
            var count by remember(repeat.count) { mutableFloatStateOf(repeat.count.toFloat()) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Odtworzenia pliku", modifier = Modifier.weight(1f))
                Text("${count.roundToInt()}×", fontWeight = FontWeight.Bold)
            }
            Slider(value = count, onValueChange = { count = it },
                onValueChangeFinished = { onChange { it.withSoundRepeat(type, it.soundRepeat(type).copy(count = count.roundToInt())) } },
                valueRange = SoundRepeat.MIN_COUNT.toFloat()..SoundRepeat.MAX_COUNT.toFloat(),
                steps = SoundRepeat.MAX_COUNT - SoundRepeat.MIN_COUNT - 1)
        }
    }
}

@Composable
private fun SoundPickerButton(label: String, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Icon(Icons.Filled.MusicNote, null)
        Spacer(Modifier.width(8.dp))
        Text(label)
    }
}

private fun launchRingtonePicker(launcher: ActivityResultLauncher<Intent>, existingUri: String?) {
    val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
        putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_NOTIFICATION or RingtoneManager.TYPE_ALARM)
        putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
        putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
        existingUri?.let { putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, Uri.parse(it)) }
    }
    launcher.launch(intent)
}
