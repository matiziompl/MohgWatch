package com.mohgwatch.phone.ui.chart

import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.ceil
import kotlin.math.floor

enum class GlucoseBand { LOW, NORMAL, HIGH, VERY_HIGH }

/** Maps time and mg/dL to a drawing area; shared by the History tab and the notification chart. */
data class ChartScale(val fromMillis: Long, val toMillis: Long, val minMgDl: Float, val maxMgDl: Float) {
    fun x(timestamp: Long, width: Float): Float =
        ((timestamp - fromMillis).toFloat() / (toMillis - fromMillis).coerceAtLeast(1L)) * width

    fun y(valueMgDl: Float, height: Float): Float =
        height - ((valueMgDl - minMgDl) / (maxMgDl - minMgDl)).coerceIn(0f, 1f) * height

    companion object {
        /** Breaks the line instead of drawing across missing data. */
        const val GAP_MS = 20 * 60_000L

        /** 50–250 mg/dL by default; grows in steps of 50 to fit the data and both thresholds. */
        fun of(fromMillis: Long, toMillis: Long, values: List<Float>, low: Float, high: Float): ChartScale {
            val min = floor(minOf(50f, low, values.minOrNull() ?: low).coerceAtLeast(0f) / 50f) * 50f
            val max = ceil(maxOf(250f, high, values.maxOrNull() ?: high) / 50f) * 50f
            return ChartScale(fromMillis, toMillis, min, max)
        }

        fun band(valueMgDl: Float, low: Float, high: Float, veryHigh: Float): GlucoseBand = when {
            valueMgDl < low -> GlucoseBand.LOW
            valueMgDl > veryHigh -> GlucoseBand.VERY_HIGH
            valueMgDl > high -> GlucoseBand.HIGH
            else -> GlucoseBand.NORMAL
        }

        /** Horizontal guides at base, base + step, … that fall inside [min]..[max] mg/dL. */
        fun gridLines(base: Int, step: Int, min: Float, max: Float): List<Float> =
            generateSequence(base.toFloat()) { it + step.coerceAtLeast(1) }.takeWhile { it <= max }.filter { it >= min }.toList()

        /** Index of the timestamp closest to [target] in an ascending list. */
        fun nearestIndex(timestamps: List<Long>, target: Long): Int? {
            if (timestamps.isEmpty()) return null
            val found = timestamps.binarySearch(target)
            if (found >= 0) return found
            val after = -found - 1
            return when {
                after == 0 -> 0
                after == timestamps.size -> timestamps.lastIndex
                target - timestamps[after - 1] <= timestamps[after] - target -> after - 1
                else -> after
            }
        }

        /** Full local hours inside the window, every [stepHours]. */
        fun hourTicks(fromMillis: Long, toMillis: Long, zone: ZoneId, stepHours: Int): List<Long> {
            var tick = Instant.ofEpochMilli(fromMillis).atZone(zone).truncatedTo(ChronoUnit.HOURS)
            val ticks = mutableListOf<Long>()
            while (tick.toInstant().toEpochMilli() <= toMillis) {
                val millis = tick.toInstant().toEpochMilli()
                if (millis >= fromMillis && tick.hour % stepHours == 0) ticks += millis
                tick = tick.plusHours(1)
            }
            return ticks
        }
    }
}
