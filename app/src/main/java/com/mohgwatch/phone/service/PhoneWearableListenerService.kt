package com.mohgwatch.phone.service

import android.util.Log
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService
import com.mohgwatch.core.data.DataLayerPaths
import com.mohgwatch.core.model.WatchAlertAck
import com.mohgwatch.core.model.WristStatus
import com.mohgwatch.phone.data.Diagnostics
import com.mohgwatch.phone.data.WatchState

/**
 * Nasłuchuje zdarzeń przychodzących z zegarka do telefonu przez DataLayer API.
 * Aktualizuje stan nadgarstka (WatchState).
 */
class PhoneWearableListenerService : WearableListenerService() {

    companion object {
        private const val TAG = "PhoneWearableListener"
    }

    override fun onMessageReceived(event: MessageEvent) {
        when (event.path) {
            DataLayerPaths.STOP_PHONE_ALERT_SOUND -> GlucoseSyncService.stopAlertSound(this, "watch")
            DataLayerPaths.ALERT_CONFIRMED -> WatchAlertAck.fromBytes(event.data)?.let {
                WatchState.alertAck.value = it
                Diagnostics.record(this, "WATCH_ALERT_CONFIRMED", "type=${it.type} timestamp=${it.measurementTimestamp}")
            }
        }
    }

    override fun onDataChanged(dataEvents: DataEventBuffer) {
        for (event in dataEvents) {
            if (event.type != DataEvent.TYPE_CHANGED) continue
            val path = event.dataItem.uri.path ?: continue

            if (path == DataLayerPaths.WRIST_STATUS) {
                try {
                    val dataMap = DataMapItem.fromDataItem(event.dataItem).dataMap
                    val status = WristStatus.fromSensorValue(dataMap.getFloat(DataLayerPaths.Keys.SENSOR_VALUE, -1f))
                    val timestamp = dataMap.getLong(DataLayerPaths.Keys.TIMESTAMP, 0L)
                    if (timestamp <= 0L || timestamp > System.currentTimeMillis() ||
                        timestamp < WatchState.lastUpdateTimestamp.value) continue

                    WatchState.wristStatus.value = status
                    WatchState.lastUpdateTimestamp.value = timestamp

                    Log.d(TAG, "Odebrano stan nadgarstka: $status")
                } catch (e: Exception) {
                    Log.e(TAG, "Błąd przetwarzania stanu nadgarstka", e)
                }
            }
        }
    }
}
