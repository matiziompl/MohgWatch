package com.mohgwatch.wear.service

import android.content.Context
import android.util.Log
import com.google.android.gms.wearable.Wearable
import com.mohgwatch.core.data.DataLayerPaths
import com.mohgwatch.core.model.WatchAlertAck
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

object PhoneAlertControl {
    /** Outlives the listener service, which Android may destroy right after the alarm. */
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    /** Asks the phone to stop the alarm sound playing now; returns false when no phone received it. */
    suspend fun stopPhoneSound(context: Context): Boolean = send(context, DataLayerPaths.STOP_PHONE_ALERT_SOUND, ByteArray(0))

    /** Call only after the watch has really vibrated; without this message the phone rings. */
    fun confirmAlarm(context: Context, ack: WatchAlertAck) {
        val app = context.applicationContext
        scope.launch { send(app, DataLayerPaths.ALERT_CONFIRMED, ack.toBytes()) }
    }

    private suspend fun send(context: Context, path: String, data: ByteArray): Boolean = withTimeoutOrNull(5_000L) {
        try {
            val nodes = Wearable.getNodeClient(context).connectedNodes.await()
            var delivered = false
            for (node in nodes) {
                try {
                    Wearable.getMessageClient(context).sendMessage(node.id, path, data).await()
                    delivered = true
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    Log.w("PhoneAlertControl", "Węzeł ${node.displayName} nie odebrał wiadomości $path", error)
                }
            }
            delivered
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Log.w("PhoneAlertControl", "Nie udało się wysłać do telefonu wiadomości $path", error)
            false
        }
    } ?: false
}
