package com.mohgwatch.phone.data

import android.content.Context
import android.content.SharedPreferences
import com.mohgwatch.core.api.XDrip
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/** What the xDrip+ source screen shows; written by the broadcast receiver and the sync service. */
object XDripStatusStore {
    data class Status(
        val lastBroadcastAt: Long = 0L,
        val lastSender: String? = null,
        val lastSenderCheck: XDrip.SenderCheck? = null,
        val lastConfirmedAt: Long = 0L,
        val rejectedCount: Int = 0,
        val webServiceAvailable: Boolean? = null,
        val webServiceCheckedAt: Long = 0L,
        /** Reason code of the last broadcast's outcome (accepted, source_inactive, foreign_sender…). */
        val lastOutcome: String? = null
    )

    private const val NAME = "mohgwatch_xdrip_status"
    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(NAME, Context.MODE_PRIVATE)

    fun read(context: Context): Status = prefs(context).let { p ->
        Status(
            lastBroadcastAt = p.getLong("last_broadcast_at", 0L),
            lastSender = p.getString("last_sender", null),
            lastSenderCheck = p.getString("last_sender_check", null)?.let { runCatching { XDrip.SenderCheck.valueOf(it) }.getOrNull() },
            lastConfirmedAt = p.getLong("last_confirmed_at", 0L),
            rejectedCount = p.getInt("rejected_count", 0),
            webServiceAvailable = if (p.contains("ws_available")) p.getBoolean("ws_available", false) else null,
            webServiceCheckedAt = p.getLong("ws_checked_at", 0L),
            lastOutcome = p.getString("last_outcome", null)
        )
    }

    fun observe(context: Context): Flow<Status> = callbackFlow {
        val p = prefs(context)
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> trySend(read(context)) }
        p.registerOnSharedPreferenceChangeListener(listener)
        trySend(read(context))
        awaitClose { p.unregisterOnSharedPreferenceChangeListener(listener) }
    }

    /**
     * First step for every broadcast, before settings are read. Written with commit(): Android freezes the
     * process seconds after the receiver finishes, so a deferred write could be lost.
     */
    fun recordBroadcast(context: Context, check: XDrip.SenderCheck, sender: String?, now: Long = System.currentTimeMillis()) {
        prefs(context).edit().putLong("last_broadcast_at", now).putString("last_sender", sender)
            .putString("last_sender_check", check.name).remove("last_outcome").commit()
    }

    fun recordOutcome(context: Context, reason: String, rejected: Boolean) = synchronized(this) {
        val p = prefs(context)
        val edit = p.edit().putString("last_outcome", reason)
        if (rejected) edit.putInt("rejected_count", p.getInt("rejected_count", 0) + 1)
        edit.commit()
        Unit
    }

    fun recordRejected(context: Context, count: Int = 1) = synchronized(this) {
        val p = prefs(context)
        p.edit().putInt("rejected_count", p.getInt("rejected_count", 0) + count).apply()
    }

    fun recordConfirmed(context: Context, now: Long = System.currentTimeMillis()) =
        prefs(context).edit().putLong("last_confirmed_at", now).apply()

    fun recordWebService(context: Context, available: Boolean, now: Long = System.currentTimeMillis()) =
        prefs(context).edit().putBoolean("ws_available", available).putLong("ws_checked_at", now).apply()

    /** The two missing-data cases need different fixes in xDrip+, so the message names the failing part. */
    fun missingDataMessage(status: Status, readingAgeMinutes: Long?, now: Long, staleAfterMillis: Long): String =
        if (status.lastBroadcastAt > status.lastConfirmedAt && now - status.lastBroadcastAt < staleAfterMillis) {
            "Broadcasty z xDrip+ przychodzą, ale Web Service ich nie potwierdza. Sprawdź xDrip Web Service w xDrip+."
        } else {
            "Brak broadcastów z xDrip+" + (readingAgeMinutes?.let { " — ostatni odczyt ma $it min" } ?: "") +
                ". Sprawdź „Broadcast locally” w xDrip+."
        }
}
