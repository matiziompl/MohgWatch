package com.mohgwatch.wear.service

internal object WristNotificationPolicy {
    /** Only a real change notifies; [previous] is null until the sensor reports for the first time after installation. */
    fun shouldNotify(previous: Boolean?, worn: Boolean, mode: String): Boolean =
        previous != null && previous != worn && when (mode) {
            "off_only" -> !worn
            "none" -> false
            else -> true
        }
}
