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
                GlucoseLine(state, reading, primaryColor, 24.sp, 20.sp, gap = 6.dp)
                Spacer(modifier = GlanceModifier.width(10.dp))
                Column(modifier = GlanceModifier.defaultWeight()) {
                    WidgetText(InjectionSiteHelper.getShortSiteName(todayIndex), primaryColor, 12.sp, FontWeight.Medium)
                    val doses = dosesText(settings)
                    if (doses.isNotBlank()) WidgetText(doses, primaryColor, 10.sp, FontWeight.Normal, maxLines = 1)
                }
                Spacer(modifier = GlanceModifier.width(6.dp))
                WidgetText(state.timeText, primaryColor, 11.sp, FontWeight.Normal)
            } else {
                WidgetText("Brak danych glukozy", primaryColor, 12.sp)
            }
        }
    }
}

class CompactBarWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = CompactBarWidget()
}
