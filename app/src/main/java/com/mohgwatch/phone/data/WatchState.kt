package com.mohgwatch.phone.data

import com.mohgwatch.core.model.WatchAlertAck
import com.mohgwatch.core.model.WristStatus
import kotlinx.coroutines.flow.MutableStateFlow

object WatchState {
    val lastUpdateTimestamp = MutableStateFlow(0L)
    /** Last alarm the watch confirmed; kept in memory, so after a restart the phone rings rather than stays silent. */
    val alertAck = MutableStateFlow<WatchAlertAck?>(null)
    val wristStatus = MutableStateFlow(WristStatus.UNKNOWN)

    fun statusAt(nowMillis: Long): WristStatus = wristStatus.value.at(lastUpdateTimestamp.value, nowMillis)
}
