package com.mohgwatch.phone.data.report

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.mohgwatch.core.model.GlucoseUnit
import com.mohgwatch.core.util.GlucoseFormatter
import com.mohgwatch.phone.data.history.HistoryCsv
import com.mohgwatch.phone.data.history.Injection
import com.mohgwatch.phone.data.history.InjectionType
import com.mohgwatch.phone.ui.chart.ChartScale
import java.io.OutputStream
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import kotlin.math.roundToInt

/** Everything the report prints besides the statistics. */
internal class ReportMeta(
    val patientName: String,
    /** Already formatted, may be empty. */
    val birthDate: String,
    val unit: GlucoseUnit,
    val sourceName: String,
    val appVersion: String,
    val androidVersion: String,
    val deviceModel: String,
    val generatedOn: LocalDate,
    val alarmsEnabled: Boolean,
    /** App alarm thresholds; the report's target range may differ. */
    val alarmLow: Float,
    val alarmHigh: Float,
    val disconnectAlarmEnabled: Boolean,
    val staleDataMinutes: Int
)

/** Draws the report with Android's built-in [PdfDocument]; A4 portrait, one page in memory at a time. */
internal class ReportPdf(private val stats: ReportStats, private val meta: ReportMeta) {
    private class Page(val title: String, val draw: Canvas.() -> Unit)

    private val input = stats.input
    private val pl = Locale.forLanguageTag("pl-PL")
    private val shortDate = DateTimeFormatter.ofPattern("d MMM yyyy", pl)
    private val dayDate = DateTimeFormatter.ofPattern("dd.MM.yyyy")
    private val hm = DateTimeFormatter.ofPattern("HH:mm")

    fun write(out: OutputStream, sections: Set<ReportSection>): Int {
        val doc = PdfDocument()
        try {
            val count = draw(sections) { index, drawOn ->
                val pdfPage = doc.startPage(PdfDocument.PageInfo.Builder(W, H, index + 1).create())
                drawOn(pdfPage.canvas)
                doc.finishPage(pdfPage)
            }
            doc.writeTo(out)
            return count
        } finally {
            doc.close()
        }
    }

    /** Draws every page through [page], one at a time; returns the page count. Tests draw on a bitmap. */
    internal fun draw(sections: Set<ReportSection>, page: (index: Int, drawOn: (Canvas) -> Unit) -> Unit): Int {
        val pages = ReportSection.entries.filter { it in sections }.flatMap(::pagesOf)
        pages.forEachIndexed { index, p ->
            page(index) { canvas ->
                canvas.header(p.title)
                p.draw(canvas)
                canvas.footer(index + 1, pages.size)
            }
        }
        return pages.size
    }

    private fun pagesOf(section: ReportSection): List<Page> = when (section) {
        ReportSection.AGP -> listOf(Page(section.title) { agpPage() })
        ReportSection.MONTHLY -> months().map { month -> Page(section.title) { monthPage(month) } }
        ReportSection.DAILY_LOG -> stats.days.chunked(2).map { pair -> Page(section.title) { pair.forEachIndexed { i, d -> dailyLog(d, TOP + i * DAY_BLOCK) } } }
        ReportSection.SNAPSHOT -> listOf(Page(section.title) { snapshotPage() })
        ReportSection.MEALTIME -> mealRows().let { rows ->
            val first = rows.take(ReportStats.MEAL_FIRST_PAGE_ROWS)
            listOf(Page(section.title) { mealPage(first, chart = true) }) +
                rows.drop(ReportStats.MEAL_FIRST_PAGE_ROWS).chunked(ReportStats.MEAL_ROWS_PER_PAGE).map { chunk -> Page(section.title) { mealPage(chunk, chart = false) } }
        }
        ReportSection.WEEKLY -> stats.days.chunked(7).map { week -> Page(section.title) { weeklyPage(week) } }
        ReportSection.DEVICE -> listOf(Page(section.title) { devicePage() })
        ReportSection.DAILY_TRENDS -> listOf(Page(section.title) { trendsPage() })
    }

    // ---- Header and footer ----

    private fun Canvas.header(title: String) {
        text(meta.patientName.ifBlank { "Pacjent: —" }, M, 44f, bold(13f))
        if (meta.birthDate.isNotEmpty()) text("Data ur.: ${meta.birthDate}", M, 58f, regular(9f, GRAY))
        textRight(title, W - M, 44f, bold(15f, ACCENT))
        val days = stats.dayCount
        textRight("$days ${if (days == 1) "dzień" else "dni"}: ${input.from.format(shortDate)} – ${input.to.format(shortDate)}" +
            "   Czas aktywności czujnika ${pct(stats.coveragePercent)}", W - M, 58f, regular(9f, GRAY))
        drawLine(M, 66f, W - M, 66f, stroke(0.8f, LINE))
    }

    private fun Canvas.footer(page: Int, total: Int) {
        drawLine(M, H - 40f, W - M, H - 40f, stroke(0.5f, LINE))
        text("MohgWatch v${meta.appVersion} · Źródło: ${meta.sourceName} · Wygenerowano ${meta.generatedOn.format(dayDate)}",
            M, H - 28f, regular(7.5f, GRAY))
        text("MohgWatch nie jest wyrobem medycznym. Raport nie zastępuje oceny lekarza.", M, H - 18f, regular(7f, GRAY))
        textRight("Strona $page / $total", W - M, H - 28f, regular(7.5f, GRAY))
    }

    // ---- 1. AGP ----

    private fun Canvas.agpPage() {
        var y = TOP
        box("Czas w zakresach", M, y, 250f, 200f)
        tirBar(M + 16f, y + 26f, 130f)
        box("Parametry oceny stężenia glukozy", M + 262f, y, W - 2 * M - 262f, 200f)
        metrics(M + 276f, y + 34f)
        y += 214f
        text("Ambulatoryjny profil stężenia glukozy (AGP)", M, y + 8f, bold(10f))
        text("Mediana (50%) i percentyle z całego okresu pokazane tak, jakby wystąpiły jednego dnia.", M, y + 20f, regular(7.5f, GRAY))
        percentileChart(RectF(M + 30f, y + 30f, W - M, y + 250f), stats.agp(), labels = true)
        y += 272f
        text("Dzienne profile glukozy", M, y + 8f, bold(10f))
        text("Ostatnie ${minOf(14, stats.dayCount)} dni zakresu, każdy od północy do północy.", M, y + 20f, regular(7.5f, GRAY))
        val days = stats.days.takeLast(14)
        val cellW = (W - 2 * M) / 7f
        days.forEachIndexed { i, d ->
            val col = i % 7
            val row = i / 7
            val r = RectF(M + col * cellW + 2f, y + 40f + row * 92f, M + (col + 1) * cellW - 2f, y + 112f + row * 92f)
            text(d.date.format(DateTimeFormatter.ofPattern("EEE d.MM", pl)), r.left, r.top - 4f, regular(7f, GRAY))
            dayLine(r, d, compact = true)
        }
    }

    private fun Canvas.tirBar(x: Float, y: Float, height: Float) {
        val s = stats.shares
        val parts = listOf(
            Triple(s.veryHigh, VERY_HIGH, "Bardzo wysoki  > ${g(input.veryHigh)}"),
            Triple(s.high, HIGH, "Wysoki  ${g(input.high + 1)}–${g(input.veryHigh)}"),
            Triple(s.inRange, IN_RANGE, "W zakresie  ${g(input.low)}–${g(input.high)}"),
            Triple(s.low, LOW, "Niski  ${g(ReportStats.VERY_LOW)}–${g(input.low - 1)}"),
            Triple(s.veryLow, VERY_LOW, "Bardzo niski  < ${g(ReportStats.VERY_LOW)}"))
        var top = y
        parts.forEach { (share, color, _) ->
            val h = (height * share / 100.0).toFloat().coerceAtLeast(if (share > 0) 2f else 0f)
            drawRect(x, top, x + 26f, top + h, fill(color))
            top += h
        }
        if (!stats.hasData) drawRect(x, y, x + 26f, y + height, stroke(0.5f, LINE))
        parts.forEachIndexed { i, (share, color, label) ->
            val ly = y + 12f + i * (height / 4.6f)
            drawRect(x + 36f, ly - 7f, x + 44f, ly + 1f, fill(color))
            text(label, x + 50f, ly, regular(8f))
            textRight(pct(share), x + 220f, ly, bold(9f))
        }
        if (!TargetRange.isConsensus(input.low, input.high)) return
        val veryHighGoal = if (input.veryHigh == TargetRange.CONSENSUS_VERY_HIGH) ", powyżej ${g(input.veryHigh)} < 5%" else ""
        text("Cele: w zakresie > 70%, poniżej ${g(input.low)} < 4%, poniżej ${g(ReportStats.VERY_LOW)} < 1%,", x, y + height + 16f, regular(7f, GRAY))
        text("powyżej ${g(input.high)} < 25%$veryHighGoal (konsensus międzynarodowy).", x, y + height + 26f, regular(7f, GRAY))
    }

    private fun Canvas.metrics(x: Float, y: Float) {
        val rows = listOf(
            Triple("Średnie stężenie glukozy", "${g(stats.mean)} ${meta.unit.label}", "Cel: < ${g(154f)} ${meta.unit.label}"),
            Triple("Wskaźnik GMI", "${dec(stats.gmiPercent, 1)}% · ${dec(stats.gmiMmolMol, 0)} mmol/mol", "Cel: < 7% · < 53 mmol/mol"),
            Triple("Zmienność (CV)", "${dec(stats.cv, 1)}%", "Cel: ≤ 36%"),
            Triple("Czas aktywności czujnika", pct(stats.coveragePercent), "Udział czasu z odczytem"),
            Triple("Zdarzenia niskiego stężenia", "${stats.lowEvents.size}", "Min. 15 min poniżej ${g(input.low)}"))
        rows.forEachIndexed { i, (label, value, goal) ->
            val ry = y + i * 32f
            text(label, x, ry, regular(8.5f))
            textRight(value, W - M - 12f, ry, bold(10f))
            text(goal, x, ry + 11f, regular(7f, GRAY))
        }
    }

    // ---- 2. Monthly ----

    private val lowsByDate: Map<LocalDate, Int> by lazy { stats.lowEvents.groupingBy { it.date }.eachCount() }

    private fun months(): List<LocalDate> = generateSequence(input.from.withDayOfMonth(1)) { it.plusMonths(1) }
        .takeWhile { !it.isAfter(input.to) }.toList()

    private fun Canvas.monthPage(month: LocalDate) {
        text(month.format(DateTimeFormatter.ofPattern("LLLL yyyy", pl)).replaceFirstChar { it.titlecase(pl) }, M, TOP + 8f, bold(12f))
        val names = listOf("poniedziałek", "wtorek", "środa", "czwartek", "piątek", "sobota", "niedziela")
        val cellW = (W - 2 * M) / 7f
        names.forEachIndexed { i, n -> text(n, M + i * cellW + 4f, TOP + 30f, regular(8f, GRAY)) }
        val first = month.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val last = month.with(TemporalAdjusters.lastDayOfMonth()).with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY))
        val weeks = ((last.toEpochDay() - first.toEpochDay() + 1) / 7).toInt()
        val cellH = minOf(100f, (H - 90f - TOP - 40f) / weeks)
        val byDate = stats.days.associateBy { it.date }
        for (w in 0 until weeks) for (c in 0 until 7) {
            val date = first.plusDays((w * 7 + c).toLong())
            val r = RectF(M + c * cellW, TOP + 38f + w * cellH, M + (c + 1) * cellW, TOP + 38f + (w + 1) * cellH)
            val day = byDate[date]
            if (day == null) drawRect(r, fill(SHADE))
            drawRect(r, stroke(0.5f, LINE))
            if (date.month != month.month) continue
            text("${date.dayOfMonth}", r.left + 4f, r.top + 12f, bold(9f, if (day == null) GRAY else TEXT))
            if (day == null) continue
            text("Średnia", r.left + 4f, r.top + 30f, regular(7f, GRAY))
            text(if (day.filled == 0) "–" else "${g(day.mean)} ${meta.unit.label}", r.left + 4f, r.top + 42f, bold(9f))
            text("Niskie: ${lowsByDate[date] ?: 0}", r.left + 4f, r.top + 58f, regular(7.5f, if ((lowsByDate[date] ?: 0) > 0) LOW else GRAY))
            if (day.carbs > 0 || day.bolus + day.basal > 0) {
                text("${dec(day.carbs, 0)} g · ${dec(day.bolus + day.basal, 1)} j", r.left + 4f, r.top + 72f, regular(7f, GRAY))
            }
        }
    }

    // ---- 3. Daily log ----

    private fun Canvas.dailyLog(day: ReportDay, top: Float) {
        text(day.date.format(DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", pl)).uppercase(pl), M, top + 8f, bold(10f, ACCENT))
        val chart = RectF(M + 30f, top + 16f, W - M, top + 136f)
        glucoseAxes(chart, labels = true)
        dayAxis(chart, day, 2)
        dayLine(chart, day, compact = false)
        injectionMarks(chart, day)
        val (min, max) = day.hourlyMinMax()
        val tableTop = top + 156f
        val colW = (W - M - (M + 70f)) / 24f
        fun row(label: String, y: Float, values: (Int) -> String, paint: Paint) {
            text(label, M, y, regular(7.5f, GRAY))
            for (h in 0 until 24) textCenter(values(h), M + 70f + h * colW + colW / 2, y, paint)
        }
        row("Godzina", tableTop, { "%02d".format(it) }, regular(6.5f, GRAY))
        row("Maks. ${meta.unit.label}", tableTop + 12f, { g(max[it]) }, regular(7f))
        row("Min. ${meta.unit.label}", tableTop + 24f, { g(min[it]) }, regular(7f))
        val byHour = day.injections.groupBy { Instant.ofEpochMilli(it.timestamp).atZone(input.zone).hour }
        row("Węglow. g", tableTop + 38f, { h -> byHour[h]?.sumOf { it.carbsGrams ?: 0.0 }?.takeIf { it > 0 }?.let { dec(it, 0) }.orEmpty() }, bold(7f))
        row("Bolus j", tableTop + 50f, { h -> byHour[h]?.filter { it.type == InjectionType.BOLUS }?.sumOf { it.insulinUnits }?.takeIf { it > 0 }?.let { dec(it, 1) }.orEmpty() }, bold(7f, BOLUS))
        row("Bazowa j", tableTop + 62f, { h -> byHour[h]?.filter { it.type == InjectionType.NIGHT }?.sumOf { it.insulinUnits }?.takeIf { it > 0 }?.let { dec(it, 1) }.orEmpty() }, bold(7f, BASAL))
        for (h in 0..24) drawLine(M + 70f + h * colW, tableTop - 9f, M + 70f + h * colW, tableTop + 65f, stroke(0.3f, LINE))
        text("Notatki", M, tableTop + 82f, bold(8f))
        val notes = day.injections.map(::noteLine)
        notes.take(MAX_NOTES).forEachIndexed { i, n -> text(n, M + 50f, tableTop + 82f + i * 10f, regular(7.5f), W - 2 * M - 50f) }
        if (notes.isEmpty()) text("Brak wpisów w dzienniku wstrzyknięć.", M + 50f, tableTop + 82f, regular(7.5f, GRAY))
        if (notes.size > MAX_NOTES) text("… i ${notes.size - MAX_NOTES} więcej", M + 50f, tableTop + 82f + MAX_NOTES * 10f, regular(7.5f, GRAY))
    }

    private fun noteLine(i: Injection): String = listOfNotNull(
        Instant.ofEpochMilli(i.timestamp).atZone(input.zone).format(hm),
        if (i.type == InjectionType.NIGHT) "Bazowa" else i.meal?.let(HistoryCsv::mealLabel) ?: "Bolus",
        i.carbsGrams?.let { "${dec(it, 0)} g (${dec(it / 10, 1)} WW)" },
        "${dec(i.insulinUnits, 2)} j",
        i.multiplier?.let { "× ${dec(it, 2)}" },
        i.note.takeIf { it.isNotBlank() }?.replace('\n', ' ')
    ).joinToString(" · ")

    // ---- 4. Snapshot ----

    private fun Canvas.snapshotPage() {
        val colW = (W - 2 * M - 12f) / 2
        val left = M
        val right = M + colW + 12f
        val s = stats.shares
        box("Stężenie glukozy", left, TOP, colW, 330f)
        kv(left + 12f, TOP + 34f, colW - 24f, listOf(
            "GMI" to "${dec(stats.gmiPercent, 1)}% · ${dec(stats.gmiMmolMol, 0)} mmol/mol",
            "Średnie stężenie glukozy" to "${g(stats.mean)} ${meta.unit.label}",
            "Powyżej zakresu docelowego" to pct(s.high + s.veryHigh),
            "W zakresie docelowym" to pct(s.inRange),
            "Poniżej zakresu docelowego" to pct(s.low + s.veryLow)))
        percentileChart(RectF(left + 34f, TOP + 150f, left + colW - 10f, TOP + 310f), stats.agp(), labels = false)
        box("Węglowodany i insulina", right, TOP, colW, 150f)
        kv(right + 12f, TOP + 34f, colW - 24f, listOf(
            "Węglowodany na dobę" to "${dec(stats.carbsPerDay, 0)} g",
            "Insulina bolus na dobę" to "${dec(stats.bolusPerDay, 1)} j",
            "Insulina bazowa na dobę" to "${dec(stats.basalPerDay, 1)} j",
            "Całkowita dobowa dawka" to "${dec(stats.bolusPerDay + stats.basalPerDay, 1)} j"))
        box("Zdarzenia niskiego stężenia glukozy", right, TOP + 162f, colW, 168f)
        val events = stats.lowEvents
        kv(right + 12f, TOP + 196f, colW - 24f, listOf(
            "Liczba zdarzeń" to "${events.size}",
            "Średni czas trwania" to "${if (events.isEmpty()) 0 else events.map { it.minutes }.average().roundToInt()} min"))
        val perHour = IntArray(24).also { a -> events.forEach { a[Instant.ofEpochMilli(it.startMillis).atZone(input.zone).hour]++ } }
        bars(RectF(right + 12f, TOP + 240f, right + colW - 12f, TOP + 318f), perHour.map { it.toDouble() }, LOW)
        box("Użycie czujnika", left, TOP + 342f, W - 2 * M, 190f)
        kv(left + 12f, TOP + 376f, colW - 24f, listOf("Czas aktywności czujnika" to pct(stats.coveragePercent)))
        text("Udział czasu z odczytem w poszczególnych godzinach", left + 12f, TOP + 404f, regular(7.5f, GRAY))
        bars(RectF(left + 12f, TOP + 414f, W - M - 12f, TOP + 516f), stats.hourlyCoverage().toList(), ACCENT, max = 100.0)
        paragraph("Odczyty są liczone w 5-minutowych przedziałach; luka dłuższa niż 16 min oznacza brak danych w MohgWatch, " +
            "np. gdy telefon był wyłączony dłużej, niż sięga historia źródła.", M, TOP + 548f, regular(7f, GRAY), W - 2 * M)
    }

    // ---- 5. Mealtime ----

    /** Each row is one day; a day with several meals in one window gets more rows. */
    private class MealRow(val date: LocalDate, val cells: List<MealEntry?>)

    private fun mealRows(): List<MealRow> = stats.meals.groupBy { Instant.ofEpochMilli(it.injection.timestamp).atZone(input.zone).toLocalDate() }
        .toSortedMap().flatMap { (date, meals) ->
            val byWindow = (0..3).map { w -> meals.filter { it.window == w } }
            (0 until byWindow.maxOf { it.size }).map { r -> MealRow(date, byWindow.map { it.getOrNull(r) }) }
        }

    private fun Canvas.mealPage(rows: List<MealRow>, chart: Boolean) {
        var y = TOP
        val colW = (W - 2 * M - 60f) / 4
        if (chart) {
            text("Średni przebieg glukozy od 1 h przed do 3 h po bolusie, w czterech porach dnia.", M, y + 8f, regular(7.5f, GRAY))
            for (w in 0..3) {
                val x = M + 60f + w * colW
                text(ReportStats.MEAL_WINDOWS[w], x + 4f, y + 26f, bold(9f))
                text(ReportStats.MEAL_WINDOW_HOURS[w], x + 4f, y + 36f, regular(7f, GRAY))
                val r = RectF(x + 4f, y + 44f, x + colW - 6f, y + 164f)
                glucoseAxes(r, labels = w == 0)
                val curve = stats.mealCurve(w)
                series(r, curve.indices.map { it.toFloat() / (curve.size - 1) }, curve.toList(), stroke(1.4f, MEDIAN))
                val zeroX = r.left + r.width() * (ReportStats.MEAL_CURVE_BEFORE_MS.toFloat() / (ReportStats.MEAL_CURVE_BEFORE_MS + ReportStats.MEAL_CURVE_AFTER_MS))
                drawLine(zeroX, r.top, zeroX, r.bottom, stroke(0.8f, BOLUS))
                text("-1h", r.left, r.bottom + 9f, regular(6f, GRAY))
                listOf("0" to 0.25f, "+1h" to 0.5f, "+2h" to 0.75f).forEach { (l, f) ->
                    textCenter(l, r.left + r.width() * f, r.bottom + 9f, regular(6f, GRAY))
                }
                textRight("+3h", r.right, r.bottom + 9f, regular(6f, GRAY))
            }
            y += 184f
        }
        // Column headers.
        text("Data", M, y + 10f, bold(7.5f))
        for (w in 0..3) {
            val x = M + 60f + w * colW
            text(ReportStats.MEAL_WINDOWS[w], x + 4f, y + 4f, bold(7.5f))
            listOf("Przed", "Po", "Ins.", "Węgl.").forEachIndexed { k, h -> textRight(h, x + (k + 1) * colW / 4 - 2f, y + 14f, regular(6.5f, GRAY)) }
        }
        y += 18f
        drawLine(M, y, W - M, y, stroke(0.6f, LINE))
        fun cells(x: Float, y: Float, meals: List<MealEntry>, paint: Paint) {
            if (meals.isEmpty()) return
            val pre = meals.map { it.pre }.filter { !it.isNaN() }
            val post = meals.map { it.post }.filter { !it.isNaN() }
            val ins = meals.sumOf { it.injection.insulinUnits } / meals.size
            val carbs = meals.mapNotNull { it.injection.carbsGrams }
            listOf(
                if (pre.isEmpty()) "–" else g(pre.average().toFloat()),
                if (post.isEmpty()) "–" else g(post.average().toFloat()),
                "${dec(ins, 1)} j",
                if (carbs.isEmpty()) "" else "${dec(carbs.average(), 0)} g"
            ).forEachIndexed { k, v -> textRight(v, x + (k + 1) * colW / 4 - 2f, y, paint) }
        }
        y += 12f
        text("ŚREDNIA", M, y, bold(7.5f))
        for (w in 0..3) cells(M + 60f + w * colW, y, stats.meals.filter { it.window == w }, bold(7.5f))
        y += 4f
        drawLine(M, y, W - M, y, stroke(0.6f, LINE))
        val dayFormat = DateTimeFormatter.ofPattern("EEE d MMM", pl)
        rows.forEach { row ->
            y += 12f
            text(row.date.format(dayFormat), M, y, regular(7.5f))
            row.cells.forEachIndexed { w, meal -> if (meal != null) cells(M + 60f + w * colW, y, listOf(meal), regular(7.5f)) }
        }
        if (stats.meals.isEmpty()) text("Brak bolusów w wybranym zakresie.", M, y + 16f, regular(8f, GRAY))
        y += 20f
        text("Przed: glukoza w chwili bolusa. Po: najwyższa wartość w ciągu 2 h po bolusie.", M, y, regular(7f, GRAY))
    }

    // ---- 6. Weekly ----

    private fun Canvas.weeklyPage(week: List<ReportDay>) {
        val headerY = TOP + 8f
        val chartRight = W - M - 200f
        text("Stężenie glukozy, węglowodany i bolusy", M + 50f, headerY, bold(8f))
        listOf("Średnia", "Węglow.", "Insulina", "Niskie").forEachIndexed { i, h -> textRight(h, chartRight + 50f + i * 50f, headerY, bold(8f)) }
        val rowH = (H - 60f - TOP - 20f) / 7
        week.forEachIndexed { i, d ->
            val top = TOP + 18f + i * rowH
            text(d.date.format(DateTimeFormatter.ofPattern("EEE", pl)), M, top + 20f, bold(8f))
            text(d.date.format(DateTimeFormatter.ofPattern("d MMM", pl)), M, top + 31f, regular(7.5f, GRAY))
            val r = RectF(M + 50f, top + 6f, chartRight, top + rowH - 18f)
            glucoseAxes(r, labels = false)
            dayLine(r, d, compact = true)
            injectionMarks(r, d)
            // Every row has its own lines: a DST day is an hour shorter or longer than its neighbours.
            dayAxis(r, d, 6, labels = i == week.lastIndex)
            val lows = lowsByDate[d.date] ?: 0
            listOf(
                if (d.filled == 0) "–" else "${g(d.mean)}", "${dec(d.carbs, 0)} g", "${dec(d.bolus + d.basal, 1)} j", "$lows"
            ).forEachIndexed { k, v -> textRight(v, chartRight + 50f + k * 50f, top + 30f, bold(9f, if (k == 3 && lows > 0) LOW else TEXT)) }
        }
    }

    // ---- 7. Device ----

    private fun Canvas.devicePage() {
        box("Ustawienia", M, TOP, W - 2 * M, 148f)
        kv(M + 12f, TOP + 34f, W - 2 * M - 24f, listOf(
            "Zakres docelowy raportu (TIR)" to "${g(input.low)}–${g(input.high)} ${meta.unit.label}",
            "Progi alarmów w aplikacji" to "${g(meta.alarmLow)}–${g(meta.alarmHigh)} ${meta.unit.label}",
            "Próg bardzo wysoki" to "${g(input.veryHigh)} ${meta.unit.label}",
            "Próg bardzo niski (stały)" to "${g(ReportStats.VERY_LOW)} ${meta.unit.label}",
            "Alarmy niskiej i wysokiej glukozy" to if (meta.alarmsEnabled) "Wł." else "Wył.",
            "Alarm braku danych" to if (meta.disconnectAlarmEnabled) "Wł. (po ${meta.staleDataMinutes} min)" else "Wył."))
        box("Urządzenie", M, TOP + 162f, W - 2 * M, 112f)
        kv(M + 12f, TOP + 196f, W - 2 * M - 24f, listOf(
            "Źródło danych" to meta.sourceName,
            "Aplikacja" to "MohgWatch v${meta.appVersion}",
            "Wersja systemu" to "Android ${meta.androidVersion}",
            "Model telefonu" to meta.deviceModel))
    }

    // ---- 8. Daily trends ----

    private fun Canvas.trendsPage() {
        val means = stats.binMeans(120)
        val colW = (W - M - (M + 60f)) / 12f
        text("Średnia", M, TOP + 10f, bold(8f))
        textCenter("Codz.", M + 45f, TOP + 10f, regular(7f, GRAY))
        textCenter(g(stats.mean), M + 45f, TOP + 22f, bold(8f))
        for (b in 0 until 12) {
            textCenter("%02d:00".format(b * 2), M + 60f + b * colW + colW / 2, TOP + 10f, regular(7f, GRAY))
            textCenter(g(means[b]), M + 60f + b * colW + colW / 2, TOP + 22f, bold(8f))
        }
        text("Stężenie glukozy (${meta.unit.label})", M, TOP + 44f, bold(9f))
        percentileChart(RectF(M + 30f, TOP + 54f, W - M, TOP + 344f), stats.agp(), labels = true)
        legend(M + 30f, TOP + 368f)
        text("Węglowodany według pory dnia", M, TOP + 400f, bold(9f))
        text("Średnio gramów na dobę w przedziale 2 h (liczba wpisów).", M, TOP + 412f, regular(7.5f, GRAY))
        val sums = DoubleArray(12)
        val counts = IntArray(12)
        stats.injections.forEach { i ->
            val c = i.carbsGrams ?: return@forEach
            val b = Instant.ofEpochMilli(i.timestamp).atZone(input.zone).hour / 2
            sums[b] += c
            counts[b]++
        }
        val perDay = sums.map { it / stats.dayCount.coerceAtLeast(1) }
        val bars = RectF(M + 60f, TOP + 424f, W - M, TOP + 540f)
        bars(bars, perDay, CARBS)
        for (b in 0 until 12) {
            textCenter(if (counts[b] == 0) "" else "${dec(perDay[b], 0)} g (${counts[b]})", bars.left + b * colW + colW / 2, bars.bottom + 12f, regular(7f))
            textCenter("%02d:00".format(b * 2), bars.left + b * colW + colW / 2, bars.bottom + 22f, regular(6.5f, GRAY))
        }
        text("Łącznie średnio ${dec(stats.carbsPerDay, 0)} g/dobę", M, bars.bottom + 40f, bold(8f))
    }

    // ---- Charts ----

    private fun yOf(r: RectF, mgDl: Float) = r.bottom - r.height() * (mgDl.coerceIn(0f, CHART_MAX) / CHART_MAX)
    /** The only time scale of single-day charts: readings, hour lines and injections. */
    private fun xOf(r: RectF, day: ReportDay, millis: Long) = r.left + r.width() * day.fractionAt(millis)

    private fun Canvas.glucoseAxes(r: RectF, labels: Boolean) {
        drawRect(r.left, yOf(r, input.high), r.right, yOf(r, input.low), fill(TARGET_BAND))
        drawRect(r, stroke(0.5f, LINE))
        listOf(ReportStats.VERY_LOW, input.low, input.high, input.veryHigh).forEach { v ->
            drawLine(r.left, yOf(r, v), r.right, yOf(r, v), stroke(0.4f, if (v == input.low || v == input.high) IN_RANGE else LINE))
            if (labels) textRight(g(v), r.left - 3f, yOf(r, v) + 2.5f, regular(6.5f, GRAY))
        }
        if (labels) {
            textRight(g(CHART_MAX), r.left - 3f, r.top + 5f, regular(6.5f, GRAY))
            textRight(meta.unit.label, r.left - 3f, r.top + 13f, regular(5.5f, GRAY))
        }
    }

    private fun Canvas.dayAxis(r: RectF, day: ReportDay, stepHours: Int, labels: Boolean = true) {
        ChartScale.hourTicks(day.startMillis, day.endMillis, input.zone, stepHours).forEach { tick ->
            hourLine(r, xOf(r, day, tick), if (labels) Instant.ofEpochMilli(tick).atZone(input.zone).format(hm) else null)
        }
    }

    private fun Canvas.hourLine(r: RectF, x: Float, label: String?) {
        drawLine(x, r.top, x, r.bottom, stroke(0.25f, LINE))
        label?.let { textCenter(it, x, r.bottom + 9f, regular(6f, GRAY)) }
    }

    private fun Canvas.dayLine(r: RectF, day: ReportDay, compact: Boolean) {
        if (compact) drawRect(r.left, yOf(r, input.high), r.right, yOf(r, input.low), fill(TARGET_BAND))
        if (compact) drawRect(r, stroke(0.4f, LINE))
        val pos = day.values.indices.map { day.fractionAt(day.startMillis + it * ReportStats.SLOT_MS) }
        series(r, pos, day.values.toList(), stroke(if (compact) 0.8f else 1.2f, MEDIAN), colorByRange = true)
    }

    /** Polyline over [fractions] of the width; NaN values break the line. */
    private fun Canvas.series(r: RectF, fractions: List<Float>, values: List<Float>, paint: Paint, colorByRange: Boolean = false) {
        var path: Path? = null
        values.forEachIndexed { i, v ->
            if (v.isNaN()) { path?.let { drawPath(it, paint) }; path = null; return@forEachIndexed }
            val x = r.left + r.width() * fractions[i]
            val y = yOf(r, v)
            path = (path ?: Path().apply { moveTo(x, y) }).apply { lineTo(x, y) }
        }
        path?.let { drawPath(it, paint) }
        if (colorByRange) values.forEachIndexed { i, v ->
            if (!v.isNaN() && (v < input.low || v > input.veryHigh)) {
                drawCircle(r.left + r.width() * fractions[i], yOf(r, v), 0.9f, fill(if (v < input.low) LOW else VERY_HIGH))
            }
        }
    }

    private fun Canvas.percentileChart(area: RectF, bins: List<PercentileBin?>, labels: Boolean) {
        // Room on the right for the percentile labels.
        val r = if (labels) RectF(area.left, area.top, area.right - 18f, area.bottom) else area
        glucoseAxes(r, labels)
        // All days overlaid by local hour, always 24 hours wide.
        for (h in 0..24 step 3) hourLine(r, r.left + r.width() * h / 24f, "%02d:00".format(h % 24))
        fun band(lower: (PercentileBin) -> Float, upper: (PercentileBin) -> Float, color: Int) {
            var path: Path? = null
            var back = ArrayList<Pair<Float, Float>>()
            fun flush() {
                val p = path ?: return
                back.asReversed().forEach { (x, y) -> p.lineTo(x, y) }
                p.close()
                drawPath(p, fill(color))
                path = null
                back = ArrayList()
            }
            bins.forEachIndexed { i, b ->
                if (b == null) { flush(); return@forEachIndexed }
                val x = r.left + r.width() * ((i + 0.5f) / bins.size)
                val y = yOf(r, upper(b))
                path = (path ?: Path().apply { moveTo(x, y) }).apply { lineTo(x, y) }
                back += x to yOf(r, lower(b))
            }
            flush()
        }
        band({ it.p5 }, { it.p95 }, BAND_OUTER)
        band({ it.p25 }, { it.p75 }, BAND_INNER)
        val fractions = bins.indices.map { (it + 0.5f) / bins.size }
        series(r, fractions, bins.map { it?.p50 ?: Float.NaN }, stroke(1.6f, MEDIAN))
        if (labels) {
            val last = bins.lastOrNull { it != null } ?: return
            listOf("95%" to last.p95, "75%" to last.p75, "50%" to last.p50, "25%" to last.p25, "5%" to last.p5).forEach { (l, v) ->
                drawText(l, r.right + 2f, yOf(r, v) + 2f, regular(6f, GRAY))
            }
        }
        if (bins.all { it == null }) textCenter("Za mało odczytów w wybranym zakresie", r.centerX(), r.centerY(), regular(9f, GRAY))
    }

    private fun Canvas.legend(x: Float, y: Float) {
        drawLine(x, y - 3f, x + 16f, y - 3f, stroke(1.6f, MEDIAN)); text("Mediana", x + 20f, y, regular(7.5f))
        drawRect(x + 80f, y - 7f, x + 96f, y + 1f, fill(BAND_INNER)); text("Od 25. do 75. percentyla", x + 100f, y, regular(7.5f))
        drawRect(x + 220f, y - 7f, x + 236f, y + 1f, fill(BAND_OUTER)); text("Od 5. do 95. percentyla", x + 240f, y, regular(7.5f))
        drawRect(x + 350f, y - 7f, x + 366f, y + 1f, fill(TARGET_BAND)); text("Zakres docelowy", x + 370f, y, regular(7.5f))
    }

    private fun Canvas.injectionMarks(r: RectF, day: ReportDay) {
        day.injections.forEach { i ->
            val x = xOf(r, day, i.timestamp)
            val color = if (i.type == InjectionType.NIGHT) BASAL else BOLUS
            drawLine(x, r.bottom, x, r.bottom - 10f, stroke(1f, color))
            text("${dec(i.insulinUnits, 1)}j", x + 1.5f, r.bottom - 3f, regular(5.5f, color))
            i.carbsGrams?.let { text("${dec(it, 0)}g", x + 1.5f, r.top + 7f, regular(5.5f, CARBS)) }
        }
    }

    private fun Canvas.bars(r: RectF, values: List<Double>, color: Int, max: Double = values.maxOrNull() ?: 0.0) {
        drawLine(r.left, r.bottom, r.right, r.bottom, stroke(0.5f, LINE))
        if (max <= 0.0) return
        val w = r.width() / values.size
        values.forEachIndexed { i, v ->
            val h = (r.height() * (v / max)).toFloat()
            drawRect(r.left + i * w + 1f, r.bottom - h, r.left + (i + 1) * w - 1f, r.bottom, fill(color))
        }
    }

    private fun Canvas.box(title: String, x: Float, y: Float, w: Float, h: Float) {
        drawRoundRect(RectF(x, y, x + w, y + h), 6f, 6f, stroke(0.7f, LINE))
        text(title, x + 12f, y + 16f, bold(9.5f))
    }

    private fun Canvas.kv(x: Float, y: Float, w: Float, rows: List<Pair<String, String>>) {
        rows.forEachIndexed { i, (k, v) ->
            text(k, x, y + i * 18f, regular(8.5f))
            textRight(v, x + w, y + i * 18f, bold(9.5f))
        }
    }

    // ---- Text and paints ----

    private fun Canvas.text(s: String, x: Float, y: Float, paint: Paint, maxWidth: Float = W - x - M) {
        val fit = paint.breakText(s, true, maxWidth, null)
        drawText(if (fit < s.length) s.take((fit - 1).coerceAtLeast(0)) + "…" else s, x, y, paint)
    }
    /** Word-wrapped text; returns the baseline below the last line. */
    private fun Canvas.paragraph(s: String, x: Float, y: Float, paint: Paint, width: Float): Float {
        val lineHeight = paint.textSize * 1.4f
        var baseline = y
        var line = ""
        s.split(' ').forEach { word ->
            val candidate = if (line.isEmpty()) word else "$line $word"
            if (line.isNotEmpty() && paint.measureText(candidate) > width) {
                drawText(line, x, baseline, paint)
                baseline += lineHeight
                line = word
            } else line = candidate
        }
        if (line.isNotEmpty()) drawText(line, x, baseline, paint)
        return baseline + lineHeight
    }
    private fun Canvas.textRight(s: String, x: Float, y: Float, paint: Paint) = drawText(s, x - paint.measureText(s), y, paint)
    private fun Canvas.textCenter(s: String, x: Float, y: Float, paint: Paint) = drawText(s, x - paint.measureText(s) / 2, y, paint)

    /** Paints are shared and must not be modified by callers; long reports would otherwise allocate thousands. */
    private val paints = HashMap<String, Paint>()
    private fun paint(key: String, create: () -> Paint) = paints.getOrPut(key, create)
    private fun regular(size: Float, color: Int = TEXT) = paint("r$size/$color") {
        Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = size; this.color = color }
    }
    private fun bold(size: Float, color: Int = TEXT) = paint("b$size/$color") {
        Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = size; this.color = color; typeface = Typeface.DEFAULT_BOLD }
    }
    private fun stroke(width: Float, color: Int) = paint("s$width/$color") {
        Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = width; this.color = color; strokeJoin = Paint.Join.ROUND }
    }
    private fun fill(color: Int) = paint("f$color") { Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL; this.color = color } }

    private fun g(mgDl: Float): String = if (mgDl.isNaN()) "–" else when (meta.unit) {
        GlucoseUnit.MG_DL -> "${mgDl.roundToInt()}"
        GlucoseUnit.MMOL_L -> dec(GlucoseFormatter.mgDlToMmol(mgDl), 1)
    }
    private fun dec(value: Number, scale: Int): String =
        if (value.toDouble().isNaN()) "–" else HistoryCsv.decimal(value.toDouble(), scale).ifEmpty { "0" }
    private fun pct(value: Double): String = when {
        value.isNaN() -> "–"
        value > 0 && value < 0.5 -> "<1%"
        else -> "${value.roundToInt()}%"
    }

    companion object {
        const val W = 595
        const val H = 842
        private const val M = 36f
        private const val TOP = 80f
        private const val CHART_MAX = 350f
        private const val MAX_NOTES = 8
        private const val DAY_BLOCK = 357f
        private val TEXT = Color.rgb(33, 33, 33)
        private val GRAY = Color.rgb(110, 110, 110)
        private val LINE = Color.rgb(200, 200, 200)
        private val SHADE = Color.rgb(242, 242, 242)
        private val ACCENT = Color.rgb(21, 101, 192)
        private val MEDIAN = Color.rgb(13, 71, 161)
        private val BAND_OUTER = Color.rgb(187, 222, 251)
        private val BAND_INNER = Color.rgb(100, 181, 246)
        private val TARGET_BAND = Color.rgb(232, 245, 233)
        private val VERY_HIGH = Color.rgb(239, 108, 0)
        private val HIGH = Color.rgb(255, 193, 7)
        private val IN_RANGE = Color.rgb(67, 160, 71)
        private val LOW = Color.rgb(229, 57, 53)
        private val VERY_LOW = Color.rgb(183, 28, 28)
        private val BOLUS = Color.rgb(106, 27, 154)
        private val BASAL = Color.rgb(0, 121, 107)
        private val CARBS = Color.rgb(141, 110, 99)
    }
}
