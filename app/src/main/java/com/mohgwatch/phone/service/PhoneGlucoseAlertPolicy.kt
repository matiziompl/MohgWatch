package com.mohgwatch.phone.service

import com.mohgwatch.core.model.DisconnectReason
import com.mohgwatch.core.model.GlucoseAlertPolicy
import com.mohgwatch.core.model.GlucoseRange
import com.mohgwatch.core.model.GlucoseReading
import com.mohgwatch.core.model.TrendHaptics
import com.mohgwatch.core.model.UserSettings

internal object PhoneGlucoseAlertPolicy {
    fun hazard(reading: GlucoseReading?, now: Long, low: Float, high: Float, staleAfterMillis: Long = GlucoseReading.STALE_AFTER_MILLIS): GlucoseRange? {
        if (reading == null || !reading.isFreshAt(now, staleAfterMillis)) return null
        return GlucoseAlertPolicy.range(reading.value, low, high).takeUnless { it == GlucoseRange.NORMAL }
    }

    /** The watch must vibrate for this very alarm; its silent card does not count. A null [hazard] means missing data. */
    private fun alarmsOnWatch(settings: UserSettings, hazard: GlucoseRange?): Boolean =
        if (hazard == null) settings.notifyStaleDataWatch else TrendHaptics.isAlertEnabled(settings, hazard.name)

    fun shouldMute(settings: UserSettings, hazard: GlucoseRange?, connected: Boolean, worn: Boolean, wristTimestamp: Long, now: Long): Boolean =
        alarmsOnWatch(settings, hazard) && settings.shouldMutePhoneAlert(connected, worn && GlucoseAlertPolicy.hasRecentWristStatus(wristTimestamp, now))

    /** How long to wait with the missing-data alarm; 0 = now. Without any reading the limit runs from the first failure. */
    fun missingDataAlarmDelay(reason: DisconnectReason, latestTimestamp: Long?, failingSince: Long, now: Long, staleAfterMillis: Long): Long =
        if (reason == DisconnectReason.AUTH_ERROR) 0L
        else ((latestTimestamp ?: failingSince) + staleAfterMillis - now).coerceAtLeast(0L)

    fun shouldPlaySound(
        settings: UserSettings, reading: GlucoseReading?, expectedRange: GlucoseRange?,
        connected: Boolean, worn: Boolean, wristTimestamp: Long, now: Long, confirmedByWatch: Boolean
    ): Boolean {
        if (expectedRange != null &&
            hazard(reading, now, settings.lowThreshold, settings.highThreshold, settings.staleAfterMillis) != expectedRange) return false
        return !confirmedByWatch || !shouldMute(settings, expectedRange, connected, worn, wristTimestamp, now)
    }
}
