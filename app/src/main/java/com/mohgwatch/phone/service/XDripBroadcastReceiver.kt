package com.mohgwatch.phone.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.ContextCompat
import com.mohgwatch.core.api.XDrip
import com.mohgwatch.phone.data.Diagnostics
import com.mohgwatch.phone.data.SettingsStore
import com.mohgwatch.phone.data.XDripStatusStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

/**
 * Manifest receiver for xDrip+ "Broadcast locally". With "Identify receiver" = com.mohgwatch the broadcast
 * is explicit, so it also arrives after the process was killed or frozen.
 */
class XDripBroadcastReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        if (intent.action != XDrip.ACTION_BG_ESTIMATE) {
            safeRecord(app, "XDRIP_BROADCAST_IGNORED", "reason=unexpected_action action=${intent.action}")
            return
        }
        val extras = intent.extras
        val broadcast = XDripBroadcast(
            mgdl = extras?.takeIf { it.containsKey(XDrip.EXTRA_BG_ESTIMATE) }?.getDouble(XDrip.EXTRA_BG_ESTIMATE),
            time = extras?.takeIf { it.containsKey(XDrip.EXTRA_TIME) }?.getLong(XDrip.EXTRA_TIME),
            slope = extras?.getString(XDrip.EXTRA_SLOPE_NAME),
            sender = if (Build.VERSION.SDK_INT >= 34) sentFromPackage else null,
            receivedAt = System.currentTimeMillis()
        )
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val handler = XDripBroadcastHandler(
                    status = StoreSink(app),
                    settings = { SettingsStore(app).getSettings() },
                    diagnostics = { event, details -> Diagnostics.record(app, event, details) },
                    accept = { reading, verified -> GlucoseSyncService.xdripConfirmer.offer(reading, verified) }
                )
                val outcome = withTimeout(8_000L) { handler.handle(broadcast) }
                if (outcome == XDripBroadcastHandler.OUTCOME_ACCEPTED) startService(app)
            } catch (timeout: TimeoutCancellationException) {
                XDripStatusStore.recordOutcome(app, "timeout", rejected = true)
                safeRecord(app, "XDRIP_RECEIVER_TIMEOUT", "limitMs=8000")
            } catch (error: Exception) {
                runCatching { XDripStatusStore.recordOutcome(app, "receiver_error", rejected = true) }
                safeRecord(app, "XDRIP_RECEIVER_ERROR", Diagnostics.error(error))
            } finally {
                pending.finish()
            }
        }
    }

    private class StoreSink(private val app: Context) : XDripBroadcastHandler.StatusSink {
        override fun received(check: XDrip.SenderCheck, sender: String?, at: Long) =
            XDripStatusStore.recordBroadcast(app, check, sender, at)
        override fun outcome(reason: String, rejected: Boolean) = XDripStatusStore.recordOutcome(app, reason, rejected)
    }

    private fun safeRecord(app: Context, event: String, details: String) {
        runCatching { Diagnostics.record(app, event, details) }
    }

    private fun startService(app: Context) {
        try {
            ContextCompat.startForegroundService(app,
                Intent(app, GlucoseSyncService::class.java).setAction(GlucoseSyncService.ACTION_XDRIP_READING))
        } catch (error: Exception) {
            // Android 12+ may refuse a background start; an exact alarm may start it and the cycle drains the queue.
            safeRecord(app, "XDRIP_SERVICE_START_REFUSED", Diagnostics.error(error))
            SyncScheduler.schedule(app, 1_000L)
        }
    }
}
