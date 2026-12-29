package com.mohgwatch.phone.service

import com.mohgwatch.core.model.GlucoseReading
import com.mohgwatch.core.model.GlucoseUnit
import com.mohgwatch.core.model.UserSettings
import com.mohgwatch.core.model.WristStatus
import com.mohgwatch.core.util.GlucoseFormatter
import com.mohgwatch.phone.util.trStr
import kotlin.math.abs
import kotlin.math.roundToInt

data class OngoingNotificationText(val title: String, val text: String?, val subText: String?)

/** Texts of the ongoing notification: the reading is the title, errors and details go below it. */
object OngoingNotificationContent {
    const val DELTA_MAX_GAP_MS = 15 * 60_000L

    fun build(
        settings: UserSettings,
        latest: GlucoseReading?,
        previous: GlucoseReading?,
        wrist: WristStatus,
        error: String?,
        nowMillis: Long
    ): OngoingNotificationText {
        val lang = settings.language
        val fresh = latest?.isFreshAt(nowMillis, settings.staleAfterMillis) == true
        val age = latest?.let { GlucoseFormatter.formatMinutesAgo((nowMillis - it.timestamp).coerceAtLeast(0) / 60_000L) }
        val title = when {
            latest == null -> trStr(lang, "Brak danych", "No data")
            fresh -> "${GlucoseFormatter.format(latest.value, settings.unit)} ${latest.trendArrow.symbol}"
            else -> "${GlucoseFormatter.format(latest.value, settings.unit)} · $age"
        }
        val text = error ?: listOfNotNull(
            delta(settings, latest, previous)?.takeIf { settings.notificationShowDelta },
            if (!settings.showWristStatusInNotification) null
            else if (wrist == WristStatus.UNKNOWN) trStr(lang, "Brak danych z zegarka", "No watch data")
            else trStr(lang, wrist.polishLabel, wrist.englishLabel)
        ).joinToString(" · ").ifEmpty { null }
        val source = settings.dataSource.displayName.takeIf { settings.showSourceInNotification }
        val subText = listOfNotNull(age.takeIf { fresh }, source).joinToString(" · ").ifEmpty { null }
        return OngoingNotificationText(title, text, subText)
    }

    fun test(settings: UserSettings, reading: GlucoseReading) = OngoingNotificationText(
        "TEST ${GlucoseFormatter.format(reading.value, settings.unit)} ${reading.trendArrow.symbol}",
        trStr(settings.language, "Dane testowe, to nie jest prawdziwy pomiar", "Test data, not a real reading"), null)

    private fun delta(settings: UserSettings, latest: GlucoseReading?, previous: GlucoseReading?): String? {
        if (latest == null || previous == null) return null
        val gap = latest.timestamp - previous.timestamp
        if (gap <= 0 || gap > DELTA_MAX_GAP_MS) return null
        val diff = latest.value - previous.value
        val number = when (settings.unit) {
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
