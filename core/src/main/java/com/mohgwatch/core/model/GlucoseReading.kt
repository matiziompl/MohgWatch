package com.mohgwatch.core.model

/**
 * Reprezentuje pojedynczy odczyt glukozy z sensora.
 *
 * @property value Wartość glukozy w mg/dL
 * @property trendArrow Kierunek trendu (rosnący/malejący/stabilny)
 * @property timestamp Czas odczytu w Unix millis
 * @property isHigh Czy wartość jest powyżej normy
 * @property isLow Czy wartość jest poniżej normy
 */
data class GlucoseReading(
    val value: Float,
    val trendArrow: TrendArrow,
    val timestamp: Long,
    val isHigh: Boolean,
    val isLow: Boolean
) {
    /**
     * Zwraca liczbę minut od ostatniego odczytu.
     */
    fun getMinutesAgo(): Long = (System.currentTimeMillis() - timestamp) / 60_000L

    fun isFreshAt(nowMillis: Long, staleAfterMillis: Long = STALE_AFTER_MILLIS): Boolean =
        isFresh(timestamp, nowMillis, staleAfterMillis)

    companion object {
        const val STALE_AFTER_MILLIS = 10 * 60_000L
        /** The watch clock may run slightly behind the phone; a time further ahead is invalid. */
        const val FUTURE_TOLERANCE_MILLIS = 30_000L

        fun isFresh(timestamp: Long, nowMillis: Long, staleAfterMillis: Long = STALE_AFTER_MILLIS): Boolean =
            timestamp > 0L && timestamp <= nowMillis + FUTURE_TOLERANCE_MILLIS && nowMillis - timestamp < staleAfterMillis

        /** How long a simulated or demo value stays visible; covers the longest alarm sound. */
        const val TEST_DURATION_MILLIS = 4 * 60_000L
    }
}
