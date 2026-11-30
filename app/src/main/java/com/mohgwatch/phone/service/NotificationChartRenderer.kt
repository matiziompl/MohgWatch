package com.mohgwatch.phone.service

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.ui.graphics.toArgb
import com.mohgwatch.core.model.AppTheme
import com.mohgwatch.core.model.GlucoseReading
import com.mohgwatch.core.model.UserSettings
import com.mohgwatch.core.util.GlucoseFormatter
import com.mohgwatch.phone.data.history.HistoryCsv
import com.mohgwatch.phone.ui.chart.ChartScale
import com.mohgwatch.phone.ui.chart.GlucoseBand
import com.mohgwatch.phone.ui.theme.GlucoseHigh
import com.mohgwatch.phone.ui.theme.GlucoseLow
import com.mohgwatch.phone.ui.theme.GlucoseVeryHigh
import com.mohgwatch.phone.ui.theme.TextSecondaryDark
import com.mohgwatch.phone.ui.theme.TextSecondaryLight
import com.mohgwatch.phone.ui.theme.resolvePrimaryTheme
import com.mohgwatch.phone.ui.theme.themeSwatch
import java.time.Instant
import java.time.format.DateTimeFormatter

/**
 * Expanded-notification chart: points coloured by range plus both threshold lines, on a transparent
 * background. The palette follows the system night mode because the notification shade does.
 */
internal object NotificationChartRenderer {
    private val hourOnly = DateTimeFormatter.ofPattern("HH")

    /** [compact] is the strip for the collapsed notification: no labels or grid, only thresholds and points. */
    fun render(readings: List<GlucoseReading>, settings: UserSettings, nowMillis: Long, night: Boolean, density: Float,
               compact: Boolean = false): Bitmap {
        val width = if (compact) (COMPACT_WIDTH_DP * density).toInt() else (340 * density).toInt().coerceIn(340, 1080)
        val height = if (compact) (COMPACT_HEIGHT_DP * density).toInt() else (width * 0.45f).toInt()
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val from = nowMillis - settings.notificationChartHours * 60 * 60_000L
        val visible = readings.filter { it.timestamp in from..nowMillis }
        val scale = ChartScale.of(from, nowMillis, visible.map { it.value }, settings.lowThreshold, settings.highThreshold)

        val left = (if (compact) 2 else 34) * density
        val top = (if (compact) 3 else 6) * density
        val bottom = (if (compact) 3 else 16) * density
        val chartWidth = width - left - 4 * density
        val chartHeight = height - top - bottom
        fun px(timestamp: Long) = left + scale.x(timestamp, chartWidth)
        fun py(value: Float) = top + scale.y(value, chartHeight)

        val muted = (if (night) TextSecondaryDark else TextSecondaryLight).toArgb()
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = muted; textSize = 11 * density }
        val grid = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = muted; alpha = 70; strokeWidth = density }
        if (!compact) ChartScale.hourTicks(from, nowMillis, HistoryCsv.POLAND, if (settings.notificationChartHours >= 6) 2 else 1).forEach { tick ->
            val x = px(tick)
            canvas.drawLine(x, top, x, top + chartHeight, grid)
            val label = Instant.ofEpochMilli(tick).atZone(HistoryCsv.POLAND).format(hourOnly)
            val labelX = (x - text.measureText(label) / 2).coerceIn(left, width - text.measureText(label))
            canvas.drawText(label, labelX, height - 3 * density, text)
        }

        val threshold = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = 0.75f * density }
        listOf(settings.highThreshold to GlucoseHigh.toArgb(), settings.lowThreshold to GlucoseLow.toArgb()).forEach { (value, color) ->
            val y = py(value)
            threshold.color = color
            canvas.drawLine(left, y, width.toFloat(), y, threshold)
            if (!compact) {
                text.color = color
                canvas.drawText(GlucoseFormatter.format(value, settings.unit), 0f, y + text.textSize / 3, text)
            }
        }

        val inRange = (themeSwatch(resolvePrimaryTheme(settings.appTheme, settings.logBackgroundColor), night)
            ?: themeSwatch(AppTheme.DEFAULT, night)!!).toArgb()
        val dot = Paint(Paint.ANTI_ALIAS_FLAG)
        visible.forEach { reading ->
            dot.color = when (ChartScale.band(reading.value, settings.lowThreshold, settings.highThreshold, settings.veryHighThreshold)) {
                GlucoseBand.LOW -> GlucoseLow.toArgb()
                GlucoseBand.HIGH -> GlucoseHigh.toArgb()
                GlucoseBand.VERY_HIGH -> GlucoseVeryHigh.toArgb()
                GlucoseBand.NORMAL -> inRange
            }
            canvas.drawCircle(px(reading.timestamp), py(reading.value), (if (compact) 1.6f else 2.5f) * density, dot)
        }
        return bitmap
    }

    /** Fits the collapsed custom notification (Android limits its content to about 48 dp). */
    const val COMPACT_WIDTH_DP = 120
    const val COMPACT_HEIGHT_DP = 40
}
