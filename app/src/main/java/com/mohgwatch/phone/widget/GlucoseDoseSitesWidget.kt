package com.mohgwatch.phone.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.ActionParameters
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.*
import androidx.glance.state.GlanceStateDefinition
import androidx.glance.state.PreferencesGlanceStateDefinition
import com.mohgwatch.core.util.InjectionSiteHelper

class GlucoseDoseSitesWidget : GlanceAppWidget() {

    override val stateDefinition: GlanceStateDefinition<Preferences> = PreferencesGlanceStateDefinition

    companion object {
        val MODE_KEY = intPreferencesKey("glucose_dose_sites_mode")
    }

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val initial = GlucoseWidgetState.load(context)
        val todayIndex = InjectionSiteHelper.getTodayCycleIndex()

        provideContent {
            val prefs = currentState<Preferences>()
            val mode = (prefs[MODE_KEY] ?: 0) % 3
            WidgetContent(GlucoseWidgetState.current(context, initial), todayIndex, mode)
        }
    }

    @Composable
    private fun WidgetContent(
        state: GlucoseWidgetState,
        todayIndex: Int,
        mode: Int
    ) {
        val settings = state.settings
        val surfaceColor = WidgetThemeHelper.surface(settings.widgetBgColor)
        val primaryColor = WidgetThemeHelper.primary(settings.widgetPrimaryTheme, state.freshReading, settings)

        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(surfaceColor)
                .padding(if (mode == 2) 4.dp else 10.dp)
                .clickable(actionRunCallback<ToggleMultiCombinedModeAction>()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalAlignment = Alignment.CenterVertically
        ) {
            when (mode) {
                0 -> GlucoseReadout(state, primaryColor)
                1 -> DoseLines(settings, primaryColor, 16.sp)
                else -> SitesGrid(todayIndex, primaryColor, WidgetThemeHelper.inactiveSlot(settings.widgetBgColor))
            }
        }
    }
}

class ToggleMultiCombinedModeAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        updateAppWidgetState(context, PreferencesGlanceStateDefinition, glanceId) { prefs ->
            val current = prefs[GlucoseDoseSitesWidget.MODE_KEY] ?: 0
            prefs.toMutablePreferences().apply {
                this[GlucoseDoseSitesWidget.MODE_KEY] = (current + 1) % 3
            }
        }
        GlucoseDoseSitesWidget().update(context, glanceId)
    }
}

class GlucoseDoseSitesWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = GlucoseDoseSitesWidget()
}
