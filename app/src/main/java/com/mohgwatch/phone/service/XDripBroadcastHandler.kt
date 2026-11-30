package com.mohgwatch.phone.service

import com.mohgwatch.core.api.XDrip
import com.mohgwatch.core.model.DataSource
import com.mohgwatch.core.model.GlucoseReading
import com.mohgwatch.core.model.UserSettings
import kotlinx.coroutines.CancellationException

/** Values copied from the broadcast inside onReceive. */
internal data class XDripBroadcast(
    val mgdl: Double?,
    val time: Long?,
    val slope: String?,
    val sender: String?,
    val receivedAt: Long
)

/**
 * Decides what happens to one xDrip+ broadcast. Receipt is persisted before anything that can wait or
 * fail (settings read on a cold process, parsing, diagnostics), and every outcome is persisted with its reason.
 */
internal class XDripBroadcastHandler(
    private val status: StatusSink,
    private val settings: suspend () -> UserSettings,
    private val diagnostics: (event: String, details: String) -> Unit,
    private val accept: (reading: GlucoseReading, verifiedSender: Boolean) -> Unit
) {
    interface StatusSink {
        fun received(check: XDrip.SenderCheck, sender: String?, at: Long)
        fun outcome(reason: String, rejected: Boolean)
    }

    suspend fun handle(broadcast: XDripBroadcast): String {
        val check = XDrip.checkSender(broadcast.sender)
        status.received(check, broadcast.sender, broadcast.receivedAt)
        val sender = broadcast.sender ?: "unknown"
        val where = "sender=$sender timestamp=${broadcast.time} raw=${broadcast.mgdl}"

        if (check == XDrip.SenderCheck.FOREIGN) return reject(OUTCOME_FOREIGN, where)
        val parsed = XDrip.reading(broadcast.mgdl, broadcast.time, broadcast.slope, broadcast.receivedAt)
        if (parsed is XDrip.Parsed.Invalid) return reject(parsed.reason, where)
        parsed as XDrip.Parsed.Valid

        val current = try {
            settings()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            return reject(OUTCOME_SETTINGS_ERROR, "$where error=${error.javaClass.simpleName}: ${error.message}")
        }
        if (current.dataSource != DataSource.XDRIP) {
            return ignore(OUTCOME_SOURCE_INACTIVE, "$where activeSource=${current.dataSource}")
        }
        if (!current.isSyncEnabled) return ignore(OUTCOME_SYNC_DISABLED, where)

        if (broadcast.mgdl != null && XDrip.isBoundary(broadcast.mgdl)) {
            log("XDRIP_BOUNDARY", "source=broadcast raw=${broadcast.mgdl} slope=${broadcast.slope} timestamp=${broadcast.time}")
        }
        status.outcome(OUTCOME_ACCEPTED, rejected = false)
        log("XDRIP_BROADCAST", "$where check=$check ageMs=${broadcast.receivedAt - parsed.reading.timestamp}")
        accept(parsed.reading, check == XDrip.SenderCheck.VERIFIED)
        return OUTCOME_ACCEPTED
    }

    private fun reject(reason: String, details: String): String {
        status.outcome(reason, rejected = true)
        log("XDRIP_BROADCAST_REJECTED", "reason=$reason $details")
        return reason
    }

    private fun ignore(reason: String, details: String): String {
        status.outcome(reason, rejected = false)
        log("XDRIP_BROADCAST_IGNORED", "reason=$reason $details")
        return reason
    }

    /** A diagnostics failure must never hide the broadcast or drop a valid reading. */
    private fun log(event: String, details: String) {
        try {
            diagnostics(event, details)
        } catch (_: Exception) {
        }
    }

    companion object {
        const val OUTCOME_ACCEPTED = "accepted"
        const val OUTCOME_FOREIGN = "foreign_sender"
        const val OUTCOME_SETTINGS_ERROR = "settings_error"
        const val OUTCOME_SOURCE_INACTIVE = "source_inactive"
        const val OUTCOME_SYNC_DISABLED = "sync_disabled"
    }
}
