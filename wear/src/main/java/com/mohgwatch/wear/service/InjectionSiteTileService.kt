package com.mohgwatch.wear.service

import com.mohgwatch.wear.tile.InjectionSiteTileRenderer

/**
 * Tile z rotacją miejsc wkłucia na zegarku (Wear OS).
 * Dostępny przez przesunięcie kafelków w Wear OS.
 */
class InjectionSiteTileService : BitmapTileService("injection_site_tile", "injection_site_tile_images", 466) {
    override suspend fun renderBitmap() = InjectionSiteTileRenderer.renderTile()

    // Odświeżanie co godzinę (data zmienia się o północy)
    override suspend fun freshnessMillis() = 60 * 60 * 1000L
}
