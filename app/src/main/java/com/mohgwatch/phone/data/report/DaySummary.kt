package com.mohgwatch.phone.data.report

import com.mohgwatch.core.model.UserSettings
import com.mohgwatch.phone.data.history.GlucoseRecord
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt

/** One day at a glance; [lows] counts drops below the range that lasted at least 15 minutes. */
internal data class DaySummary(val inRangePercent: Int, val meanMgDl: Float, val lows: Int) {
    companion object {
        /** Same rules as the PDF report, for the green range of the Home chart; null without readings. */
        fun of(day: LocalDate, zone: ZoneId, readings: List<GlucoseRecord>, settings: UserSettings, nowMillis: Long): DaySummary? {
            val stats = ReportStats(ReportInput(day, day, zone, readings, emptyList(), settings.chartTargetLowMgDl.toFloat(),
                settings.chartTargetHighMgDl.toFloat(), settings.veryHighThreshold, nowMillis))
            if (!stats.hasData) return null
            return DaySummary(stats.shares.inRange.roundToInt(), stats.mean, stats.lowEvents.size)
        }
    }
}
