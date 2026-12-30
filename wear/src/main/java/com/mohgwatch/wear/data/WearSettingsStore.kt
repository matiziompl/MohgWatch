package com.mohgwatch.wear.data

import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import com.mohgwatch.core.model.GlucoseUnit
import com.mohgwatch.core.model.UserSettings
import com.mohgwatch.core.model.TrendVibrationPattern
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.wearSettingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "mohgwatch_wear_settings"
)

private val SETTINGS_JSON = stringPreferencesKey("settings_json")

class WearSettingsStore internal constructor(private val dataStore: DataStore<Preferences>) {

    constructor(context: Context) : this(context.wearSettingsDataStore)

    val settingsFlow: Flow<UserSettings> = dataStore.data.map { prefs ->
        val json = prefs[SETTINGS_JSON] ?: return@map legacySettings(prefs)
        try {
            UserSettings.fromJson(json)
        } catch (e: Exception) {
            Log.e("WearSettingsStore", "Nieczytelne zapisane ustawienia", e)
            legacySettings(prefs)
        }
    }

    suspend fun getSettings(): UserSettings = settingsFlow.first()

    suspend fun saveSettings(settings: UserSettings) {
        dataStore.edit { it[SETTINGS_JSON] = settings.toJson() }
    }
}

/**
 * LEGACY: field-by-field settings stored up to v3.6, read until the phone sends the first JSON.
 * Remove once no watch updates from v3.6 or older. The old stale_data_minutes was already the limit
 * of the active source, so it stays valid with the default dataSource.
 */
private fun legacySettings(prefs: Preferences): UserSettings {
    val defaults = UserSettings()
    fun flag(name: String, default: Boolean) = prefs[booleanPreferencesKey(name)] ?: default
    fun pattern(name: String) = TrendVibrationPattern.fromName(prefs[stringPreferencesKey(name)])
    return UserSettings(
        unit = GlucoseUnit.entries.firstOrNull { it.name == prefs[stringPreferencesKey("unit")] } ?: defaults.unit,
        lowThreshold = prefs[floatPreferencesKey("low_threshold")] ?: defaults.lowThreshold,
        highThreshold = prefs[floatPreferencesKey("high_threshold")] ?: defaults.highThreshold,
        watchWristNotifyMode = prefs[stringPreferencesKey("watch_wrist_notify_mode")] ?: defaults.watchWristNotifyMode,
        watchNotifyOutOfRange = flag("watch_notify_out_of_range", defaults.watchNotifyOutOfRange),
        notifyOutOfRange = flag("notify_out_of_range", defaults.notifyOutOfRange),
        notifyStaleDataWatch = flag("notify_stale_data_watch", defaults.notifyStaleDataWatch),
        staleDataMinutes = prefs[intPreferencesKey("stale_data_minutes")] ?: defaults.staleDataMinutes,
        alertLowHapticEnabled = flag("alert_low_haptic_enabled", defaults.alertLowHapticEnabled),
        alertHighHapticEnabled = flag("alert_high_haptic_enabled", defaults.alertHighHapticEnabled),
        trendStableEnabled = flag("trend_stable_enabled", defaults.trendStableEnabled),
        trendRisingPattern = pattern("trend_rising_pattern"),
        trendFallingPattern = pattern("trend_falling_pattern"),
        trendStablePattern = pattern("trend_stable_pattern")
    )
}
