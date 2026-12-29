package com.mohgwatch.phone.data.history

import com.mohgwatch.core.util.GlucoseFormatter
import java.math.RoundingMode
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * CSV for Polish Excel: UTF-8 with BOM, `;` separator, decimal comma, CRLF, Polish local time plus its
 * UTC offset and the UTC time, so DST changes stay unambiguous.
 */
internal object HistoryCsv {
    val POLAND: ZoneId = ZoneId.of("Europe/Warsaw")
    private const val BOM = '\uFEFF'
    private val minute = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
    private val offset = DateTimeFormatter.ofPattern("xxx")

    fun writeGlucose(out: Appendable, rows: List<GlucoseRecord>, zone: ZoneId = POLAND) {
        out.append(BOM)
        line(out, listOf("Data i godzina", "Strefa", "Czas UTC", "Glukoza [mg/dL]", "Glukoza [mmol/L]", "Trend", "Źródło"))
        rows.forEach {
            line(out, time(it.timestamp, zone) + listOf(decimal(it.valueMgDl, 1),
                decimal(GlucoseFormatter.mgDlToMmol(it.valueMgDl), 1), it.trendArrow.description,
                it.dataSource?.displayName.orEmpty()))
        }
    }

    fun writeInjections(out: Appendable, rows: List<Injection>, zone: ZoneId = POLAND) {
        out.append(BOM)
        line(out, listOf("Data i godzina", "Strefa", "Czas UTC", "Typ", "Posiłek", "Węglowodany [g]",
            "Insulina [j]", "Mnożnik", "Notatka"))
        rows.forEach {
            line(out, time(it.timestamp, zone) + listOf(typeLabel(it.type), it.meal?.let(::mealLabel).orEmpty(),
                decimal(it.carbsGrams, 2), decimal(it.insulinUnits, 2), decimal(it.multiplier, 2), it.note))
        }
    }

    fun fileName(kind: String, nowMillis: Long, zone: ZoneId = POLAND): String =
        "mohgwatch-$kind-${Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()}.csv"

    fun typeLabel(type: InjectionType) = when (type) {
        InjectionType.BOLUS -> "Bolus"
        InjectionType.NIGHT -> "Bazowa"
    }

    fun mealLabel(meal: MealType) = when (meal) {
        MealType.BREAKFAST -> "Śniadanie"
        MealType.LUNCH -> "Obiad"
        MealType.DINNER -> "Kolacja"
        MealType.SNACK -> "Przekąska"
    }

    /** At most [scale] decimals, trailing zeros dropped, decimal comma; null gives an empty cell. */
    fun decimal(value: Number?, scale: Int): String = value?.toString()?.toBigDecimal()
        ?.setScale(scale, RoundingMode.HALF_UP)?.stripTrailingZeros()?.toPlainString()?.replace('.', ',').orEmpty()

    private fun time(timestamp: Long, zone: ZoneId): List<String> {
        val instant = Instant.ofEpochMilli(timestamp)
        val local = instant.atZone(zone)
        return listOf(local.format(minute), "UTC" + local.format(offset), instant.atOffset(ZoneOffset.UTC).format(minute))
    }

    private fun line(out: Appendable, cells: List<String>) {
        cells.forEachIndexed { index, cell ->
            if (index > 0) out.append(';')
            out.append(cell(cell))
        }
        out.append("\r\n")
    }

    /** Text starting like a formula is neutralised; separators, quotes and line breaks are quoted. */
    fun cell(raw: String): String {
        val text = if (raw.isNotEmpty() && raw[0] in "=+-@\t\r") "'$raw" else raw
        return if (text.any { it == ';' || it == '"' || it == '\n' || it == '\r' }) "\"${text.replace("\"", "\"\"")}\"" else text
    }
}
