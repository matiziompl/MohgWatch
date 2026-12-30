package com.mohgwatch.phone.widget

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceModifier
import androidx.glance.appwidget.cornerRadius
import androidx.glance.background
import androidx.glance.layout.*
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.mohgwatch.core.model.GlucoseReading
import com.mohgwatch.core.model.UserSettings
import com.mohgwatch.core.util.GlucoseFormatter
import com.mohgwatch.core.util.InjectionSiteHelper

@Composable
internal fun WidgetText(
    text: String, color: ColorProvider, size: TextUnit, weight: FontWeight? = null, maxLines: Int = Int.MAX_VALUE
) = Text(text = text, style = TextStyle(color = color, fontSize = size, fontWeight = weight), maxLines = maxLines)

/** Glucose value in its range colour and the trend arrow. */
@Composable
internal fun GlucoseLine(
    state: GlucoseWidgetState,
    reading: GlucoseReading,
    arrowColor: ColorProvider,
    valueSize: TextUnit,
    arrowSize: TextUnit,
    modifier: GlanceModifier = GlanceModifier,
    gap: Dp = 8.dp
) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        WidgetText(
            GlucoseFormatter.format(reading.value, state.settings.unit),
            WidgetThemeHelper.glucoseColor(state.freshReading, state.settings), valueSize, FontWeight.Bold
        )
        Spacer(modifier = GlanceModifier.width(gap))
        WidgetText(reading.trendArrow.symbol, arrowColor, arrowSize, FontWeight.Bold)
    }
}

/** A whole widget filled with the glucose value and its time. */
@Composable
internal fun ColumnScope.GlucoseReadout(state: GlucoseWidgetState, color: ColorProvider) {
    if (state.reading != null) {
        GlucoseLine(state, state.reading, color, 38.sp, 32.sp, GlanceModifier.defaultWeight())
        WidgetText(state.timeText, color, 12.sp, FontWeight.Medium)
    } else {
        WidgetText("Brak danych", color, 14.sp)
    }
}

/** A whole widget filled with the four doses, one per line. */
@Composable
internal fun ColumnScope.DoseLines(settings: UserSettings, color: ColorProvider, size: TextUnit) {
    Spacer(modifier = GlanceModifier.defaultWeight())
    settings.doses().forEach { (label, dose) ->
        WidgetText("$label: ${dose.ifBlank { "—" }}", color, size, FontWeight.Bold)
        Spacer(modifier = GlanceModifier.defaultWeight())
    }
}

/** The entered doses in one line, empty when there are none. */
internal fun dosesText(settings: UserSettings): String =
    settings.doses().filter { it.second.isNotBlank() }.joinToString(" ") { (label, dose) -> "$label:$dose" }

private fun UserSettings.doses() = listOf("Ś" to doseBreakfast, "O" to doseLunch, "K" to doseDinner, "B" to doseNight)

/** Injection sites as seen looking down at one's own body: the lower sites are in the top row. */
@Composable
internal fun SitesGrid(
    todayIndex: Int,
    activeColor: ColorProvider,
    inactiveColor: ColorProvider,
    boxSize: Dp = 30.dp,
    corner: Dp = 7.dp,
    gap: Dp = 6.dp,
    rowPadding: Dp = 2.dp
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        for ((left, right) in InjectionSiteHelper.GRID_SLOTS) {
            Row(modifier = GlanceModifier.padding(vertical = rowPadding), verticalAlignment = Alignment.CenterVertically) {
                SiteBox(if (left == todayIndex) activeColor else inactiveColor, boxSize, corner)
                Spacer(modifier = GlanceModifier.width(gap))
                SiteBox(if (right == todayIndex) activeColor else inactiveColor, boxSize, corner)
            }
        }
    }
}

@Composable
private fun SiteBox(color: ColorProvider, size: Dp, corner: Dp) =
    Spacer(modifier = GlanceModifier.size(size).cornerRadius(corner).background(color))
