package com.mohgwatch.core.util

import com.mohgwatch.core.model.GlucoseReading
import com.mohgwatch.core.model.GlucoseUnit
import kotlin.math.abs
import kotlin.math.roundToInt

/** Change since the previous reading, shown in the phone notification and the watch app. */
object GlucoseDelta {
    const val MAX_GAP_MS = 15 * 60_000L

    /** E.g. "Δ : +3"; null when there is no previous reading or it is too old to compare. */
    fun format(latest: GlucoseReading?, previous: GlucoseReading?, unit: GlucoseUnit): String? {
        if (latest == null || previous == null) return null
        val gap = latest.timestamp - previous.timestamp
        if (gap <= 0 || gap > MAX_GAP_MS) return null
        val diff = latest.value - previous.value
        val number = when (unit) {
            GlucoseUnit.MG_DL -> diff.roundToInt().let { if (it == 0) "0" else sign(it.toFloat()) + abs(it) }
            GlucoseUnit.MMOL_L -> {
                val mmol = (GlucoseFormatter.mgDlToMmol(diff) * 10).roundToInt() / 10f
                if (mmol == 0f) "0" else sign(mmol) + "%.1f".format(java.util.Locale.ROOT, abs(mmol)).replace('.', ',')
            }
        }
        return "Δ : $number"
    }

    private fun sign(value: Float) = if (value > 0) "+" else "−"
}
