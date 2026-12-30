package com.mohgwatch.phone.service

import com.mohgwatch.core.model.GlucoseReading

/** Remembers which readings were already handed to the watch, so its whole chart is not resent with every reading. */
internal class WatchHistoryTracker {
    private var source: String? = null
    private var sent = HashSet<Long>()
    private var fullAt: Long? = null

    /** The hourly refresh covers a disconnection too short to be noticed between two checks. */
    @Synchronized fun needsFull(source: String?, timestamps: List<Long>, elapsedMillis: Long): Boolean {
        val last = fullAt ?: return true
        return source != this.source || elapsedMillis - last >= REFRESH_MS || !sent.containsAll(timestamps)
    }

    @Synchronized fun fullSent(source: String?, timestamps: List<Long>, elapsedMillis: Long) {
        this.source = source
        sent = timestamps.toHashSet()
        fullAt = elapsedMillis
    }

    @Synchronized fun readingSent(timestamp: Long) {
        sent += timestamp
    }

    @Synchronized fun reset() {
        fullAt = null
    }

    companion object {
        private const val REFRESH_MS = 60 * 60_000L
        private const val TAIL_MS = 30 * 60_000L

        /**
         * The watch can drop a delivered reading (its clock behind, a failed write), so between whole charts
         * the last half hour goes out every time; the watch merges it into what it has.
         */
        fun tail(history: List<GlucoseReading>): List<GlucoseReading> {
            val newest = history.maxOfOrNull { it.timestamp } ?: return emptyList()
            return history.filter { it.timestamp >= newest - TAIL_MS }
        }
    }
}
