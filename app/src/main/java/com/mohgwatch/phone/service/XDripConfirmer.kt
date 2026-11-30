package com.mohgwatch.phone.service

import com.mohgwatch.core.api.XDrip
import com.mohgwatch.core.model.GlucoseReading
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Android does not reveal the xDrip+ sender, so a broadcast is only a trigger: values come from the
 * xDrip+ Web Service on 127.0.0.1, which another app can serve only while xDrip+ does not hold the port.
 */
internal class XDripConfirmer(
    private val now: () -> Long = System::currentTimeMillis,
    private val windowMs: Long = 20_000L,
    private val retryDelayMs: Long = 3_000L,
    private val retries: Int = 2,
    private val maxPending: Int = 50
) {
    /** [readings] are trusted values; [unconfirmed] broadcasts never appeared in the Web Service. */
    data class Outcome(
        val readings: List<GlucoseReading>,
        val unconfirmed: List<GlucoseReading>,
        val webServiceAvailable: Boolean?,
        val confirmed: Int
    )

    private class Candidate(val reading: GlucoseReading, val verifiedSender: Boolean)

    private val pending = ArrayList<Candidate>()
    private val mutex = Mutex()
    @Volatile private var lastFetchAt: Long? = null

    fun offer(reading: GlucoseReading, verifiedSender: Boolean) = synchronized(pending) {
        pending += Candidate(reading, verifiedSender)
        // A flood only evicts old candidates; the newest Web Service values are read regardless.
        if (pending.size > maxPending) {
            pending.sortBy { it.reading.timestamp }
            repeat(pending.size - maxPending) { pending.removeAt(0) }
        }
    }

    private fun drain(): List<Candidate> = synchronized(pending) { pending.toList().also { pending.clear() } }

    /** One Web Service read covers every waiting broadcast; bursts are merged after the window, never dropped. */
    suspend fun confirm(fetch: suspend () -> List<GlucoseReading>?): Outcome? = mutex.withLock {
        if (synchronized(pending) { pending.isEmpty() }) return null
        lastFetchAt?.let { delay((it + windowMs - now()).coerceAtLeast(0L)) }
        val batch = drain()
        val verified = batch.filter { it.verifiedSender }.map { it.reading }
        val candidates = batch.filterNot { it.verifiedSender }.map { it.reading }
        if (candidates.isEmpty()) return Outcome(verified.sortedBy { it.timestamp }, emptyList(), null, verified.size)
        val newest = candidates.maxBy { it.timestamp }
        var entries: List<GlucoseReading>? = null
        // xDrip+ may broadcast just before the Web Service sees the reading.
        for (attempt in 0..retries) {
            if (attempt > 0) delay(retryDelayMs)
            lastFetchAt = now()
            entries = fetch()
            if (entries?.any { XDrip.matches(newest, it) } == true) break
        }
        val confirmed = entries.orEmpty()
        val unconfirmed = candidates.filter { candidate -> confirmed.none { XDrip.matches(candidate, it) } }
        Outcome(
            readings = (verified + confirmed).distinctBy { it.timestamp }.sortedBy { it.timestamp },
            unconfirmed = unconfirmed,
            webServiceAvailable = entries != null,
            confirmed = verified.size + candidates.size - unconfirmed.size
        )
    }
}
