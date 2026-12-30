package com.mohgwatch.phone.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.mohgwatch.core.api.XDrip
import com.mohgwatch.core.api.XDripWebService
import com.mohgwatch.phone.data.XDripStatusStore
import kotlinx.coroutines.launch

/** xDrip+ settings MohgWatch relies on; shown instead of login fields. */
@Composable
fun XDripInstructions() {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Ustawienia w xDrip+", style = MaterialTheme.typography.titleSmall)
        Text(
            "Ustawienia → Ustawienia między aplikacjami (Inter-app settings):",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        listOf(
            "„Broadcast locally” — włączone",
            "„Compatible Broadcast” — włączone",
            "„Identify receiver” — com.mohgwatch",
            "„xDrip Web Service” — włączone",
            "„Open Web Service” — wyłączone"
        ).forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium) }
        Text(
            "Każdy odczyt z broadcastu MohgWatch potwierdza w lokalnym Web Service xDrip+ (127.0.0.1). Bez Web Service odczyty nie są przyjmowane. Alarmy w xDrip+ wyłącz, żeby się nie dublowały.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/** Live receiver status so the setup can be checked on the phone. */
@Composable
fun XDripStatusPanel() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val status by remember(context) { XDripStatusStore.observe(context) }.collectAsState(initial = XDripStatusStore.Status())
    var checking by remember { mutableStateOf(false) }
    val never = "nigdy"
    fun time(millis: Long) = if (millis <= 0L) never
        else java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT, java.text.DateFormat.SHORT).format(java.util.Date(millis))

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Stan odbioru", style = MaterialTheme.typography.titleSmall)
        StatusLine("Ostatni broadcast", time(status.lastBroadcastAt))
        status.lastOutcome?.let { StatusLine("Wynik", outcomeLabel(it)) }
        StatusLine("Nadawca", when (status.lastSenderCheck) {
            null -> "—"
            XDrip.SenderCheck.VERIFIED -> "${status.lastSender} (potwierdzony przez Androida)"
            XDrip.SenderCheck.UNKNOWN -> "Android nie podał nadawcy — potwierdzanie przez Web Service"
            XDrip.SenderCheck.FOREIGN -> status.lastSender ?: "—"
        })
        StatusLine("Ostatnie potwierdzenie", time(status.lastConfirmedAt))
        StatusLine("Odrzucone broadcasty", status.rejectedCount.toString())
        StatusLine("Web Service", when (status.webServiceAvailable) {
            null -> "nie sprawdzono"
            true -> "dostępny (${time(status.webServiceCheckedAt)})"
            false -> "niedostępny (${time(status.webServiceCheckedAt)})"
        })
        OutlinedButton(
            enabled = !checking,
            onClick = {
                checking = true
                scope.launch {
                    val ok = XDripWebService().readings(XDrip.LATEST_URL) != null
                    XDripStatusStore.recordWebService(context, ok)
                    checking = false
                }
            },
            modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }
        ) { Text(if (checking) "Sprawdzam…" else "Sprawdź Web Service") }
    }
}

@Composable
private fun outcomeLabel(reason: String): String = when (reason) {
    "accepted" -> "przyjęty, potwierdzany w Web Service"
    "source_inactive" -> "pominięty: aktywne źródło to nie xDrip+"
    "sync_disabled" -> "pominięty: synchronizacja jest wyłączona"
    "foreign_sender" -> "odrzucony: wysłała go inna aplikacja"
    "settings_error" -> "błąd odczytu ustawień (szczegóły w logach)"
    "timeout", "receiver_error" -> "błąd odbiornika (szczegóły w logach)"
    else -> "odrzucony: niepoprawne dane ($reason)"
}

@Composable
private fun StatusLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(8.dp))
        Text(value, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1.4f))
    }
}
