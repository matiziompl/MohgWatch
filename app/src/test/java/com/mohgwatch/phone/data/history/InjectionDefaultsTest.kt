package com.mohgwatch.phone.data.history

import org.junit.Assert.assertEquals
import org.junit.Test

class InjectionDefaultsTest {
    private fun bolus(meal: MealType) = CycleEntry(InjectionType.BOLUS, meal)
    private val night = CycleEntry(InjectionType.NIGHT, null)

    @Test fun `without night the cycle is breakfast, lunch, dinner`() {
        assertEquals(InjectionType.BOLUS to MealType.LUNCH, InjectionForm.nextDefault(bolus(MealType.BREAKFAST), false))
        assertEquals(InjectionType.BOLUS to MealType.DINNER, InjectionForm.nextDefault(bolus(MealType.LUNCH), false))
        assertEquals(InjectionType.BOLUS to MealType.BREAKFAST, InjectionForm.nextDefault(bolus(MealType.DINNER), false))
        assertEquals(InjectionType.BOLUS to null, InjectionForm.nextDefault(null, false))
    }

    @Test fun `with night the dinner is followed by the night injection, then breakfast`() {
        assertEquals(InjectionType.NIGHT to null, InjectionForm.nextDefault(bolus(MealType.DINNER), true))
        assertEquals(InjectionType.BOLUS to MealType.BREAKFAST, InjectionForm.nextDefault(night, true))
        assertEquals(InjectionType.BOLUS to MealType.LUNCH, InjectionForm.nextDefault(bolus(MealType.BREAKFAST), true))
    }

    @Test fun `multiplier wheel offers 0,1 to 10 in steps of 0,1, largest first`() {
        val values = InjectionForm.stepValues(0.1, 10.0)
        assertEquals(100, values.size)
        assertEquals("10,0", values.first())
        assertEquals("0,1", values.last())
        assertEquals("1,1", values[89])
    }

    @Test fun `insulin wheel follows the pen step`() {
        assertEquals(listOf("100,0", "0,5"), InjectionForm.stepValues(0.5, 100.0).let { listOf(it.first(), it.last()) })
        assertEquals(200, InjectionForm.stepValues(0.5, 100.0).size)
        assertEquals(listOf("100", "1"), InjectionForm.stepValues(1.0, 100.0).let { listOf(it.first(), it.last()) })
    }

    @Test fun `wheel starts at the value rounded to the step and clamped`() {
        fun at(step: Double, max: Double, value: Double) = InjectionForm.stepValues(step, max)[InjectionForm.wheelIndex(step, max, value)]
        assertEquals("1,1", at(0.1, 10.0, 1.1))
        assertEquals("1,3", at(0.1, 10.0, 1.25))
        assertEquals("10,0", at(0.1, 10.0, 12.0))
        assertEquals("0,1", at(0.1, 10.0, 0.01))
        assertEquals("6,5", at(0.5, 100.0, 6.3))
        assertEquals("6,0", at(0.5, 100.0, 6.2))
        assertEquals("7", at(1.0, 100.0, 6.5))
    }
}
