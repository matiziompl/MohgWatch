package com.mohgwatch.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WatchAlertAckTest {
    @Test fun confirmationSurvivesTheTransport() {
        for (type in listOf("LOW", "HIGH", WatchAlertAck.MISSING_DATA)) {
            val ack = WatchAlertAck(type, 1_800_000_000_000L)
            assertEquals(ack, WatchAlertAck.fromBytes(ack.toBytes()))
        }
    }

    @Test fun malformedMessagesConfirmNothing() {
        for (text in listOf("", "LOW", "LOW:", "LOW:abc", "STABLE:1", "LOW:1:2", ":1")) {
            assertNull(text, WatchAlertAck.fromBytes(text.toByteArray()))
        }
    }
}
