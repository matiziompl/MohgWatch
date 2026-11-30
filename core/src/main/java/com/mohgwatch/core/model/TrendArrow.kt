package com.mohgwatch.core.model

/**
 * Strzałka trendu glukozy z LibreLinkUp API.
 *
 * @property apiValue Wartość z API (1-5)
 * @property symbol Symbol Unicode strzałki
 * @property description Opis po polsku
 */
enum class TrendArrow(val apiValue: Int, val symbol: String, val description: String) {
    FALLING_FAST(1, "↓", "Szybki spadek"),
    FALLING(2, "↘", "Spadek"),
    STABLE(3, "→", "Stabilny"),
    RISING(4, "↗", "Wzrost"),
    RISING_FAST(5, "↑", "Szybki wzrost"),
    UNKNOWN(0, "?", "Nieznany");

    companion object {
        /** Mapuje wartość z API na enum */
        fun fromApiValue(value: Int): TrendArrow =
            entries.find { it.apiValue == value } ?: UNKNOWN

        /**
         * Dexcom-style names (xDrip+ BgSlopeName, sgv.json direction). By rate: SingleUp is 2–3 mg/dL/min,
         * which LibreLinkUp already reports as its fastest arrow (>2), so both double and single arrows map to *_FAST.
         */
        fun fromDexcomName(name: String?): TrendArrow = when (name?.trim()) {
            "DoubleUp", "SingleUp" -> RISING_FAST
            "FortyFiveUp" -> RISING
            "Flat" -> STABLE
            "FortyFiveDown" -> FALLING
            "SingleDown", "DoubleDown" -> FALLING_FAST
            else -> UNKNOWN
        }
    }
}
