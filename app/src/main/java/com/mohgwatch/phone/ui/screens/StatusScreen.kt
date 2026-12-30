package com.mohgwatch.phone.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.mohgwatch.core.util.GlucoseFormatter
import com.mohgwatch.phone.ui.components.DaySummaryCard
import com.mohgwatch.phone.ui.components.rememberDaySummary
import com.mohgwatch.phone.data.CredentialStore
import com.mohgwatch.phone.data.NightTestManager
import com.mohgwatch.phone.data.ReadinessIssue
import com.mohgwatch.phone.data.SettingsStore
import com.mohgwatch.phone.service.DataLayerSender
import com.mohgwatch.phone.service.GlucoseSyncService
import com.mohgwatch.phone.service.GlucoseSyncState
import com.mohgwatch.phone.ui.components.StatusStrip
import com.mohgwatch.phone.ui.components.nightTestTime
import com.mohgwatch.phone.ui.components.rememberNightReadiness
import com.mohgwatch.phone.ui.navigation.Screen
import com.mohgwatch.phone.ui.theme.*
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatusScreen(onNavigate: (Screen) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val nightTests = remember(context) { NightTestManager.get(context) }
    val nightTest by nightTests.state.collectAsState()
    val readiness = rememberNightReadiness()
    var refreshing by remember { mutableStateOf(false) }
    val snoozeUntil by remember(context) { com.mohgwatch.phone.service.AlertSnooze.until(context) }.collectAsState()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(snoozeUntil) {
        // Tick only while a snooze runs, so the button returns on time.
        while (true) {
            now = System.currentTimeMillis()
            if (now >= (snoozeUntil ?: 0L)) break
            kotlinx.coroutines.delay(15_000L)
        }
    }
    val snoozeActive = com.mohgwatch.phone.service.AlertSnoozePolicy.isActive(snoozeUntil ?: 0L, now)
    val settingsStore = remember { SettingsStore(context) }
    val credentialStore = remember { CredentialStore(context) }
    val settings by settingsStore.settingsFlow.collectAsState(initial = com.mohgwatch.core.model.UserSettings())

    val liveReading by GlucoseSyncState.latestReading.collectAsState()
    val testReading by GlucoseSyncState.testReading.collectAsState()
    val syncStatusText by GlucoseSyncState.syncStatusText.collectAsState()
    val isSyncing by GlucoseSyncState.isSyncing.collectAsState()
    val lastError by GlucoseSyncState.lastError.collectAsState()
    val lastSyncTs by GlucoseSyncState.lastSyncTimestamp.collectAsState()
    val watchConnected by GlucoseSyncState.watchConnected.collectAsState()

    var credentialsPresent by remember { mutableStateOf(false) }

    LaunchedEffect(settings.dataSource) {
        credentialsPresent = credentialStore.isReady(settings.dataSource)
    }
    // The sync cycle keeps this current later; opening the screen must not show an answer from minutes ago.
    LifecycleResumeEffect(Unit) {
        val check = scope.launch { GlucoseSyncState.watchConnected.value = DataLayerSender(context).isWatchConnected() }
        onPauseOrDispose { check.cancel() }
    }
    LaunchedEffect(refreshing) {
        if (!refreshing) return@LaunchedEffect
        val syncBefore = GlucoseSyncState.lastSyncTimestamp.value
        val errorBefore = GlucoseSyncState.lastError.value
        GlucoseSyncService.refreshNow(context)
        // Stop the indicator on the next result, success or a new error; never spin forever.
        withTimeoutOrNull(20_000L) {
            combine(GlucoseSyncState.lastSyncTimestamp, GlucoseSyncState.lastError) { sync, error -> sync to error }
                .first { (sync, error) -> sync != syncBefore || (error != null && error != errorBefore) }
        }
        refreshing = false
    }


    // Refresh only fetches; it must never re-enable a sync the user turned off.
    PullToRefreshBox(isRefreshing = refreshing, modifier = Modifier.fillMaxSize(),
        onRefresh = { if (settings.isSyncEnabled && credentialsPresent) refreshing = true }) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (!settings.hideStatusHeader) {
            Text(
                "Status Glukozy",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(modifier = Modifier.height(20.dp))
        }

        nightTest.activeRun?.let { run ->
            StatusStrip(
                "Pomiar nocny trwa od ${nightTestTime(run.startedAtMillis)}",
                "Zakończ", warning = false
            ) { scope.launch { nightTests.stop() } }
            Spacer(modifier = Modifier.height(16.dp))
        }
        if (readiness.issues.isNotEmpty() && settings.isSyncEnabled && credentialsPresent) {
            StatusStrip(
                if (ReadinessIssue.NIGHT_OUTAGE in readiness.issues) "W nocy nie było internetu"
                else "Telefon nie jest gotowy na noc",
                "Sprawdź", warning = true
            ) { onNavigate(Screen.SettingsSync) }
            Spacer(modifier = Modifier.height(16.dp))
        }

        // Glucose display card (Card 1)
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    if (testReading != null) "TEST: dane testowe, to nie jest prawdziwy pomiar"
                    else if (settings.showSourceOnStatus) "Ostatni odczyt z ${settings.dataSource.displayName}"
                    else "Ostatni odczyt",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (testReading != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(12.dp))

                val reading = testReading ?: liveReading
                if (reading != null) {
                    val valueStr = GlucoseFormatter.format(reading.value, settings.unit)
                    val rangeColor = when {
                        reading.value < settings.lowThreshold -> GlucoseLow
                        reading.value > settings.veryHighThreshold -> GlucoseVeryHigh
                        reading.value > settings.highThreshold -> GlucoseHigh
                        else -> MaterialTheme.colorScheme.primary
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Text(
                            valueStr,
                            fontSize = 60.sp,
                            fontWeight = FontWeight.Bold,
                            color = rangeColor
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            reading.trendArrow.symbol,
                            fontSize = 48.sp,
                            fontWeight = FontWeight.Bold,
                            color = rangeColor
                        )
                        SensorRemaining(settings, Modifier.padding(start = 20.dp))
                    }

                    Text(
                        settings.unit.label,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        GlucoseFormatter.formatMinutesAgo(reading.getMinutesAgo()),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.outline
                    )
                } else {
                    Text(
                        "---",
                        fontSize = 64.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.outline
                    )
                    Text(
                        settings.unit.label,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        syncStatusText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (lastError != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outline,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }

        if (settings.daySummaryOnStatus) {
            val today = java.time.LocalDate.now(com.mohgwatch.phone.data.history.HistoryCsv.POLAND)
            rememberDaySummary(today, settings).value?.let {
                Spacer(modifier = Modifier.height(16.dp))
                DaySummaryCard(it, settings)
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Connection status.
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                if (!credentialsPresent) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(ErrorRed.copy(alpha = 0.15f), RoundedCornerShape(8.dp))
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Filled.Warning, null, tint = ErrorRed)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            "Brak danych logowania. Otwórz Ustawienia → Profil.",
                            color = ErrorRed,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Spacer(modifier = Modifier.height(16.dp))
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(if (isSyncing) SuccessGreen else MaterialTheme.colorScheme.error)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        if (isSyncing) "Usługa w tle aktywna" else "Usługa w tle zatrzymana",
                        color = MaterialTheme.colorScheme.onSurface,
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        Icons.Filled.Sync,
                        null,
                        modifier = Modifier.size(24.dp),
                        tint = if (isSyncing) SuccessGreen else MaterialTheme.colorScheme.outline
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    "Status: $syncStatusText",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (lastError != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (lastSyncTs > 0) {
                    Spacer(modifier = Modifier.height(2.dp))
                    val mins = (System.currentTimeMillis() - lastSyncTs) / 60_000
                    Text(
                        "Ostatnia udana próba: ${GlucoseFormatter.formatMinutesAgo(mins)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.outline
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                Spacer(modifier = Modifier.height(16.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.Watch, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(10.dp))
                    Text("Zegarek", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                    Text(
                        when (watchConnected) {
                            true -> "Połączony"
                            false -> "Niepołączony"
                            null -> "Sprawdzam…"
                        },
                        color = if (watchConnected == true) SuccessGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                
            }
        }

        if (settings.showInjectionSites) {
            Spacer(modifier = Modifier.height(16.dp))
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    val sites = com.mohgwatch.core.util.InjectionSiteHelper.getSiteName(
                        com.mohgwatch.core.util.InjectionSiteHelper.getTodayCycleIndex()
                    )
                    Text(
                        text = "Dzisiejsze miejsca zastrzyków:",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = sites,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
        if (snoozeActive) {
            FilledTonalButton(
                onClick = { GlucoseSyncService.cancelSnooze(context) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                shape = RoundedCornerShape(8.dp),
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                )
            ) {
                Icon(Icons.Filled.NotificationsOff, null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Wyciszone do ${nightTestTime(snoozeUntil ?: 0L)} · Wyłącz wyciszenie")
            }
            Spacer(modifier = Modifier.height(8.dp))
        } else if (settings.alertSnoozeMinutes > 0) {
            FilledTonalButton(
                onClick = { GlucoseSyncService.snoozeAlerts(context, settings.alertSnoozeMinutes) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                shape = RoundedCornerShape(8.dp)
            ) {
                Icon(Icons.Filled.NotificationsPaused, null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Wycisz powiadomienia na ${settings.alertSnoozeMinutes} min")
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
        if (!settings.hideClearAlertsButton) Button(
            onClick = { GlucoseSyncService.clearNotifications(context) },
            modifier = Modifier.fillMaxWidth().height(40.dp),
            contentPadding = PaddingValues(0.dp),
            shape = RoundedCornerShape(8.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, androidx.compose.ui.graphics.Color.DarkGray),
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
        ) {
            Text("Przerwij wszystkie alerty", fontSize = 16.sp)
        }
    }
    }
}
