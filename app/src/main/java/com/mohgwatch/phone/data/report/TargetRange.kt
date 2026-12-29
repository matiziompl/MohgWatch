package com.mohgwatch.phone.data.report

import com.mohgwatch.core.model.GlucoseUnit
import com.mohgwatch.core.util.GlucoseFormatter
import com.mohgwatch.phone.data.history.HistoryCsv
import kotlin.math.roundToInt

/** Time-in-range bounds chosen for one report; independent of the app's alarm thresholds. */
internal object TargetRange {
    /** The international consensus range; its percentage goals apply to no other bounds. */
    const val DEFAULT_LOW = 70f
    const val DEFAULT_HIGH = 180f
    const val CONSENSUS_VERY_HIGH = 250f
    private const val MMOL_FACTOR = 18.0182f

    /** Text in [unit] → whole mg/dL, or null when it is not a number. */
    fun parse(text: String, unit: GlucoseUnit): Float? {
        val value = text.trim().replace(',', '.').toFloatOrNull()?.takeIf { it.isFinite() } ?: return null
        return (if (unit == GlucoseUnit.MMOL_L) value * MMOL_FACTOR else value).roundToInt().toFloat()
    }

    fun format(mgDl: Float, unit: GlucoseUnit): String = when (unit) {
        GlucoseUnit.MG_DL -> "${mgDl.roundToInt()}"
        GlucoseUnit.MMOL_L -> HistoryCsv.decimal(GlucoseFormatter.mgDlToMmol(mgDl), 1)
    }

    fun isConsensus(low: Float, high: Float): Boolean = low == DEFAULT_LOW && high == DEFAULT_HIGH

    /** Above the fixed very-low bound (54 mg/dL) and below the very-high threshold, so all five bands exist. */
    fun isValid(low: Float?, high: Float?, veryHigh: Float): Boolean =
        low != null && high != null && low > ReportStats.VERY_LOW && low < high && high < veryHigh
}
