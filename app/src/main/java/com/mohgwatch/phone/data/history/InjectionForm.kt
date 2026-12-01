package com.mohgwatch.phone.data.history

import java.math.BigDecimal
import java.math.RoundingMode

enum class InjectionField { TIME, MEAL, CARBS, INSULIN, MULTIPLIER, NOTE }

enum class FieldError { REQUIRED, INVALID_NUMBER, OUT_OF_RANGE, IN_FUTURE, TOO_LONG }

/** Raw form state; numbers stay text so the user's input is never rewritten while typing. */
data class InjectionDraft(
    val id: Long = 0,
    val type: InjectionType,
    val timestamp: Long,
    val meal: MealType? = null,
    val carbs: String = "",
    val insulin: String = "",
    val multiplier: String = "",
    val note: String = ""
) {
    companion object {
        fun of(injection: Injection) = InjectionDraft(
            id = injection.id, type = injection.type, timestamp = injection.timestamp, meal = injection.meal,
            carbs = HistoryCsv.decimal(injection.carbsGrams, 1), insulin = HistoryCsv.decimal(injection.insulinUnits, 2),
            multiplier = HistoryCsv.decimal(injection.multiplier, 2), note = injection.note
        )
    }
}

/** Proposal only: carbs / 10 exchanges × multiplier, rounded to the configured step. */
data class BolusSuggestion(val exchanges: Double, val multiplier: Double, val exact: Double, val units: Double)

data class InjectionValidation(val injection: Injection?, val errors: Map<InjectionField, FieldError>)

object InjectionForm {
    val CARBS_RANGE = 0.0..500.0
    val INSULIN_RANGE = 0.05..100.0
    val MULTIPLIER_RANGE = 0.1..10.0
    const val MAX_NOTE_LENGTH = 1000
    /** Clock differences between devices must not block an entry made "now". */
    const val FUTURE_TOLERANCE_MS = 5 * 60_000L

    private val number = Regex("""\d{1,4}(?:[.,]\d{1,2})?""")

    fun fields(type: InjectionType): List<InjectionField> = when (type) {
        InjectionType.BOLUS -> InjectionField.entries
        InjectionType.NIGHT -> listOf(InjectionField.TIME, InjectionField.INSULIN, InjectionField.NOTE)
    }

    fun parseDecimal(text: String): Double? = text.trim().takeIf(number::matches)?.replace(',', '.')?.toDouble()

    fun validate(draft: InjectionDraft, nowMillis: Long): InjectionValidation {
        val visible = fields(draft.type)
        val errors = mutableMapOf<InjectionField, FieldError>()

        fun optional(field: InjectionField, text: String, range: ClosedFloatingPointRange<Double>): Double? {
            if (field !in visible || text.isBlank()) return null
            val value = parseDecimal(text)
            when {
                value == null -> errors[field] = FieldError.INVALID_NUMBER
                value !in range -> errors[field] = FieldError.OUT_OF_RANGE
            }
            return value
        }

        if (draft.timestamp > nowMillis + FUTURE_TOLERANCE_MS) errors[InjectionField.TIME] = FieldError.IN_FUTURE
        val carbs = optional(InjectionField.CARBS, draft.carbs, CARBS_RANGE)
        val insulin = if (draft.insulin.isBlank()) {
            errors[InjectionField.INSULIN] = FieldError.REQUIRED
            null
        } else optional(InjectionField.INSULIN, draft.insulin, INSULIN_RANGE)
        val multiplier = optional(InjectionField.MULTIPLIER, draft.multiplier, MULTIPLIER_RANGE)
        if (draft.note.length > MAX_NOTE_LENGTH) errors[InjectionField.NOTE] = FieldError.TOO_LONG

        if (errors.isNotEmpty() || insulin == null) return InjectionValidation(null, errors)
        val bolus = draft.type == InjectionType.BOLUS
        return InjectionValidation(Injection(
            id = draft.id, timestamp = draft.timestamp, type = draft.type,
            meal = draft.meal.takeIf { bolus }, carbsGrams = carbs, insulinUnits = insulin,
            multiplier = multiplier, note = draft.note.trim()
        ), emptyMap())
    }

    fun suggestion(draft: InjectionDraft, step: Float): BolusSuggestion? {
        if (draft.type != InjectionType.BOLUS) return null
        val carbs = parseDecimal(draft.carbs)?.takeIf { it in CARBS_RANGE && it > 0 } ?: return null
        val multiplier = parseDecimal(draft.multiplier)?.takeIf { it in MULTIPLIER_RANGE } ?: return null
        val exchanges = BigDecimal.valueOf(carbs).divide(BigDecimal.TEN)
        val exact = exchanges.multiply(BigDecimal.valueOf(multiplier))
        val stepValue = BigDecimal(step.toString())
        val rounded = exact.divide(stepValue, 0, RoundingMode.HALF_UP).multiply(stepValue)
        if (rounded.signum() <= 0) return null
        return BolusSuggestion(exchanges.toDouble(), multiplier,
            exact.setScale(2, RoundingMode.HALF_UP).toDouble(), rounded.toDouble())
    }

    /** Picking a meal fills that meal's configured multiplier; the user can still change it. */
    fun withMeal(draft: InjectionDraft, meal: MealType?, multipliers: Map<MealType, String>): InjectionDraft {
        val multiplier = meal?.let { multipliers[it] }?.takeIf { it.isNotBlank() } ?: draft.multiplier
        return draft.copy(meal = meal, multiplier = multiplier)
    }

    /** Default meal of a new bolus: the main meal after the last logged one (snacks are skipped by the query). */
    fun nextMeal(last: MealType?): MealType? = when (last) {
        MealType.BREAKFAST -> MealType.LUNCH
        MealType.LUNCH -> MealType.DINNER
        MealType.DINNER -> MealType.BREAKFAST
        MealType.SNACK, null -> null
    }

    /** Multiplier wheel values 10,0 … 0,1, largest on top. */
    val MULTIPLIER_WHEEL: List<String> = (100 downTo 1).map { BigDecimal(it).movePointLeft(1).toPlainString().replace('.', ',') }

    /** Wheel position for typed text, rounded to 0,1 and clamped; 1,0 when the text is not a number. */
    fun wheelIndex(text: String): Int {
        val tenths = parseDecimal(text)?.let { BigDecimal.valueOf(it).movePointRight(1).setScale(0, RoundingMode.HALF_UP).toInt() } ?: 10
        return 100 - tenths.coerceIn(1, 100)
    }

    /** The only way a hint becomes a value: an explicit "Use" by the user. */
    fun accept(draft: InjectionDraft, suggestion: BolusSuggestion): InjectionDraft =
        draft.copy(insulin = HistoryCsv.decimal(suggestion.units, 2))
}
