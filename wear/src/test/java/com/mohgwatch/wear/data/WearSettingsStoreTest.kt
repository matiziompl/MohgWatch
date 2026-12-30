package com.mohgwatch.wear.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.mohgwatch.core.model.DataSource
import com.mohgwatch.core.model.GlucoseUnit
import com.mohgwatch.core.model.TrendVibrationPattern
import com.mohgwatch.core.model.UserSettings
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class WearSettingsStoreTest {
    @get:Rule val folder = TemporaryFolder()
    private val dataStore by lazy {
        PreferenceDataStoreFactory.create { folder.root.resolve("settings.preferences_pb") }
    }
    private val store by lazy { WearSettingsStore(dataStore) }

    @Test fun `an empty store gives defaults`() = runTest {
        assertEquals(UserSettings(), store.getSettings())
    }

    @Test fun `old per-field settings stay in use until the first JSON is stored`() = runTest {
        dataStore.edit {
            it[stringPreferencesKey("unit")] = "MMOL_L"
            it[floatPreferencesKey("low_threshold")] = 80f
            it[floatPreferencesKey("high_threshold")] = 160f
            it[intPreferencesKey("poll_interval")] = 2
            it[stringPreferencesKey("language")] = "pl"
            it[stringPreferencesKey("watch_wrist_notify_mode")] = "off_only"
            it[booleanPreferencesKey("watch_notify_out_of_range")] = true
            it[booleanPreferencesKey("notify_out_of_range")] = false
            it[booleanPreferencesKey("notify_stale_data_watch")] = false
            it[intPreferencesKey("stale_data_minutes")] = 25
            it[booleanPreferencesKey("alert_low_haptic_enabled")] = false
            it[booleanPreferencesKey("alert_high_haptic_enabled")] = false
            it[booleanPreferencesKey("trend_stable_enabled")] = true
            it[stringPreferencesKey("trend_rising_pattern")] = "SHORT"
            it[stringPreferencesKey("trend_falling_pattern")] = "LONG"
            it[stringPreferencesKey("trend_stable_pattern")] = "SHORT"
        }
        val legacy = store.getSettings()
        assertEquals(UserSettings(
            unit = GlucoseUnit.MMOL_L, lowThreshold = 80f, highThreshold = 160f, watchWristNotifyMode = "off_only",
            watchNotifyOutOfRange = true, notifyOutOfRange = false, notifyStaleDataWatch = false, staleDataMinutes = 25,
            alertLowHapticEnabled = false, alertHighHapticEnabled = false, trendStableEnabled = true,
            trendRisingPattern = TrendVibrationPattern.SHORT, trendFallingPattern = TrendVibrationPattern.LONG,
            trendStablePattern = TrendVibrationPattern.SHORT), legacy)
        assertEquals(25 * 60_000L, legacy.staleAfterMillis)

        val received = UserSettings(lowThreshold = 75f, dataSource = DataSource.XDRIP, xdripStaleDataMinutes = 20)
        store.saveSettings(received)
        assertEquals(received, store.getSettings())
    }
}
