package com.mohgwatch.phone.data.history

import com.mohgwatch.core.model.DataSource
import com.mohgwatch.core.model.TrendArrow
import com.mohgwatch.core.util.GlucoseFormatter
import java.io.Reader
import java.math.RoundingMode
import java.time.Instant
import java.time.LocalDateTime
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
    /** Last column, only for restoring: the other time columns are rounded down to a minute. */
    private const val EXACT_TIME = "Znacznik czasu [ms]"
    private const val MAX_CELL = 20_000
    private val minute = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
    private val offset = DateTimeFormatter.ofPattern("xxx")

    fun writeGlucose(out: Appendable, rows: List<GlucoseRecord>, zone: ZoneId = POLAND) {
        out.append(BOM)
        line(out, listOf("Data i godzina", "Strefa", "Czas UTC", "Glukoza [mg/dL]", "Glukoza [mmol/L]", "Trend", "Źródło", EXACT_TIME))
        rows.forEach {
            line(out, time(it.timestamp, zone) + listOf(decimal(it.valueMgDl, 1),
                decimal(GlucoseFormatter.mgDlToMmol(it.valueMgDl), 1), it.trendArrow.description,
                it.dataSource?.displayName.orEmpty(), it.timestamp.toString()))
        }
    }

    fun writeInjections(out: Appendable, rows: List<Injection>, zone: ZoneId = POLAND) {
        out.append(BOM)
        line(out, listOf("Data i godzina", "Strefa", "Czas UTC", "Typ", "Posiłek", "Węglowodany [g]",
            "Insulina [j]", "Mnożnik", "Notatka", EXACT_TIME))
        rows.forEach {
            line(out, time(it.timestamp, zone) + listOf(typeLabel(it.type), it.meal?.let(::mealLabel).orEmpty(),
                decimal(it.carbsGrams, 2), decimal(it.insulinUnits, 2), decimal(it.multiplier, 2), it.note, it.timestamp.toString()))
        }
    }

    /** Throws when the text is not a glucose file written by [writeGlucose]; rows of an unknown source are left out. */
    fun readGlucose(reader: Reader): List<GlucoseRecord> = table(reader) { cell ->
        val source = DataSource.entries.firstOrNull { it.displayName == cell("Źródło") } ?: return@table null
        val value = number(cell("Glukoza [mg/dL]")).toFloat()
        require(value > 0f && value < 2000f) { "Invalid glucose" }
        val trend = TrendArrow.entries.firstOrNull { it.description == cell("Trend") } ?: TrendArrow.UNKNOWN
        GlucoseRecord(timestamp(cell), SourceCode.of(source), value, trend.apiValue)
    }

    /** Throws when the text is not an injection log written by [writeInjections]. */
    fun readInjections(reader: Reader): List<Injection> = table(reader) { cell ->
        fun optional(name: String) = cell(name).takeIf { it.isNotEmpty() }?.let(::number)
        Injection(
            timestamp = timestamp(cell),
            type = InjectionType.entries.first { typeLabel(it) == cell("Typ") },
            meal = cell("Posiłek").takeIf { it.isNotEmpty() }?.let { label -> MealType.entries.first { mealLabel(it) == label } },
            carbsGrams = optional("Węglowodany [g]"),
            insulinUnits = number(cell("Insulina [j]")).also { require(it > 0) { "Invalid insulin" } },
            multiplier = optional("Mnożnik"),
            note = cell("Notatka"))
    }

    private fun number(text: String): Double = text.replace(',', '.').toDouble()

    /** Files from before v4.0 have no exact time. */
    private fun timestamp(cell: (String) -> String): Long = cell(EXACT_TIME).takeIf { it.isNotEmpty() }?.toLong()
        ?: LocalDateTime.parse(cell("Czas UTC"), minute).toInstant(ZoneOffset.UTC).toEpochMilli()

    /** Cells are looked up by column name; a missing column reads as empty. */
    private fun <T : Any> table(reader: Reader, row: (cell: (String) -> String) -> T?): List<T> {
        val rows = rows(reader).iterator()
        val header = if (rows.hasNext()) rows.next() else emptyList()
        require("Czas UTC" in header) { "Not a MohgWatch CSV" }
        return rows.asSequence().mapNotNull { cells ->
            row { name -> header.indexOf(name).takeIf { it >= 0 }?.let(cells::getOrNull).orEmpty() }
        }.toList()
    }

    private fun rows(reader: Reader): Sequence<List<String>> = sequence {
        val cells = mutableListOf<String>()
        val text = StringBuilder()
        fun endCell() {
            // Undo the formula guard of [cell].
            cells += if (text.length > 1 && text[0] == '\'' && text[1] in "=+-@\t\r") text.substring(1) else text.toString()
            text.clear()
        }
        var quoted = false
        var code = reader.read()
        if (code == BOM.code) code = reader.read()
        while (code != -1) {
            val char = code.toChar()
            code = reader.read()
            when {
                quoted && char == '"' && code == '"'.code -> { text.append('"'); code = reader.read() }
                char == '"' -> quoted = !quoted
                quoted -> text.append(char)
                char == ';' -> endCell()
                char == '\n' -> { endCell(); yield(cells.toList()); cells.clear() }
                char != '\r' -> text.append(char)
            }
            require(text.length <= MAX_CELL && cells.size <= 50) { "Not a MohgWatch CSV" }
        }
        if (text.isNotEmpty() || cells.isNotEmpty()) { endCell(); yield(cells.toList()) }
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
