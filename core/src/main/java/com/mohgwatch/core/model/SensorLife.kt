package com.mohgwatch.core.model

/** Remaining life of a manually started sensor (xDrip+ does not report the sensor start). */
object SensorLife {
    private const val HOUR_MS = 3_600_000L
    const val MAX_LIFETIME_HOURS = 30 * 24

    /** Null when neither a start nor a manual end is set; may be zero or negative once the sensor has ended. */
    fun remainingMillis(startMillis: Long, lifetimeHours: Int, nowMillis: Long, manualEndMillis: Long = 0L): Long? =
        endMillis(startMillis, lifetimeHours, manualEndMillis)?.let { it - nowMillis }

    /** The manually entered end wins over start plus lifetime. */
    fun endMillis(startMillis: Long, lifetimeHours: Int, manualEndMillis: Long): Long? = when {
        manualEndMillis > 0L -> manualEndMillis
        startMillis > 0L -> startMillis + lifetimeHours * HOUR_MS
        else -> null
    }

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

/** A new start means a new sensor, so the manual end of the previous one is dropped. */
fun UserSettings.withSensorStart(startMillis: Long): UserSettings =
    copy(xdripSensorStartMillis = startMillis, xdripSensorEndMillis = 0L)

/** Null when the end would not be after the start; 0 returns to start plus lifetime. */
fun UserSettings.withSensorEnd(endMillis: Long): UserSettings? =
    if (endMillis != 0L && endMillis <= xdripSensorStartMillis) null else copy(xdripSensorEndMillis = endMillis)
