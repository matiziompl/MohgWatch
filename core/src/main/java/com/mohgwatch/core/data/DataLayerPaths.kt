package com.mohgwatch.core.data

/**
 * Stałe ścieżek Wearable Data Layer API dla komunikacji telefon ↔ zegarek.
 */
object DataLayerPaths {
    const val GLUCOSE_DATA = "/mohgwatch/glucose"
    const val GLUCOSE_HISTORY = "/mohgwatch/glucose_history"
    /** The whole UserSettings as one JSON; a new path, so apps with the old field-by-field format ignore it. */
    const val SETTINGS = "/mohgwatch/settings_v2"
    const val HAPTIC_ALERT = "/mohgwatch/haptic_alert"
    const val WRIST_STATUS = "/mohgwatch/wrist_status"
    const val REQUEST_WRIST_CHECK = "/mohgwatch/request_wrist_check"
    /** Watch → phone message: stop the phone alarm sound that is playing now; settings stay unchanged. */
    const val STOP_PHONE_ALERT_SOUND = "/mohgwatch/stop_phone_alert_sound"
    /** Watch → phone message with a WatchAlertAck; only then may the phone stay silent. */
    const val ALERT_CONFIRMED = "/mohgwatch/alert_confirmed"
    /** Simulated or demo value; separate from GLUCOSE_DATA so the watch never stores it. */
    const val TEST_READING = "/mohgwatch/test_reading"

    /** Klucze używane w DataMap */
    object Keys {
        const val HAPTIC_TYPE = "haptic_type"
        const val HAPTIC_PATTERN = "haptic_pattern"
        const val HAPTIC_PREVIEW = "haptic_preview"
        const val IS_TEST = "is_test"
        /** The same measurement may alarm again: an urgent low is repeated until it ends. */
        const val IS_REPEAT = "is_repeat"
        const val SHOW_NOTIFICATION = "show_notification"
        const val MEASUREMENT_TIMESTAMP = "measurement_timestamp"
        const val SENSOR_VALUE = "sensor_value"
        // Glucose
        const val GLUCOSE_VALUE = "glucose_value"
        const val TREND_ARROW = "trend_arrow"
        const val TIMESTAMP = "timestamp"
        const val IS_HIGH = "is_high"
        const val IS_LOW = "is_low"

        // Settings
        const val SETTINGS_JSON = "settings_json"

        // History (arrays)
        const val HISTORY_VALUES = "history_values"
        const val HISTORY_TIMESTAMPS = "history_timestamps"
        const val HISTORY_TRENDS = "history_trends"
        /** Hash of the phone's source and account; the watch clears its chart when it changes. */
        const val HISTORY_SOURCE = "history_source"

        // Unique update key (forces DataLayer to propagate even if values are same)
        const val UPDATE_ID = "update_id"
    }
}
