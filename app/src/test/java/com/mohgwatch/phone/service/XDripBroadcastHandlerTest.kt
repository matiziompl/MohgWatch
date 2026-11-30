package com.mohgwatch.phone.service

import androidx.test.core.app.ApplicationProvider
import com.mohgwatch.core.api.XDrip
import com.mohgwatch.core.model.DataSource
import com.mohgwatch.core.model.GlucoseReading
import com.mohgwatch.core.model.UserSettings
import com.mohgwatch.phone.data.XDripStatusStore
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class XDripBroadcastHandlerTest {
    private val now = 1_796_051_132_183L
    private val xdrip = UserSettings(dataSource = DataSource.XDRIP)
    private val events = mutableListOf<String>()
    private val accepted = mutableListOf<GlucoseReading>()

    private inner class Sink : XDripBroadcastHandler.StatusSink {
        override fun received(check: XDrip.SenderCheck, sender: String?, at: Long) { events += "received:$check" }
        override fun outcome(reason: String, rejected: Boolean) { events += "outcome:$reason:$rejected" }
    }

    private fun handler(settings: suspend () -> UserSettings, diagnostics: (String, String) -> Unit = { e, d -> events += "diag:$e $d" }) =
        XDripBroadcastHandler(Sink(), settings, diagnostics) { reading, _ -> accepted += reading }

    private fun broadcast(mgdl: Double? = 100.0, sender: String? = null) =
        XDripBroadcast(mgdl, now - 500, "Flat", sender, now)

    @Test fun `cold start records receipt before the slow settings read and accepts the reading`() = runTest {
        val settingsLoaded = CompletableDeferred<UserSettings>()
        val result = async { handler({ settingsLoaded.await() }).handle(broadcast()) }
        runCurrent()
        // DataStore is still reading from disk: receipt is already stored, nothing decided yet.
        assertEquals(listOf("received:UNKNOWN"), events)
        settingsLoaded.complete(xdrip)
        assertEquals(XDripBroadcastHandler.OUTCOME_ACCEPTED, result.await())
        assertEquals("outcome:accepted:false", events[1])
        assertEquals(100f, accepted.single().value)
    }

    @Test fun `failed settings read still records receipt and a rejection with its reason`() = runTest {
        val outcome = handler({ throw java.io.IOException("datastore") }).handle(broadcast())
        assertEquals(XDripBroadcastHandler.OUTCOME_SETTINGS_ERROR, outcome)
        assertEquals("received:UNKNOWN", events[0])
        assertEquals("outcome:settings_error:true", events[1])
        assertTrue(events[2].startsWith("diag:XDRIP_BROADCAST_REJECTED reason=settings_error"))
        assertTrue(accepted.isEmpty())
    }

    @Test fun `inactive source and disabled sync are skips with a reason, not rejections`() = runTest {
        assertEquals("source_inactive", handler({ UserSettings() }).handle(broadcast()))
        assertTrue(events.any { it == "diag:XDRIP_BROADCAST_IGNORED reason=source_inactive sender=unknown timestamp=${now - 500} raw=100.0 activeSource=LIBRE_LINK_UP" })
        events.clear()
        assertEquals("sync_disabled", handler({ xdrip.copy(isSyncEnabled = false) }).handle(broadcast()))
        assertEquals(listOf("received:UNKNOWN", "outcome:sync_disabled:false"), events.take(2))
        assertTrue(accepted.isEmpty())
    }

    @Test fun `foreign sender is rejected without reading settings`() = runTest {
        var settingsRead = false
        val outcome = handler({ settingsRead = true; xdrip }).handle(broadcast(sender = "com.evil.app"))
        assertEquals(XDripBroadcastHandler.OUTCOME_FOREIGN, outcome)
        assertEquals(listOf("received:FOREIGN", "outcome:foreign_sender:true"), events.take(2))
        assertTrue(!settingsRead)
    }

    @Test fun `invalid broadcast is rejected with the parser reason`() = runTest {
        assertEquals("missing_value", handler({ xdrip }).handle(broadcast(mgdl = null)))
        assertEquals(listOf("received:UNKNOWN", "outcome:missing_value:true"), events.take(2))
    }

    @Test fun `broken diagnostics never hide the broadcast or drop the reading`() = runTest {
        val outcome = handler({ xdrip }, diagnostics = { _, _ -> error("journal full") }).handle(broadcast())
        assertEquals(XDripBroadcastHandler.OUTCOME_ACCEPTED, outcome)
        assertEquals(listOf("received:UNKNOWN", "outcome:accepted:false"), events)
        assertEquals(1, accepted.size)
    }

    @Test fun `status store keeps receipt, outcome and rejected count`() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        XDripStatusStore.recordBroadcast(context, XDrip.SenderCheck.UNKNOWN, null, now)
        XDripStatusStore.recordOutcome(context, "source_inactive", rejected = false)
        XDripStatusStore.read(context).let {
            assertEquals(now, it.lastBroadcastAt)
            assertEquals("source_inactive", it.lastOutcome)
            assertEquals(0, it.rejectedCount)
        }
        XDripStatusStore.recordBroadcast(context, XDrip.SenderCheck.UNKNOWN, null, now + 1)
        assertNull(XDripStatusStore.read(context).lastOutcome)
        XDripStatusStore.recordOutcome(context, "missing_value", rejected = true)
        assertEquals(1, XDripStatusStore.read(context).rejectedCount)
    }
}
