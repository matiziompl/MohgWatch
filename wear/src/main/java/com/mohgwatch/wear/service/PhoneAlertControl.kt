package com.mohgwatch.wear.service

import android.content.Context
import android.util.Log
import com.google.android.gms.wearable.Wearable
import com.mohgwatch.core.data.DataLayerPaths
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

object PhoneAlertControl {
    /** Asks the phone to stop the alarm sound playing now; returns false when no phone received it. */
    suspend fun stopPhoneSound(context: Context): Boolean = withTimeoutOrNull(5_000L) {
        try {
            val nodes = Wearable.getNodeClient(context).connectedNodes.await()
            var delivered = false
            for (node in nodes) {
                try {
                    Wearable.getMessageClient(context).sendMessage(node.id, DataLayerPaths.STOP_PHONE_ALERT_SOUND, ByteArray(0)).await()
                    delivered = true
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    Log.w("PhoneAlertControl", "Węzeł ${node.displayName} nie odebrał wyciszenia", error)
                }
            }
            delivered
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Log.w("PhoneAlertControl", "Nie udało się wysłać wyciszenia do telefonu", error)
            false
        }
    } ?: false
}
