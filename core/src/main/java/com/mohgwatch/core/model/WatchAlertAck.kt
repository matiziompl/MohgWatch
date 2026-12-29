package com.mohgwatch.core.model

/** Watch → phone: the watch has just vibrated for this alarm. [type] is LOW, HIGH or [MISSING_DATA]. */
data class WatchAlertAck(val type: String, val measurementTimestamp: Long) {
    fun toBytes(): ByteArray = "$type:$measurementTimestamp".toByteArray(Charsets.UTF_8)

    companion object {
        const val MISSING_DATA = "MISSING_DATA"

        fun fromBytes(bytes: ByteArray): WatchAlertAck? {
            val parts = String(bytes, Charsets.UTF_8).split(':')
            val timestamp = parts.getOrNull(1)?.toLongOrNull() ?: return null
            return WatchAlertAck(parts[0], timestamp).takeIf { parts.size == 2 && it.type in setOf("LOW", "HIGH", MISSING_DATA) }
        }
    }
}
