package com.mohgwatch.phone.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.*
import androidx.glance.text.FontWeight
import com.mohgwatch.core.util.InjectionSiteHelper
import com.mohgwatch.phone.MainActivity

class DashboardWidget : GlanceAppWidget() {

    override val sizeMode: SizeMode = SizeMode.Exact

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
        val size = LocalSize.current
        val surfaceColor = WidgetThemeHelper.surface(settings.widgetBgColor)
        val primaryColor = WidgetThemeHelper.primary(settings.widgetPrimaryTheme, state.freshReading, settings)
        val inactiveColor = WidgetThemeHelper.inactiveSlot(settings.widgetBgColor)
        val isHorizontal = size.width >= 200.dp && size.height < 170.dp

        val doses = dosesText(settings)

        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(surfaceColor)
                .padding(8.dp)
                .clickable(actionStartActivity(android.content.Intent(androidx.glance.LocalContext.current, MainActivity::class.java))),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isHorizontal) {
                // Układ poziomy (4x2): Glukoza po lewej, miejsca wkłuć po prawej
                Row(
                    modifier = GlanceModifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Lewa strona: Glukoza + dawki
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = GlanceModifier.defaultWeight()
                    ) {
                        if (reading != null) {
                            GlucoseLine(state, reading, primaryColor, 34.sp, 28.sp)
                            Spacer(modifier = GlanceModifier.height(2.dp))
                            WidgetText(state.timeText, primaryColor, 11.sp, FontWeight.Medium)
                        } else {
                            WidgetText("Brak danych", primaryColor, 12.sp)
                        }
                        if (doses.isNotBlank()) {
                            Spacer(modifier = GlanceModifier.height(2.dp))
                            WidgetText(doses, primaryColor, 10.sp, FontWeight.Normal)
                        }
                    }

                    // Prawa strona: Siatka wkłuć
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = GlanceModifier.defaultWeight()
                    ) {
                        SitesGrid(todayIndex, primaryColor, inactiveColor, 22.dp, corner = 5.dp, gap = 3.dp, rowPadding = 1.5.dp)
                    }
                }
            } else {
                // Układ pionowy/kwadratowy (2x2, 3x3, 4x4)
                val fontSize = if (size.width >= 240.dp) 44.sp else 32.sp
                val arrowSize = if (size.width >= 240.dp) 38.sp else 26.sp
                val boxSize = if (size.width >= 240.dp) 24.dp else 16.dp

                // Góra: Glukoza
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = GlanceModifier.fillMaxWidth().defaultWeight()
                ) {
                    if (reading != null) {
                        GlucoseLine(state, reading, primaryColor, fontSize, arrowSize)
                        WidgetText(state.timeText, primaryColor, 10.sp, FontWeight.Medium)
                    } else {
                        WidgetText("Brak danych", primaryColor, 12.sp)
                    }
                }

                if (doses.isNotBlank()) {
                    Spacer(modifier = GlanceModifier.height(2.dp))
                    WidgetText(doses, primaryColor, 10.sp, FontWeight.Normal)
                }

                // Dół: Siatka 6 wkłuć (lekko obniżona, dopasowana bez obcinania)
                Spacer(modifier = GlanceModifier.height(4.dp))
                SitesGrid(todayIndex, primaryColor, inactiveColor, boxSize, corner = 5.dp, gap = 3.dp, rowPadding = 1.5.dp)
                Spacer(modifier = GlanceModifier.height(2.dp))
            }
        }
    }
}

class DashboardWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = DashboardWidget()
}
