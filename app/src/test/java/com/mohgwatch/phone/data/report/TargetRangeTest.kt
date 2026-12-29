package com.mohgwatch.phone.data.report

import com.mohgwatch.core.model.GlucoseUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TargetRangeTest {
    @Test fun `default range is the consensus 70 to 180`() {
        assertEquals(70f, TargetRange.DEFAULT_LOW)
        assertEquals(180f, TargetRange.DEFAULT_HIGH)
    }

    @Test fun `parses mg per dL and mmol with a decimal comma`() {
        assertEquals(80f, TargetRange.parse("80", GlucoseUnit.MG_DL))
        assertEquals(180f, TargetRange.parse(" 180 ", GlucoseUnit.MG_DL))
        // 4,4 mmol/L is 79.3 mg/dL; values are rounded to whole mg/dL.
        assertEquals(79f, TargetRange.parse("4,4", GlucoseUnit.MMOL_L))
        assertEquals(180f, TargetRange.parse("10.0", GlucoseUnit.MMOL_L))
        assertNull(TargetRange.parse("", GlucoseUnit.MG_DL))
        assertNull(TargetRange.parse("abc", GlucoseUnit.MG_DL))
    }

    @Test fun `formats in the chosen unit`() {
        assertEquals("80", TargetRange.format(80f, GlucoseUnit.MG_DL))
        assertEquals("4,4", TargetRange.format(80f, GlucoseUnit.MMOL_L))
    }

    @Test fun `range must sit between 54 and the very high threshold`() {
        assertTrue(TargetRange.isValid(80f, 180f, 250f))
        assertFalse(TargetRange.isValid(54f, 180f, 250f))
        assertFalse(TargetRange.isValid(180f, 180f, 250f))
        assertFalse(TargetRange.isValid(80f, 250f, 250f))
        assertFalse(TargetRange.isValid(null, 180f, 250f))
    }
}
