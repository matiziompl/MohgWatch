package com.mohgwatch.wear.service

import android.graphics.Bitmap
import com.mohgwatch.wear.data.GlucoseRepository
import com.mohgwatch.wear.data.WearSettingsStore
import com.mohgwatch.wear.tile.ChartRenderer
import com.mohgwatch.wear.tile.chartWindow

class GlucoseHistoryTileService : BitmapTileService("glucose_chart", "glucose_tile_charts", 384) {
    private val repository by lazy { GlucoseRepository(this) }

    override suspend fun renderBitmap(): Bitmap {
        val window = chartWindow(System.currentTimeMillis())
        return ChartRenderer.renderChart(repository.getReadingsSince(window.first), window, WearSettingsStore(this).getSettings())
    }

    override suspend fun freshnessMillis(): Long = WearSettingsStore(this).getSettings().staleAfterMillis
}
