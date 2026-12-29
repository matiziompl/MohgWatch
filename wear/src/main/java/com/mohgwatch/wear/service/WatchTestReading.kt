package com.mohgwatch.wear.service

import com.mohgwatch.core.model.GlucoseReading
import kotlinx.coroutines.flow.MutableStateFlow

/** A simulated or demo value from the phone: memory only, shown marked in the app, never on the watch face or tile. */
internal object WatchTestReading {
    val state = MutableStateFlow<GlucoseReading?>(null)

    /** A test delivered late, e.g. after a reconnect, is ignored; the arrival time avoids clock differences. */
    fun receive(reading: GlucoseReading, now: Long) {
        if (now - reading.timestamp < GlucoseReading.TEST_DURATION_MILLIS) state.value = reading.copy(timestamp = now)
    }
}
