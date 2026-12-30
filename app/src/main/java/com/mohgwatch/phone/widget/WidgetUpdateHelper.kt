package com.mohgwatch.phone.widget

import android.content.Context
import androidx.glance.appwidget.updateAll

object WidgetUpdateHelper {
    suspend fun updateAllWidgets(context: Context) {
        GlucoseWidgetState.reload()
        listOf(
            MohgWatchWidget(),
            InjectionSitesWidget(),
            DoseWidget(),
            GlucoseDoseSitesWidget(),
            DashboardWidget(),
            CompactBarWidget()
        ).forEach { runCatching { it.updateAll(context) } }
    }
}
