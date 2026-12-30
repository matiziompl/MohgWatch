package com.mohgwatch.core.model

enum class WristStatus(val label: String) {
    ON_WRIST("Na ręku"),
    OFF_WRIST("Zdjęty"),
    UNKNOWN("Brak danych");

    fun at(timestamp: Long, nowMillis: Long): WristStatus =
        if (GlucoseAlertPolicy.hasRecentWristStatus(timestamp, nowMillis)) this else UNKNOWN

    companion object {
        fun fromSensorValue(value: Float): WristStatus = when (value) {
            1f -> ON_WRIST
            0f -> OFF_WRIST
            else -> UNKNOWN
        }
    }
}
