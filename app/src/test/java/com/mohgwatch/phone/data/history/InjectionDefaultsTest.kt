package com.mohgwatch.phone.data.history

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class InjectionDefaultsTest {
    @Test fun `the next meal follows the last main meal`() {
        assertEquals(MealType.LUNCH, InjectionForm.nextMeal(MealType.BREAKFAST))
        assertEquals(MealType.DINNER, InjectionForm.nextMeal(MealType.LUNCH))
        assertEquals(MealType.BREAKFAST, InjectionForm.nextMeal(MealType.DINNER))
        assertNull(InjectionForm.nextMeal(null))
    }

    @Test fun `wheel offers 0,1 to 10 in steps of 0,1, largest first`() {
        val values = InjectionForm.MULTIPLIER_WHEEL
        assertEquals(100, values.size)
        assertEquals("10,0", values.first())
        assertEquals("0,1", values.last())
        assertEquals("1,1", values[89])
    }

    @Test fun `wheel starts at the typed multiplier rounded to 0,1`() {
        fun at(text: String) = InjectionForm.MULTIPLIER_WHEEL[InjectionForm.wheelIndex(text)]
        assertEquals("1,1", at("1,1"))
        assertEquals("1,3", at("1.25"))
        assertEquals("1,0", at(""))
        assertEquals("1,0", at("abc"))
        assertEquals("10,0", at("12"))
        assertEquals("0,1", at("0,01"))
    }
}
