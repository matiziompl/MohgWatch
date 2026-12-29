package com.mohgwatch.core.util

import java.time.DateTimeException
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.time.format.ResolverStyle
import java.util.Locale

/**
 * Local LibreLinkUp timestamps follow the current device zone; factory timestamps default to UTC.
 * The local hour repeated in autumn is ambiguous, so there the factory timestamp decides.
 */
object TimestampParser {
    private val localFormat = DateTimeFormatterBuilder().parseCaseInsensitive()
        .appendPattern("M/d/uuuu h:mm:ss a").toFormatter(Locale.US)
        .withResolverStyle(ResolverStyle.STRICT)

    fun parseTimestamp(timestamp: String?, factoryTimestamp: String? = null): Long? {
        if (timestamp.isNullOrBlank()) return null
        return try {
            val local = LocalDateTime.parse(timestamp, localFormat)
            val zone = ZoneId.systemDefault()
            val repeated = zone.rules.getValidOffsets(local).size > 1
            (if (repeated) parseFactoryTimestamp(factoryTimestamp) else null) ?: local.atZone(zone).toInstant().toEpochMilli()
        } catch (_: DateTimeException) {
            parseFactoryTimestamp(timestamp)
        }
    }

    fun parseFactoryTimestamp(timestamp: String?): Long? {
        if (timestamp.isNullOrBlank()) return null
        try {
            return DateTimeFormatter.ISO_DATE_TIME.parse(timestamp, Instant::from).toEpochMilli()
        } catch (_: DateTimeException) {
            // No offset: UTC in one of the formats below.
        }
        for (format in listOf(localFormat, DateTimeFormatter.ISO_LOCAL_DATE_TIME)) {
            try {
                return LocalDateTime.parse(timestamp, format).toInstant(ZoneOffset.UTC).toEpochMilli()
            } catch (_: DateTimeException) {
                // Try the next format.
            }
        }
        return null
    }
}
