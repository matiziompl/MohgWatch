package com.mohgwatch.phone.data

import com.mohgwatch.core.model.GlucoseReading
import com.mohgwatch.core.model.WatchAlertAck
import com.mohgwatch.core.model.WristStatus
import kotlinx.coroutines.flow.MutableStateFlow

object WatchState {
    val lastUpdateTimestamp = MutableStateFlow(0L)
    /** Last alarm the watch confirmed; kept in memory, so after a restart the phone rings rather than stays silent. */
    val alertAck = MutableStateFlow<WatchAlertAck?>(null)
    val wristStatus = MutableStateFlow(WristStatus.UNKNOWN)

    /**
     * Stores a status sent by the watch; false when it is invalid or older than the current one. The watch clock may run
     * slightly ahead, so such a time counts as now.
     */
    fun accept(status: WristStatus, timestamp: Long, nowMillis: Long): Boolean {
        if (timestamp <= 0L || timestamp > nowMillis + GlucoseReading.FUTURE_TOLERANCE_MILLIS) return false
        val time = minOf(timestamp, nowMillis)
        if (time < lastUpdateTimestamp.value) return false
        wristStatus.value = status
        lastUpdateTimestamp.value = time
        return true
    }

    fun statusAt(nowMillis: Long): WristStatus = wristStatus.value.at(lastUpdateTimestamp.value, nowMillis)
}
