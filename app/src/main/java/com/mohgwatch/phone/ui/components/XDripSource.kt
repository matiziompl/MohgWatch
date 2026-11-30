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
import com.mohgwatch.phone.util.tr
import kotlinx.coroutines.launch

/** xDrip+ settings MohgWatch relies on; shown instead of login fields. */
@Composable
fun XDripInstructions() {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(tr("Ustawienia w xDrip+", "Settings in xDrip+"), style = MaterialTheme.typography.titleSmall)
        Text(
            tr("Ustawienia → Ustawienia między aplikacjami (Inter-app settings):", "Settings → Inter-app settings:"),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        listOf(
            tr("„Broadcast locally” — włączone", "“Broadcast locally” — on"),
            tr("„Compatible Broadcast” — włączone", "“Compatible Broadcast” — on"),
            tr("„Identify receiver” — com.mohgwatch", "“Identify receiver” — com.mohgwatch"),
            tr("„xDrip Web Service” — włączone", "“xDrip Web Service” — on"),
            tr("„Open Web Service” — wyłączone", "“Open Web Service” — off")
        ).forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium) }
        Text(
            tr("Każdy odczyt z broadcastu MohgWatch potwierdza w lokalnym Web Service xDrip+ (127.0.0.1). Bez Web Service odczyty nie są przyjmowane. Alarmy w xDrip+ wyłącz, żeby się nie dublowały.",
                "MohgWatch confirms every broadcast reading in the local xDrip+ Web Service (127.0.0.1). Without the Web Service readings are not accepted. Turn off xDrip+ alarms to avoid duplicates."),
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
    val never = tr("nigdy", "never")
    fun time(millis: Long) = if (millis <= 0L) never
        else java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.SHORT, java.text.DateFormat.SHORT).format(java.util.Date(millis))

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(tr("Stan odbioru", "Receiver status"), style = MaterialTheme.typography.titleSmall)
        StatusLine(tr("Ostatni broadcast", "Last broadcast"), time(status.lastBroadcastAt))
        status.lastOutcome?.let { StatusLine(tr("Wynik", "Outcome"), outcomeLabel(it)) }
        StatusLine(tr("Nadawca", "Sender"), when (status.lastSenderCheck) {
            null -> "—"
            XDrip.SenderCheck.VERIFIED -> "${status.lastSender} (${tr("potwierdzony przez Androida", "verified by Android")})"
            XDrip.SenderCheck.UNKNOWN -> tr("Android nie podał nadawcy — potwierdzanie przez Web Service", "Android did not share the sender — confirmed via Web Service")
            XDrip.SenderCheck.FOREIGN -> status.lastSender ?: "—"
        })
        StatusLine(tr("Ostatnie potwierdzenie", "Last confirmation"), time(status.lastConfirmedAt))
        StatusLine(tr("Odrzucone broadcasty", "Rejected broadcasts"), status.rejectedCount.toString())
        StatusLine("Web Service", when (status.webServiceAvailable) {
            null -> tr("nie sprawdzono", "not checked")
            true -> tr("dostępny", "available") + " (${time(status.webServiceCheckedAt)})"
            false -> tr("niedostępny", "unavailable") + " (${time(status.webServiceCheckedAt)})"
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
        ) { Text(if (checking) tr("Sprawdzam…", "Checking…") else tr("Sprawdź Web Service", "Check Web Service")) }
    }
}

@Composable
private fun outcomeLabel(reason: String): String = when (reason) {
    "accepted" -> tr("przyjęty, potwierdzany w Web Service", "accepted, being confirmed in the Web Service")
    "source_inactive" -> tr("pominięty: aktywne źródło to nie xDrip+", "skipped: xDrip+ is not the active source")
    "sync_disabled" -> tr("pominięty: synchronizacja jest wyłączona", "skipped: sync is turned off")
    "foreign_sender" -> tr("odrzucony: wysłała go inna aplikacja", "rejected: sent by another app")
    "settings_error" -> tr("błąd odczytu ustawień (szczegóły w logach)", "settings could not be read (see logs)")
    "timeout", "receiver_error" -> tr("błąd odbiornika (szczegóły w logach)", "receiver error (see logs)")
    else -> tr("odrzucony: niepoprawne dane ($reason)", "rejected: invalid data ($reason)")
}

@Composable
private fun StatusLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(8.dp))
        Text(value, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1.4f))
    }
}
