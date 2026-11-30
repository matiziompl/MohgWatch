package com.mohgwatch.phone.ui.chart

import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Test

class ChartScaleTest {
    @Test fun `scale stays 50-250 and grows in steps of 50 to fit the data`() {
        fun range(vararg values: Float) = ChartScale.of(0, 1000, values.toList(), low = 70f, high = 180f)
            .let { it.minMgDl to it.maxMgDl }
        assertEquals(50f to 250f, range())
        assertEquals(50f to 250f, range(50f, 250f))
        assertEquals(0f to 250f, range(34f))
        assertEquals(50f to 250f, range(223f))
        assertEquals(50f to 300f, range(274f))
        assertEquals(50f to 350f, range(333f))
        assertEquals(0f to 350f, range(34f, 333f))
    }

    @Test fun `scale still fits thresholds outside the default range`() {
        val scale = ChartScale.of(0, 1000, listOf(120f), low = 40f, high = 260f)
        assertEquals(0f, scale.minMgDl)
        assertEquals(300f, scale.maxMgDl)
    }

    @Test fun `coordinates map time to width and value to inverted height`() {
        val scale = ChartScale(0, 100, 0f, 200f)
        assertEquals(50f, scale.x(50, 100f))
        assertEquals(100f, scale.y(0f, 100f))
        assertEquals(0f, scale.y(400f, 100f))
        assertEquals(50f, scale.y(100f, 100f))
    }

    @Test fun `bands follow the thresholds used on the Status screen`() {
        assertEquals(GlucoseBand.LOW, ChartScale.band(69f, 70f, 180f, 250f))
        assertEquals(GlucoseBand.NORMAL, ChartScale.band(180f, 70f, 180f, 250f))
        assertEquals(GlucoseBand.HIGH, ChartScale.band(181f, 70f, 180f, 250f))
        assertEquals(GlucoseBand.VERY_HIGH, ChartScale.band(251f, 70f, 180f, 250f))
    }

    @Test fun `hour ticks use local full hours`() {
        val zone = ZoneId.of("Europe/Warsaw")
        val from = Instant.parse("2026-01-15T05:30:00Z").toEpochMilli() // 06:30 local
        val to = Instant.parse("2026-01-15T11:30:00Z").toEpochMilli()   // 12:30 local
        val hours = ChartScale.hourTicks(from, to, zone, 2).map { Instant.ofEpochMilli(it).atZone(zone).hour }
        assertEquals(listOf(8, 10, 12), hours)
    }
}
