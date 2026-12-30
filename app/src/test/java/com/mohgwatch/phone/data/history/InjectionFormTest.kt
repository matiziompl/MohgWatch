package com.mohgwatch.phone.data.history

import com.mohgwatch.phone.data.history.InjectionField.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InjectionFormTest {
    private val now = 1_800_000_000_000L
    private fun bolus(carbs: String = "", insulin: String = "", multiplier: String = "", note: String = "") =
        InjectionDraft(type = InjectionType.BOLUS, timestamp = now, meal = MealType.LUNCH,
            carbs = carbs, insulin = insulin, multiplier = multiplier, note = note)

    @Test fun `bolus shows all fields and night only date, insulin and note`() {
        assertEquals(listOf(TIME, MEAL, CARBS, INSULIN, MULTIPLIER, NOTE), InjectionForm.fields(InjectionType.BOLUS))
        assertEquals(listOf(TIME, INSULIN, NOTE), InjectionForm.fields(InjectionType.NIGHT))
    }

    @Test fun `decimals accept comma and dot with at most two places`() {
        assertEquals(0.5, InjectionForm.parseDecimal("0,5")!!, 0.0)
        assertEquals(6.25, InjectionForm.parseDecimal(" 6.25 ")!!, 0.0)
        assertEquals(12.0, InjectionForm.parseDecimal("12")!!, 0.0)
        listOf("", "1,2,3", "1.234", "-1", "abc", ",5", "1e3").forEach { assertNull(it, InjectionForm.parseDecimal(it)) }
    }

    @Test fun `insulin is required and optional fields may stay empty`() {
        val missing = InjectionForm.validate(bolus(), now)
        assertNull(missing.injection)
        assertEquals(mapOf(INSULIN to FieldError.REQUIRED), missing.errors)
        val ok = InjectionForm.validate(bolus(insulin = "4,5"), now).injection!!
        assertEquals(4.5, ok.insulinUnits, 0.0)
        assertNull(ok.carbsGrams)
        assertNull(ok.multiplier)
    }

    @Test fun `values outside sensible ranges are rejected`() {
        val result = InjectionForm.validate(bolus(carbs = "501", insulin = "0", multiplier = "11"), now)
        assertEquals(mapOf(CARBS to FieldError.OUT_OF_RANGE, INSULIN to FieldError.OUT_OF_RANGE,
            MULTIPLIER to FieldError.OUT_OF_RANGE), result.errors)
        assertEquals(mapOf(INSULIN to FieldError.INVALID_NUMBER), InjectionForm.validate(bolus(insulin = "1,2,3"), now).errors)
    }

    @Test fun `future time and overlong note are rejected`() {
        val future = bolus(insulin = "2").copy(timestamp = now + 6 * 60_000)
        assertEquals(mapOf(TIME to FieldError.IN_FUTURE), InjectionForm.validate(future, now).errors)
        assertTrue(InjectionForm.validate(bolus(insulin = "2").copy(timestamp = now + 4 * 60_000), now).errors.isEmpty())
        assertEquals(mapOf(NOTE to FieldError.TOO_LONG), InjectionForm.validate(bolus(insulin = "2", note = "x".repeat(1001)), now).errors)
    }

    @Test fun `night injection drops hidden bolus fields`() {
        val draft = bolus(carbs = "55", insulin = "3", multiplier = "1,2", note = "lantus").copy(type = InjectionType.NIGHT)
        val injection = InjectionForm.validate(draft, now).injection!!
        assertEquals(Injection(timestamp = now, type = InjectionType.NIGHT, insulinUnits = 3.0, note = "lantus"), injection)
    }

    @Test fun `hidden invalid bolus fields do not block a night injection`() {
        val draft = bolus(carbs = "abc", insulin = "3").copy(type = InjectionType.NIGHT)
        assertTrue(InjectionForm.validate(draft, now).errors.isEmpty())
    }

    @Test fun `hint is carbs over ten times multiplier rounded to the step`() {
        val hint = InjectionForm.suggestion(bolus(carbs = "55", multiplier = "1,2"), 0.5f)!!
        assertEquals(5.5, hint.exchanges, 0.0)
        assertEquals(6.6, hint.exact, 0.0)
        assertEquals(6.5, hint.units, 0.0)
        assertEquals(6.6, InjectionForm.suggestion(bolus(carbs = "55", multiplier = "1,2"), 0.1f)!!.units, 0.0)
        assertEquals(7.0, InjectionForm.suggestion(bolus(carbs = "55", multiplier = "1,2"), 1f)!!.units, 0.0)
        assertEquals(6.5, InjectionForm.suggestion(bolus(carbs = "50", multiplier = "1,3"), 0.5f)!!.units, 0.0)
    }

    @Test fun `no hint without carbs, without multiplier, for night or when it rounds to zero`() {
        assertNull(InjectionForm.suggestion(bolus(multiplier = "1,2"), 0.5f))
        assertNull(InjectionForm.suggestion(bolus(carbs = "55"), 0.5f))
        assertNull(InjectionForm.suggestion(bolus(carbs = "55", multiplier = "x"), 0.5f))
        assertNull(InjectionForm.suggestion(bolus(carbs = "55", multiplier = "1,2").copy(type = InjectionType.NIGHT), 0.5f))
        assertNull(InjectionForm.suggestion(bolus(carbs = "1", multiplier = "1"), 0.5f))
    }

    @Test fun `saving with an empty insulin field never uses the hint`() {
        val draft = bolus(carbs = "55", multiplier = "1,2")
        assertTrue(InjectionForm.suggestion(draft, 0.5f) != null)
        val result = InjectionForm.validate(draft, now)
        assertNull(result.injection)
        assertEquals(FieldError.REQUIRED, result.errors[INSULIN])
    }

    @Test fun `accepting the hint fills the insulin field`() {
        val draft = bolus(carbs = "55", multiplier = "1,2")
        val accepted = InjectionForm.accept(draft, InjectionForm.suggestion(draft, 0.5f)!!.units)
        assertEquals("6,5", accepted.insulin)
        assertEquals(6.5, InjectionForm.validate(accepted, now).injection!!.insulinUnits, 0.0)
    }

    @Test fun `choosing a meal fills its multiplier as an editable value`() {
        val multipliers = mapOf(MealType.BREAKFAST to "1,1", MealType.LUNCH to "1,2")
        val draft = bolus(multiplier = "0,9")
        val lunch = InjectionForm.withMeal(draft, MealType.LUNCH, multipliers)
        assertEquals(MealType.LUNCH, lunch.meal)
        assertEquals("1,2", lunch.multiplier)
        assertEquals("1,5", lunch.copy(multiplier = "1,5").multiplier)
        // No configured value (snack, or no meal): the current multiplier stays.
        assertEquals("1,2", InjectionForm.withMeal(lunch, MealType.SNACK, multipliers).multiplier)
        assertEquals("1,2", InjectionForm.withMeal(lunch, null, multipliers).multiplier)
        assertEquals("1,1", InjectionForm.withMeal(lunch, MealType.BREAKFAST, multipliers).multiplier)
    }

    @Test fun `editing round trips an injection into the form`() {
        val stored = Injection(id = 7, timestamp = now, type = InjectionType.BOLUS, meal = MealType.SNACK,
            carbsGrams = 20.0, insulinUnits = 2.0, multiplier = 1.25, note = "n")
        val draft = InjectionDraft.of(stored)
        assertEquals("20", draft.carbs)
        assertEquals("1,25", draft.multiplier)
        assertEquals(stored, InjectionForm.validate(draft, now).injection)
    }

    @Test fun `a hint above the allowed insulin range is hidden and reported instead of clamped`() {
        val draft = bolus(carbs = "300", multiplier = "4")
        assertNull(InjectionForm.suggestion(draft, 0.5f))
        assertTrue(InjectionForm.suggestionTooLarge(draft, 0.5f))
        // Exactly the maximum is still offered; missing data is not an excessive hint.
        val max = bolus(carbs = "250", multiplier = "4")
        assertEquals(100.0, InjectionForm.suggestion(max, 0.5f)!!.units, 0.0)
        assertEquals(false, InjectionForm.suggestionTooLarge(max, 0.5f))
        assertEquals(false, InjectionForm.suggestionTooLarge(bolus(carbs = "300"), 0.5f))
    }

    @Test fun `editing keeps two decimals of carbohydrates`() {
        val stored = Injection(id = 7, timestamp = now, type = InjectionType.BOLUS, carbsGrams = 20.25, insulinUnits = 2.0)
        assertEquals("20,25", InjectionDraft.of(stored).carbs)
        assertEquals(stored, InjectionForm.validate(InjectionDraft.of(stored), now).injection)
    }

    @Test fun `basal hint is the dose from settings, only for a basal injection`() {
        val night = bolus().copy(type = InjectionType.NIGHT)
        assertEquals(12.0, InjectionForm.basalHint(night, "12")!!, 0.0)
        assertEquals(12.5, InjectionForm.basalHint(night, "12,5")!!, 0.0)
        assertEquals("12,5", InjectionForm.accept(night, InjectionForm.basalHint(night, "12,5")!!).insulin)
        assertNull(InjectionForm.basalHint(bolus(), "12"))
    }

    @Test fun `no basal hint without a dose that can be saved`() {
        val night = bolus().copy(type = InjectionType.NIGHT)
        listOf("", "0", "abc", "101").forEach { assertNull(it, InjectionForm.basalHint(night, it)) }
    }
}
