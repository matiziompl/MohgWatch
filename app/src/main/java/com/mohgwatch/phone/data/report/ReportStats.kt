package com.mohgwatch.phone.data.report

import com.mohgwatch.core.util.GlucoseFormatter
import com.mohgwatch.phone.data.history.GlucoseRecord
import com.mohgwatch.phone.data.history.Injection
import com.mohgwatch.phone.data.history.InjectionType
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Topics of the PDF report, in the order LibreView prints them. */
internal enum class ReportSection(val title: String) {
    AGP("Raport AGP"),
    MONTHLY("Podsumowanie miesięczne"),
    DAILY_LOG("Dziennik dobowy"),
    SNAPSHOT("Migawka"),
    MEALTIME("Okołoposiłkowe trendy stężenia glukozy"),
    WEEKLY("Podsumowanie tygodniowe"),
    DEVICE("Ustawienia i urządzenie"),
    DAILY_TRENDS("Tendencje dobowe")
}

internal class ReportInput(
    /** First and last report day, both included. */
    val from: LocalDate,
    val to: LocalDate,
    val zone: ZoneId,
    val readings: List<GlucoseRecord>,
    val injections: List<Injection>,
    val low: Float,
    val high: Float,
    val veryHigh: Float,
    /** Slots after this moment (the rest of today) are not counted as missing data. */
    val nowMillis: Long
)

/** One calendar day resampled to 5-minute slots; NaN marks a slot without a reading. */
internal class ReportDay(val date: LocalDate, val startMillis: Long, val values: FloatArray, val minuteOfDay: IntArray,
                         val countedSlots: Int, val injections: List<Injection>) {
    val filled: Int get() = values.count { !it.isNaN() }
    val mean: Float get() = values.filter { !it.isNaN() }.average().toFloat()
    val carbs: Double get() = injections.sumOf { it.carbsGrams ?: 0.0 }
    val bolus: Double get() = injections.filter { it.type == InjectionType.BOLUS }.sumOf { it.insulinUnits }
    val basal: Double get() = injections.filter { it.type == InjectionType.NIGHT }.sumOf { it.insulinUnits }

    val endMillis: Long get() = startMillis + values.size * ReportStats.SLOT_MS

    fun slotAt(millis: Long): Int = ((millis - startMillis) / ReportStats.SLOT_MS).toInt()

    /** Position on this day's time axis, 0..1; elapsed time, so days of 23 and 25 hours stay in order. */
    fun fractionAt(millis: Long): Float = (millis - startMillis).toFloat() / (endMillis - startMillis)

    /** Local hour (0..23) → min and max reading, NaN without data. DST days keep 24 local hours. */
    fun hourlyMinMax(): Pair<FloatArray, FloatArray> {
        val min = FloatArray(24) { Float.NaN }
        val max = FloatArray(24) { Float.NaN }
        values.forEachIndexed { i, v ->
            if (v.isNaN()) return@forEachIndexed
            val h = minuteOfDay[i] / 60
            if (min[h].isNaN() || v < min[h]) min[h] = v
            if (max[h].isNaN() || v > max[h]) max[h] = v
        }
        return min to max
    }
}

internal class LowEvent(val startMillis: Long, val minutes: Int, val date: LocalDate)

internal class RangeShares(val veryLow: Double, val low: Double, val inRange: Double, val high: Double, val veryHigh: Double)

/** Percentiles 5/25/50/75/95 for one time-of-day bin. */
internal class PercentileBin(val p5: Float, val p25: Float, val p50: Float, val p75: Float, val p95: Float)

internal class MealEntry(val injection: Injection, val window: Int, val pre: Float, val post: Float)

/**
 * Report statistics. Readings are resampled to 5-minute slots (a reading fills the slots after it for at most
 * [HOLD_MS]), so dense 1-minute data and sparse 15-minute history weigh the same per unit of time.
 */
internal class ReportStats(val input: ReportInput) {
    private val readings = input.readings.filter { it.valueMgDl.isFinite() && it.valueMgDl > 0f }.sortedBy { it.timestamp }
    /** Real readings behind the slots, at most one per slot; held values are only for the charts and shares. */
    private val samples = ArrayList<GlucoseRecord>()
    val days: List<ReportDay> = buildDays()
    private val allValues: FloatArray = days.flatMap { d -> d.values.filter { !it.isNaN() } }.toFloatArray()

    val dayCount: Int get() = days.size
    val hasData: Boolean get() = allValues.isNotEmpty()
    val mean: Float get() = if (allValues.isEmpty()) Float.NaN else allValues.average().toFloat()
    val sd: Float get() {
        if (allValues.size < 2) return Float.NaN
        val m = allValues.average()
        return sqrt(allValues.sumOf { (it - m) * (it - m) } / allValues.size).toFloat()
    }
    /** Coefficient of variation in %. */
    val cv: Float get() = sd / mean * 100f
    /** Glucose Management Indicator in % (Bergenstal 2018). */
    val gmiPercent: Float get() = 3.31f + 0.02392f * mean
    val gmiMmolMol: Float get() = 12.71f + 4.70587f * GlucoseFormatter.mgDlToMmol(mean)
    /** Share of the counted time with a reading, in %. */
    val coveragePercent: Double by lazy {
        val counted = days.sumOf { it.countedSlots }
        if (counted == 0) 0.0 else days.sumOf { it.filled }.toDouble() / counted * 100.0
    }

    val shares: RangeShares get() {
        val n = allValues.size.coerceAtLeast(1).toDouble()
        fun share(p: (Float) -> Boolean) = allValues.count(p) / n * 100.0
        return RangeShares(
            veryLow = share { it < VERY_LOW },
            low = share { it >= VERY_LOW && it < input.low },
            inRange = share { it >= input.low && it <= input.high },
            high = share { it > input.high && it <= input.veryHigh },
            veryHigh = share { it > input.veryHigh })
    }

    /**
     * At least two low readings lasting 15 minutes or more. A run ends at the first reading that is not low;
     * before a gap it ends at its last low reading, because later values are unknown.
     */
    val lowEvents: List<LowEvent> = buildList {
        var start = 0L
        var last = 0L
        var count = 0
        fun close(end: Long) {
            val minutes = ((end - start) / 60_000.0).roundToInt()
            if (count >= 2 && minutes >= LOW_EVENT_MINUTES) {
                add(LowEvent(start, minutes, Instant.ofEpochMilli(start).atZone(input.zone).toLocalDate()))
            }
            count = 0
        }
        samples.forEach { reading ->
            if (count > 0 && reading.timestamp - last >= HOLD_MS) close(last)
            if (reading.valueMgDl < input.low) {
                // A run continuing from the day before the report counts from the report's start.
                if (count == 0) start = maxOf(reading.timestamp, days.first().startMillis)
                last = reading.timestamp
                count++
            } else if (count > 0) close(reading.timestamp)
        }
        if (count > 0) close(last)
    }

    /** 96 bins of 15 minutes, smoothed over neighbouring bins; null where there are too few slots. */
    fun agp(binMinutes: Int = 15, smooth: Boolean = true): List<PercentileBin?> {
        val bins = 1440 / binMinutes
        val buckets = Array(bins) { ArrayList<Float>() }
        days.forEach { d -> d.values.forEachIndexed { i, v -> if (!v.isNaN()) buckets[d.minuteOfDay[i] / binMinutes].add(v) } }
        val raw = buckets.map { b ->
            if (b.size < MIN_BIN_VALUES) null else b.sorted().let {
                PercentileBin(percentile(it, 5.0), percentile(it, 25.0), percentile(it, 50.0), percentile(it, 75.0), percentile(it, 95.0))
            }
        }
        if (!smooth) return raw
        return raw.indices.map { i ->
            val near = listOf(raw[(i - 1 + bins) % bins], raw[i], raw[(i + 1) % bins]).filterNotNull()
            if (raw[i] == null) null else PercentileBin(
                near.map { it.p5 }.average().toFloat(), near.map { it.p25 }.average().toFloat(),
                near.map { it.p50 }.average().toFloat(), near.map { it.p75 }.average().toFloat(),
                near.map { it.p95 }.average().toFloat())
        }
    }

    /** Mean glucose per time-of-day bin. */
    fun binMeans(binMinutes: Int): FloatArray {
        val sum = DoubleArray(1440 / binMinutes)
        val count = IntArray(sum.size)
        days.forEach { d -> d.values.forEachIndexed { i, v ->
            if (!v.isNaN()) { val b = d.minuteOfDay[i] / binMinutes; sum[b] += v.toDouble(); count[b]++ }
        } }
        return FloatArray(sum.size) { if (count[it] == 0) Float.NaN else (sum[it] / count[it]).toFloat() }
    }

    /** Share of slots with a reading per local hour, in %. */
    fun hourlyCoverage(): DoubleArray {
        val filled = IntArray(24)
        val counted = IntArray(24)
        days.forEach { d ->
            for (i in 0 until d.countedSlots) {
                val h = d.minuteOfDay[i] / 60
                counted[h]++
                if (!d.values[i].isNaN()) filled[h]++
            }
        }
        return DoubleArray(24) { if (counted[it] == 0) 0.0 else filled[it] * 100.0 / counted[it] }
    }

    val injections: List<Injection> get() = days.flatMap { it.injections }
    val carbsPerDay: Double get() = days.sumOf { it.carbs } / dayCount.coerceAtLeast(1)
    val bolusPerDay: Double get() = days.sumOf { it.bolus } / dayCount.coerceAtLeast(1)
    val basalPerDay: Double get() = days.sumOf { it.basal } / dayCount.coerceAtLeast(1)

    /** Glucose at the bolus time and the highest reading measured in the following 2 hours (NaN without one). */
    val meals: List<MealEntry> by lazy {
        injections.filter { it.type == InjectionType.BOLUS }.map { injection ->
            val minute = Instant.ofEpochMilli(injection.timestamp).atZone(input.zone).let { it.hour * 60 + it.minute }
            MealEntry(injection, mealWindow(minute), valueAt(injection.timestamp),
                peakAfter(injection.timestamp, injection.timestamp + POST_MEAL_MS))
        }
    }

    /** Mean curve around meals of [window]: offsets from −1 h to +3 h in 5-minute steps. */
    fun mealCurve(window: Int): FloatArray {
        val steps = ((MEAL_CURVE_AFTER_MS + MEAL_CURVE_BEFORE_MS) / SLOT_MS).toInt() + 1
        val sum = DoubleArray(steps)
        val count = IntArray(steps)
        meals.filter { it.window == window }.forEach { meal ->
            for (s in 0 until steps) {
                val v = valueAt(meal.injection.timestamp - MEAL_CURVE_BEFORE_MS + s * SLOT_MS)
                if (!v.isNaN()) { sum[s] += v.toDouble(); count[s]++ }
            }
        }
        return FloatArray(steps) { if (count[it] == 0) Float.NaN else (sum[it] / count[it]).toFloat() }
    }

    fun valueAt(millis: Long): Float {
        val found = days.binarySearch { it.startMillis.compareTo(millis) }
        val index = if (found >= 0) found else -found - 2
        if (index < 0) return Float.NaN
        val day = days[index]
        val slot = day.slotAt(millis)
        return day.values.getOrElse(slot) { Float.NaN }
    }

    /** Only readings taken after [fromMillis]; a slot could still hold the value from before it. */
    private fun peakAfter(fromMillis: Long, toMillis: Long): Float {
        val first = -readings.binarySearch { if (it.timestamp <= fromMillis) -1 else 1 } - 1
        var max = Float.NaN
        for (i in first until readings.size) {
            if (readings[i].timestamp > toMillis) break
            if (max.isNaN() || readings[i].valueMgDl > max) max = readings[i].valueMgDl
        }
        return max
    }

    private fun buildDays(): List<ReportDay> {
        val injectionsByDate = input.injections.sortedBy { it.timestamp }
            .groupBy { Instant.ofEpochMilli(it.timestamp).atZone(input.zone).toLocalDate() }
        var j = -1
        val result = ArrayList<ReportDay>()
        var date = input.from
        while (!date.isAfter(input.to)) {
            val start = date.atStartOfDay(input.zone).toInstant().toEpochMilli()
            val end = date.plusDays(1).atStartOfDay(input.zone).toInstant().toEpochMilli()
            val slots = ((end - start) / SLOT_MS).toInt()
            val values = FloatArray(slots) { Float.NaN }
            val minutes = IntArray(slots) {
                Instant.ofEpochMilli(start + it * SLOT_MS).atZone(input.zone).let { z -> z.hour * 60 + z.minute }
            }
            val counted = if (input.nowMillis >= end) slots
                else ceil((input.nowMillis - start).coerceAtLeast(0L) / SLOT_MS.toDouble()).toInt().coerceIn(0, slots)
            // A held reading must not reach into the future part of today.
            for (i in 0 until counted) {
                val t = start + i * SLOT_MS
                while (j + 1 < readings.size && readings[j + 1].timestamp <= t) j++
                if (j < 0 || t - readings[j].timestamp >= HOLD_MS) continue
                values[i] = readings[j].valueMgDl
                if (samples.lastOrNull() !== readings[j]) samples += readings[j]
            }
            result += ReportDay(date, start, values, minutes, counted, injectionsByDate[date].orEmpty())
            date = date.plusDays(1)
        }
        return result
    }

    companion object {
        const val SLOT_MS = 5 * 60_000L
        /** A reading stands for at most this long; covers 15-minute LibreLinkUp history with some jitter. */
        const val HOLD_MS = 16 * 60_000L
        const val VERY_LOW = 54f
        const val LOW_EVENT_MINUTES = 15
        const val POST_MEAL_MS = 2 * 3_600_000L
        const val MEAL_CURVE_BEFORE_MS = 3_600_000L
        const val MEAL_CURVE_AFTER_MS = 3 * 3_600_000L
        private const val MIN_BIN_VALUES = 3
        /** Rano 04–10, Południe 10–16, Wieczór 16–22, Noc 22–04. */
        val MEAL_WINDOWS = listOf("Rano", "Południe", "Wieczór", "Noc")
        val MEAL_WINDOW_HOURS = listOf("04:00–10:00", "10:00–16:00", "16:00–22:00", "22:00–04:00")

        fun mealWindow(minuteOfDay: Int): Int = when (minuteOfDay / 60) {
            in 4..9 -> 0
            in 10..15 -> 1
            in 16..21 -> 2
            else -> 3
        }

        /** Linear interpolation between closest ranks; [sorted] must not be empty. */
        fun percentile(sorted: List<Float>, p: Double): Float {
            if (sorted.size == 1) return sorted[0]
            val rank = p / 100.0 * (sorted.size - 1)
            val lo = floor(rank).toInt()
            val hi = minOf(lo + 1, sorted.size - 1)
            return (sorted[lo] + (sorted[hi] - sorted[lo]) * (rank - lo)).toFloat()
        }

        /** Rough page count for the warning shown before the report is generated. */
        fun estimatePages(from: LocalDate, to: LocalDate, sections: Set<ReportSection>): Int {
            val days = (to.toEpochDay() - from.toEpochDay() + 1).toInt().coerceAtLeast(1)
            val months = (to.year * 12 + to.monthValue) - (from.year * 12 + from.monthValue) + 1
            return sections.sumOf {
                when (it) {
                    ReportSection.AGP, ReportSection.SNAPSHOT, ReportSection.DEVICE, ReportSection.DAILY_TRENDS -> 1
                    ReportSection.MONTHLY -> months
                    ReportSection.DAILY_LOG -> (days + 1) / 2
                    ReportSection.MEALTIME -> 1 + ((days - MEAL_FIRST_PAGE_ROWS).coerceAtLeast(0) + MEAL_ROWS_PER_PAGE - 1) / MEAL_ROWS_PER_PAGE
                    ReportSection.WEEKLY -> (days + 6) / 7
                }
            }
        }

        /** Table rows of the mealtime section: fewer on the first page, below the charts. */
        const val MEAL_FIRST_PAGE_ROWS = 36
        const val MEAL_ROWS_PER_PAGE = 52
    }
}
