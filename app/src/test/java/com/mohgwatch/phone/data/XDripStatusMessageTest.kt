package com.mohgwatch.phone.data

import org.junit.Assert.assertTrue
import org.junit.Test

class XDripStatusMessageTest {
    private val now = 10_000_000L
    private val stale = 15 * 60_000L

    @Test fun `recent unconfirmed broadcasts point to the Web Service`() {
        val status = XDripStatusStore.Status(lastBroadcastAt = now - 60_000L, lastConfirmedAt = now - 30 * 60_000L)
        assertTrue(XDripStatusStore.missingDataMessage(status, 30, now, stale).contains("Web Service ich nie potwierdza"))
    }

    @Test fun `no recent broadcasts point to broadcast settings`() {
        val confirmed = XDripStatusStore.Status(lastBroadcastAt = now - 20 * 60_000L, lastConfirmedAt = now - 20 * 60_000L)
        assertTrue(XDripStatusStore.missingDataMessage(confirmed, 20, now, stale).startsWith("Brak broadcastów z xDrip+ — ostatni odczyt ma 20 min"))
        val oldUnconfirmed = XDripStatusStore.Status(lastBroadcastAt = now - 16 * 60_000L, lastConfirmedAt = 0L)
        assertTrue(XDripStatusStore.missingDataMessage(oldUnconfirmed, null, now, stale).startsWith("Brak broadcastów z xDrip+."))
    }
}
