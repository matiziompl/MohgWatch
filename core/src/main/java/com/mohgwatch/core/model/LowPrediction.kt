package com.mohgwatch.core.model

import kotlin.math.ceil

/** Straight-line forecast from the last readings: when will the glucose fall below the low threshold? */
object LowPrediction {
    const val HORIZON_MINUTES = 20
    /** Readings used for the trend; one minute more than 15 because 5-minute readings jitter. */
    private const val WINDOW_MS = 16 * 60_000L
    private const val MIN_SPAN_MS = 9 * 60_000L
    private const val MIN_READINGS = 3
    /** A slower fall is mostly noise around the threshold; the ordinary low alarm is enough for it. */
    private const val MIN_DROP_MG_DL = 10.0

    /** Minutes until [lowThreshold] is crossed (1..[HORIZON_MINUTES]); null when it is not expected or already crossed. */
    fun minutesToLow(history: List<GlucoseReading>, latest: GlucoseReading, lowThreshold: Float): Int? {
        if (latest.value < lowThreshold) return null
        val recent = history.filter { it.timestamp in latest.timestamp - WINDOW_MS..latest.timestamp }
        if (recent.size < MIN_READINGS || latest.timestamp - recent.minOf { it.timestamp } < MIN_SPAN_MS) return null
        val slope = slopePerMinute(recent)
        if (-slope * HORIZON_MINUTES < MIN_DROP_MG_DL) return null
        val minutes = ceil((latest.value - lowThreshold) / -slope).toInt().coerceAtLeast(1)
        return minutes.takeIf { it <= HORIZON_MINUTES }
    }

    /** Least squares over all points, so one noisy reading does not decide. */
    private fun slopePerMinute(readings: List<GlucoseReading>): Double {
        val start = readings.first().timestamp
        val x = readings.map { (it.timestamp - start) / 60_000.0 }
        val y = readings.map { it.value.toDouble() }
        val meanX = x.average()
        val meanY = y.average()
        return x.indices.sumOf { (x[it] - meanX) * (y[it] - meanY) } / x.sumOf { (it - meanX) * (it - meanX) }
    }
}
