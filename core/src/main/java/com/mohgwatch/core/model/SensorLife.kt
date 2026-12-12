package com.mohgwatch.core.model

/** Remaining life of a manually started sensor (xDrip+ does not report the sensor start). */
object SensorLife {
    private const val HOUR_MS = 3_600_000L
    const val MAX_LIFETIME_HOURS = 30 * 24

    /** Null when no start is set; may be zero or negative once the sensor has expired. */
    fun remainingMillis(startMillis: Long, lifetimeHours: Int, nowMillis: Long): Long? =
        if (startMillis <= 0L) null else startMillis + lifetimeHours * HOUR_MS - nowMillis

    /** "9 dni", then "1 dzień, 5 godzin", then "23 godziny". */
    fun label(remainingMillis: Long, polish: Boolean): String {
        val hours = (remainingMillis / HOUR_MS).toInt()
        return when {
            hours >= 48 -> if (polish) "${hours / 24} dni" else "${hours / 24} days"
            hours >= 24 -> "${days(1, polish)}, ${hours(hours - 24, polish)}"
            hours >= 1 -> hours(hours, polish)
            else -> if (polish) "mniej niż godzina" else "less than an hour"
        }
    }

    /** Lifetime setting, e.g. "10 dni, 12 godzin". */
    fun durationLabel(totalHours: Int, polish: Boolean): String = "${days(totalHours / 24, polish)}, ${hours(totalHours % 24, polish)}"

    private fun days(n: Int, polish: Boolean) = when {
        polish -> if (n == 1) "1 dzień" else "$n dni"
        else -> if (n == 1) "1 day" else "$n days"
    }

    private fun hours(n: Int, polish: Boolean) = when {
        !polish -> if (n == 1) "1 hour" else "$n hours"
        n == 1 -> "1 godzina"
        n % 10 in 2..4 && n % 100 !in 12..14 -> "$n godziny"
        else -> "$n godzin"
    }
}
