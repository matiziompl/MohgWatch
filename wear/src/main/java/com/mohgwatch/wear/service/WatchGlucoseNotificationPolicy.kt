package com.mohgwatch.wear.service

import com.mohgwatch.core.model.GlucoseAlertPolicy
import com.mohgwatch.core.model.GlucoseRange
import com.mohgwatch.core.model.GlucoseReading
import com.mohgwatch.core.model.UserSettings

internal enum class GlucoseNotificationUpdate { IGNORE, CANCEL, LOW, HIGH }

internal object WatchGlucoseNotificationPolicy {
    fun alert(
        settings: UserSettings,
        type: String,
        showNotificationExplicit: Boolean,
        measurementTimestamp: Long?,
        latestMeasurementTimestamp: Long?,
        now: Long
    ): GlucoseNotificationUpdate {
        if (type !in setOf("LOW", "HIGH", "STABLE")) return GlucoseNotificationUpdate.IGNORE
        if (measurementTimestamp != null &&
            (!WatchStaleDataPolicy.isFresh(measurementTimestamp, now, settings.staleAfterMillis) ||
                latestMeasurementTimestamp != null && measurementTimestamp < latestMeasurementTimestamp)) {
            return GlucoseNotificationUpdate.IGNORE
        }
        if (type == "STABLE" || !settings.notifyOutOfRange ||
            !(showNotificationExplicit || settings.watchNotifyOutOfRange)) return GlucoseNotificationUpdate.CANCEL
        return if (type == "LOW") GlucoseNotificationUpdate.LOW else GlucoseNotificationUpdate.HIGH
    }

    /**
     * Checked right before the vibration; a null [measurementTimestamp] is a test. A delayed alarm is dropped only
     * when a newer reading left its range: the phone does not send another alarm for a lasting hazard.
     */
    fun shouldVibrate(type: String, measurementTimestamp: Long?, latest: GlucoseReading?, settings: UserSettings, now: Long): Boolean {
        if (measurementTimestamp == null) return true
        if (!WatchStaleDataPolicy.isFresh(measurementTimestamp, now, settings.staleAfterMillis)) return false
        if (latest == null || latest.timestamp <= measurementTimestamp || !latest.isFreshAt(now, settings.staleAfterMillis)) return true
        val range = GlucoseAlertPolicy.range(latest.value, settings.lowThreshold, settings.highThreshold)
        return range == when (type) {
            "LOW" -> GlucoseRange.LOW
            "HIGH" -> GlucoseRange.HIGH
            else -> GlucoseRange.NORMAL
        }
    }

    fun refresh(
        hasVisibleNotification: Boolean,
        reading: GlucoseReading?,
        settings: UserSettings,
        now: Long,
        visibleMeasurementTimestamp: Long = 0L
    ): GlucoseNotificationUpdate {
        if (!hasVisibleNotification) return GlucoseNotificationUpdate.IGNORE
        if (!settings.notifyOutOfRange || !settings.watchNotifyOutOfRange) return GlucoseNotificationUpdate.CANCEL
        if ((reading?.timestamp ?: 0L) < visibleMeasurementTimestamp &&
            WatchStaleDataPolicy.isFresh(visibleMeasurementTimestamp, now, settings.staleAfterMillis)) {
            return GlucoseNotificationUpdate.IGNORE
        }
        if (reading == null ||
            !reading.value.isFinite() || !reading.isFreshAt(now, settings.staleAfterMillis)) {
            return GlucoseNotificationUpdate.CANCEL
        }
        return when (GlucoseAlertPolicy.range(reading.value, settings.lowThreshold, settings.highThreshold)) {
            GlucoseRange.LOW -> GlucoseNotificationUpdate.LOW
            GlucoseRange.HIGH -> GlucoseNotificationUpdate.HIGH
            GlucoseRange.NORMAL -> GlucoseNotificationUpdate.CANCEL
        }
    }
}
