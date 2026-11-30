package com.mohgwatch.core.api

import com.mohgwatch.core.api.XDrip.Parsed
import com.mohgwatch.core.model.TrendArrow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class XDripTest {
    private val now = 1_800_000_000_000L

    private fun valid(mgdl: Double?, slope: String? = "Flat", time: Long? = now - 60_000L) =
        (XDrip.reading(mgdl, time, slope, now) as Parsed.Valid).reading

    private fun invalid(mgdl: Double?, slope: String? = "Flat", time: Long? = now - 60_000L) =
        (XDrip.reading(mgdl, time, slope, now) as Parsed.Invalid).reason

    @Test fun `broadcast values become readings with time and trend`() {
        val reading = valid(123.6, "FortyFiveUp")
        assertEquals(124f, reading.value)
        assertEquals(now - 60_000L, reading.timestamp)
        assertEquals(TrendArrow.RISING, reading.trendArrow)
        assertFalse(reading.isLow || reading.isHigh)
    }

    @Test fun `missing value from noise block, missing time and future time are rejected`() {
        assertEquals("missing_value", invalid(null))
        assertEquals("missing_time", invalid(100.0, time = null))
        assertEquals("missing_time", invalid(100.0, time = 0L))
        assertEquals("future_time", invalid(100.0, time = now + XDrip.FUTURE_TOLERANCE_MS + 1))
        assertEquals(now + XDrip.FUTURE_TOLERANCE_MS, valid(100.0, time = now + XDrip.FUTURE_TOLERANCE_MS).timestamp)
    }

    @Test fun `implausible values and the xDrip error marker are rejected`() {
        assertEquals("value_out_of_range", invalid(0.0))
        assertEquals("value_out_of_range", invalid(-5.0))
        assertEquals("value_out_of_range", invalid(601.0))
        assertEquals("value_out_of_range", invalid(Double.NaN))
        assertEquals("xdrip_error_marker", invalid(38.0, "9"))
        assertTrue(valid(38.0, "Flat").isLow)
    }

    @Test fun `LOW below 40 and HIGH from 400 follow xDrip display`() {
        assertTrue(valid(39.0).isLow)
        assertFalse(valid(40.0).isLow)
        assertFalse(valid(399.0).isHigh)
        assertTrue(valid(400.0).isHigh)
        assertTrue(XDrip.isBoundary(45.0) && XDrip.isBoundary(395.0))
        assertFalse(XDrip.isBoundary(46.0) || XDrip.isBoundary(394.0))
    }

    @Test fun `xDrip slope names map to five arrows and invalid names to unknown`() {
        mapOf("DoubleUp" to TrendArrow.RISING_FAST, "SingleUp" to TrendArrow.RISING_FAST,
            "FortyFiveUp" to TrendArrow.RISING, "Flat" to TrendArrow.STABLE,
            "FortyFiveDown" to TrendArrow.FALLING, "SingleDown" to TrendArrow.FALLING_FAST,
            "DoubleDown" to TrendArrow.FALLING_FAST).forEach { (name, arrow) ->
            assertEquals(name, arrow, TrendArrow.fromDexcomName(name))
        }
        listOf("NOT COMPUTABLE", "NOT_COMPUTABLE", "RATE OUT OF RANGE", "OUT OF RANGE", "NONE",
            "NotComputable", "RateOutOfRange", "9", "", null).forEach {
            assertEquals(TrendArrow.UNKNOWN, TrendArrow.fromDexcomName(it))
        }
    }

    @Test fun `sender check accepts only xDrip and treats a hidden sender as unknown`() {
        assertEquals(XDrip.SenderCheck.VERIFIED, XDrip.checkSender("com.eveningoutpost.dexdrip"))
        assertEquals(XDrip.SenderCheck.FOREIGN, XDrip.checkSender("com.example.fake"))
        assertEquals(XDrip.SenderCheck.UNKNOWN, XDrip.checkSender(null))
    }

    @Test fun `timestamps match within two seconds`() {
        val broadcast = valid(100.0, time = now - 10_000L)
        assertTrue(XDrip.matches(broadcast, valid(101.0, time = now - 8_000L)))
        assertFalse(XDrip.matches(broadcast, valid(100.0, time = now - 7_999L)))
    }

    @Test fun `sgv json is parsed, sorted, deduplicated and skips invalid entries`() {
        val json = """[
          {"_id":"a","date":${now - 60_000},"sgv":110,"delta":1.5,"direction":"Flat","units_hint":"mgdl","collector_status":"ok"},
          {"date":${now - 360_000},"sgv":39,"direction":"NOT COMPUTABLE"},
          {"date":${now - 360_000},"sgv":39,"direction":"NOT COMPUTABLE"},
          {"date":${now - 660_000},"sgv":0,"direction":"Flat"},
          {"sgv":120},
          "garbage"
        ]"""
        val readings = XDrip.parseSgv(json, now)
        assertEquals(listOf(now - 360_000, now - 60_000), readings.map { it.timestamp })
        assertTrue(readings.first().isLow)
        assertEquals(TrendArrow.UNKNOWN, readings.first().trendArrow)
        assertEquals(110f, readings.last().value)
        assertTrue(XDrip.parseSgv("[]", now).isEmpty())
    }

    @Test fun `web service failures return null and log only the cause`() = runTest {
        val events = mutableListOf<String>()
        val service = XDripWebService({ e, d -> events += "$e $d" }) { throw java.io.IOException("refused") }
        assertNull(service.readings(XDrip.LATEST_URL, now))
        assertTrue(events.single().startsWith("XDRIP_WS_ERROR endpoint=latest cause=IOException"))
        val malformed = XDripWebService { "{not json" }
        assertNull(malformed.readings(XDrip.HISTORY_URL, now))
        val ok = XDripWebService { """[{"date":${now - 1000},"sgv":95,"direction":"Flat"}]""" }
        assertEquals(95f, ok.readings(XDrip.LATEST_URL, now)!!.single().value)
    }
}
