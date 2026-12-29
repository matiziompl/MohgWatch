package com.mohgwatch.phone.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.*
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.mohgwatch.core.util.GlucoseFormatter
import com.mohgwatch.core.util.InjectionSiteHelper
import com.mohgwatch.phone.MainActivity

class CompactBarWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val initial = GlucoseWidgetState.load(context)
        val todayIndex = InjectionSiteHelper.getTodayCycleIndex()

        provideContent {
            WidgetContent(GlucoseWidgetState.current(context, initial), todayIndex)
        }
    }

    @Composable
    private fun WidgetContent(
        state: GlucoseWidgetState,
        todayIndex: Int
    ) {
        val reading = state.reading
        val settings = state.settings
        val surfaceColor = WidgetThemeHelper.surface(settings.widgetBgColor)
        val primaryColor = WidgetThemeHelper.primary(settings.widgetPrimaryTheme, state.freshReading, settings)

        Row(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(surfaceColor)
                .padding(horizontal = 14.dp, vertical = 6.dp)
                .clickable(actionStartActivity(android.content.Intent(androidx.glance.LocalContext.current, MainActivity::class.java))),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (reading != null) {
                val gluColor = WidgetThemeHelper.glucoseColor(state.freshReading, settings)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = GlucoseFormatter.format(reading.value, settings.unit),
                        style = TextStyle(
                            color = gluColor,
                            fontSize = 24.sp,
                            fontWeight = FontWeight.Bold
                        )
                    )
                    Spacer(modifier = GlanceModifier.width(6.dp))
                    Text(
                        text = reading.trendArrow.symbol,
                        style = TextStyle(
                            color = primaryColor,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }

                Spacer(modifier = GlanceModifier.width(10.dp))

                val dosesText = listOfNotNull(
                    settings.doseBreakfast.takeIf { it.isNotBlank() }?.let { "Ś:$it" },
                    settings.doseLunch.takeIf { it.isNotBlank() }?.let { "O:$it" },
                    settings.doseDinner.takeIf { it.isNotBlank() }?.let { "K:$it" },
                    settings.doseNight.takeIf { it.isNotBlank() }?.let { "B:$it" }
                ).joinToString(" ")

                Column(modifier = GlanceModifier.defaultWeight()) {
                    Text(
                        text = InjectionSiteHelper.getShortSiteName(todayIndex),
                        style = TextStyle(
                            color = primaryColor,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    )
                    if (dosesText.isNotBlank()) {
                        Text(
                            text = dosesText,
                            style = TextStyle(
                                color = primaryColor,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Normal
                            ),
                            maxLines = 1
                        )
                    }
                }

                Spacer(modifier = GlanceModifier.width(6.dp))

                Text(
                    text = state.timeText,
                    style = TextStyle(color = primaryColor, fontSize = 11.sp, fontWeight = FontWeight.Normal)
                )
            } else {
                Text(
                    text = "Brak danych glukozy",
                    style = TextStyle(color = primaryColor, fontSize = 12.sp)
                )
            }
        }
    }
}

class CompactBarWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = CompactBarWidget()
}
