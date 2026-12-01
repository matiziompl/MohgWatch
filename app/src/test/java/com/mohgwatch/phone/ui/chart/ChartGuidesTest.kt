package com.mohgwatch.phone.ui.chart

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ChartGuidesTest {
    @Test fun `grid starts at the base and repeats every step up to the top of the scale`() {
        assertEquals(listOf(100f, 150f, 200f, 250f), ChartScale.gridLines(100, 50, 50f, 250f))
        assertEquals(listOf(120f, 200f, 280f), ChartScale.gridLines(120, 80, 50f, 300f))
        assertEquals(emptyList<Float>(), ChartScale.gridLines(300, 50, 50f, 250f))
    }

    @Test fun `grid never draws below the visible scale`() {
        assertEquals(listOf(50f, 100f), ChartScale.gridLines(40, 10, 50f, 100f).filter { it % 50f == 0f })
        assertEquals(50f, ChartScale.gridLines(40, 10, 50f, 100f).first())
    }

    @Test fun `nearest picks the closest timestamp`() {
        val times = listOf(100L, 200L, 300L)
        assertNull(ChartScale.nearestIndex(emptyList(), 150L))
        assertEquals(0, ChartScale.nearestIndex(times, 0L))
        assertEquals(0, ChartScale.nearestIndex(times, 149L))
        assertEquals(1, ChartScale.nearestIndex(times, 151L))
        assertEquals(1, ChartScale.nearestIndex(times, 200L))
        assertEquals(2, ChartScale.nearestIndex(times, 999L))
    }
}
