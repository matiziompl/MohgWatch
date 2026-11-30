package com.mohgwatch.phone.service

import com.mohgwatch.core.model.GlucoseReading
import com.mohgwatch.core.model.TrendArrow
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class XDripConfirmerTest {
    private fun reading(ts: Long, value: Float = 100f) = GlucoseReading(value, TrendArrow.STABLE, ts, false, false)
    private fun TestScope.confirmer() = XDripConfirmer(now = { testScheduler.currentTime })

    @Test fun `broadcast is accepted with the Web Service value`() = runTest {
        val c = confirmer()
        c.offer(reading(1_000_000L, value = 250f), verifiedSender = false)
        val outcome = c.confirm { listOf(reading(1_000_000L, value = 101f)) }!!
        assertEquals(listOf(101f), outcome.readings.map { it.value })
        assertTrue(outcome.unconfirmed.isEmpty())
        assertEquals(true, outcome.webServiceAvailable)
    }

    @Test fun `missing entry is retried twice every three seconds before rejection`() = runTest {
        val c = confirmer()
        var calls = 0
        c.offer(reading(1_000_000L), verifiedSender = false)
        val outcome = c.confirm { calls++; emptyList() }!!
        assertEquals(3, calls)
        assertEquals(6_000L, testScheduler.currentTime)
        assertEquals(1, outcome.unconfirmed.size)
        assertTrue(outcome.readings.isEmpty())
    }

    @Test fun `late Web Service entry is confirmed on retry within two seconds`() = runTest {
        val c = confirmer()
        var calls = 0
        c.offer(reading(1_000_000L), verifiedSender = false)
        val outcome = c.confirm { if (++calls < 2) emptyList() else listOf(reading(1_001_500L)) }!!
        assertEquals(2, calls)
        assertTrue(outcome.unconfirmed.isEmpty())
        assertEquals(1_001_500L, outcome.readings.single().timestamp)
    }

    @Test fun `unavailable Web Service rejects the broadcast and reports it`() = runTest {
        val c = confirmer()
        c.offer(reading(1_000_000L), verifiedSender = false)
        val outcome = c.confirm { null }!!
        assertEquals(false, outcome.webServiceAvailable)
        assertEquals(1, outcome.unconfirmed.size)
    }

    @Test fun `verified sender needs no Web Service read`() = runTest {
        val c = confirmer()
        c.offer(reading(1_000_000L, 90f), verifiedSender = true)
        val outcome = c.confirm { fail("no fetch expected"); null }!!
        assertEquals(listOf(90f), outcome.readings.map { it.value })
        assertNull(outcome.webServiceAvailable)
    }

    @Test fun `fake flood is merged and cannot hide the real reading`() = runTest {
        val c = confirmer()
        var calls = 0
        val real = reading(5_000_000L, 55f)
        c.offer(real, verifiedSender = false)
        repeat(200) { c.offer(reading(5_000_000L + 10_000L * (it + 1), 300f), verifiedSender = false) }
        // A second burst arrives while the first Web Service read is running.
        val fetch: suspend () -> List<GlucoseReading>? = {
            if (calls++ == 0) repeat(200) { c.offer(reading(9_000_000L + it, 300f), verifiedSender = false) }
            listOf(real)
        }
        val outcomes = (1..20).map { async { c.confirm(fetch) } }.awaitAll().filterNotNull()
        assertTrue(outcomes.any { o -> o.readings.any { it.timestamp == real.timestamp && it.value == 55f } })
        assertTrue(outcomes.none { o -> o.readings.any { it.value == 300f } })
        assertEquals(2, outcomes.size)
        assertEquals(6, calls)
        // Each round retries for its fake newest broadcast (6 s); round two first waits the 20 s window.
        assertEquals(6_000L + 20_000L + 6_000L, testScheduler.currentTime)
    }

    @Test fun `nothing pending means no read`() = runTest {
        assertNull(confirmer().confirm { fail("no fetch expected"); null })
    }
}
