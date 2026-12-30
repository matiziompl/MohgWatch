package com.mohgwatch.phone.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import com.mohgwatch.core.model.AppTheme
import com.mohgwatch.core.model.ChartOverlayMode
import com.mohgwatch.core.model.SensorLife
import com.mohgwatch.core.model.DataSource
import com.mohgwatch.core.model.SoundRepeat
import com.mohgwatch.core.model.GlucoseUnit
import com.mohgwatch.core.model.ThemeMode
import com.mohgwatch.core.model.UserSettings
import com.mohgwatch.core.model.TrendVibrationPattern
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

internal val NIGHT_TIME = Regex("(?:[01][0-9]|2[0-3]):[0-5][0-9]")

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "mohgwatch_settings"
)

/**
 * Przechowywanie ustawień użytkownika (jednostki, progi, interwał, przycisk demo).
 */
class SettingsStore(private val context: Context) {

    private object Keys {
        val UNIT = stringPreferencesKey("unit")
        val LOW_THRESHOLD = floatPreferencesKey("low_threshold")
        val HIGH_THRESHOLD = floatPreferencesKey("high_threshold")
        val VERY_HIGH_THRESHOLD = floatPreferencesKey("very_high_threshold")
        val POLL_INTERVAL = intPreferencesKey("poll_interval")
        val SHOW_DEMO_BUTTON = booleanPreferencesKey("show_demo_button")
        val APP_THEME = stringPreferencesKey("app_theme")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val NOTIFY_DISCONNECT = booleanPreferencesKey("notify_disconnect")
        val NOTIFY_OUT_OF_RANGE = booleanPreferencesKey("notify_out_of_range")
        val NOTIFY_STALE_DATA_WATCH = booleanPreferencesKey("notify_stale_data_watch")
        val STALE_DATA_MINUTES = intPreferencesKey("stale_data_minutes")
        val ALERT_SNOOZE_MINUTES = intPreferencesKey("alert_snooze_minutes")
        val ALERT_LOW_HAPTIC_ENABLED = booleanPreferencesKey("alert_low_haptic_enabled")
        val ALERT_HIGH_HAPTIC_ENABLED = booleanPreferencesKey("alert_high_haptic_enabled")
        val TREND_STABLE_ENABLED = booleanPreferencesKey("trend_stable_enabled")
        val TREND_RISING_PATTERN = stringPreferencesKey("trend_rising_pattern")
        val TREND_FALLING_PATTERN = stringPreferencesKey("trend_falling_pattern")
        val TREND_STABLE_PATTERN = stringPreferencesKey("trend_stable_pattern")
        val DISCONNECT_SOUND_URI = stringPreferencesKey("disconnect_sound_uri")
        val LOW_GLUCOSE_SOUND_URI = stringPreferencesKey("low_glucose_sound_uri")
        val HIGH_GLUCOSE_SOUND_URI = stringPreferencesKey("high_glucose_sound_uri")
        val NOTIFICATION_VOLUME = floatPreferencesKey("notification_volume")
        val NIGHT_MODE_ENABLED = booleanPreferencesKey("night_mode_enabled")
        val NIGHT_START_TIME = stringPreferencesKey("night_start_time")
        val NIGHT_END_TIME = stringPreferencesKey("night_end_time")
        val NIGHT_NOTIFICATION_VOLUME = floatPreferencesKey("night_notification_volume")
        val LOG_BACKGROUND_COLOR = stringPreferencesKey("log_background_color")
        val NOTIFICATION_SOUND_DELAY_SECONDS = intPreferencesKey("notification_sound_delay_seconds")
        val PERSISTENT_WAKELOCK_ENABLED = booleanPreferencesKey("persistent_wakelock_enabled")
        val SHOW_INJECTION_SITES = booleanPreferencesKey("show_injection_sites")
        val WIDGET_PRIMARY_THEME = stringPreferencesKey("widget_primary_theme")
        val WIDGET_BG_COLOR = stringPreferencesKey("widget_bg_color")
        val WIDGET_GLUCOSE_COLOR = stringPreferencesKey("widget_glucose_color")
        val COLOR_PICKER_STYLE = stringPreferencesKey("color_picker_style")
        val HIDE_STATUS_HEADER = booleanPreferencesKey("hide_status_header")
        val HIDE_CLEAR_ALERTS_BUTTON = booleanPreferencesKey("hide_clear_alerts_button")
        val MUTE_PHONE_WHEN_WATCH_CONNECTED = booleanPreferencesKey("mute_phone_when_watch_connected")
        val IS_SYNC_ENABLED = booleanPreferencesKey("is_sync_enabled")
        val SHOW_WRIST_STATUS_IN_NOTIFICATION = booleanPreferencesKey("show_wrist_status_in_notification")
        val WATCH_WRIST_NOTIFY_MODE = stringPreferencesKey("watch_wrist_notify_mode")
        val DOSE_BREAKFAST = stringPreferencesKey("dose_breakfast")
        val DOSE_LUNCH = stringPreferencesKey("dose_lunch")
        val DOSE_DINNER = stringPreferencesKey("dose_dinner")
        val DOSE_NIGHT = stringPreferencesKey("dose_night")
        val WATCH_NOTIFY_OUT_OF_RANGE = booleanPreferencesKey("watch_notify_out_of_range")
        val NIGHT_PHONE_NOTIFICATIONS_ENABLED = booleanPreferencesKey("night_phone_notifications_enabled")
        val DATA_SOURCE = stringPreferencesKey("data_source")
        val XDRIP_STALE_DATA_MINUTES = intPreferencesKey("xdrip_stale_data_minutes")
        val SHOW_SOURCE_ON_STATUS = booleanPreferencesKey("show_source_on_status")
        val SHOW_SOURCE_IN_NOTIFICATION = booleanPreferencesKey("show_source_in_notification")
        val LOW_SOUND_REPEAT_MODE = stringPreferencesKey("low_sound_repeat_mode")
        val LOW_SOUND_REPEAT_COUNT = intPreferencesKey("low_sound_repeat_count")
        val LOW_SOUND_REPEAT_SECONDS = intPreferencesKey("low_sound_repeat_seconds")
        val HIGH_SOUND_REPEAT_MODE = stringPreferencesKey("high_sound_repeat_mode")
        val HIGH_SOUND_REPEAT_COUNT = intPreferencesKey("high_sound_repeat_count")
        val HIGH_SOUND_REPEAT_SECONDS = intPreferencesKey("high_sound_repeat_seconds")
        val DISCONNECT_SOUND_REPEAT_MODE = stringPreferencesKey("disconnect_sound_repeat_mode")
        val DISCONNECT_SOUND_REPEAT_COUNT = intPreferencesKey("disconnect_sound_repeat_count")
        val DISCONNECT_SOUND_REPEAT_SECONDS = intPreferencesKey("disconnect_sound_repeat_seconds")
        val ACCENT_THEME = stringPreferencesKey("accent_theme")
        val HISTORY_TAB_ENABLED = booleanPreferencesKey("history_tab_enabled")
        val HISTORY_RETENTION_DAYS = intPreferencesKey("history_retention_days")
        val BOLUS_SUGGESTION_STEP = floatPreferencesKey("bolus_suggestion_step")
        val NOTIFICATION_SHOW_DELTA = booleanPreferencesKey("notification_show_delta")
        val NOTIFICATION_CHART_ENABLED = booleanPreferencesKey("notification_chart_enabled")
        val NOTIFICATION_CHART_HOURS = intPreferencesKey("notification_chart_hours")
        val NOTIFICATION_CHART_ALWAYS_VISIBLE = booleanPreferencesKey("notification_chart_always_visible")
        val CHART_INJECTION_LINES = stringPreferencesKey("chart_injection_lines")
        val CHART_INJECTION_TIME_ALWAYS = booleanPreferencesKey("chart_injection_time_always")
        val CHART_SCRUB_ENABLED = booleanPreferencesKey("chart_scrub_enabled")
        val CHART_GRID_BASE = intPreferencesKey("chart_grid_base")
        val CHART_GRID_STEP = intPreferencesKey("chart_grid_step")
        val MULTIPLIER_WHEEL = booleanPreferencesKey("multiplier_wheel")
        val HOME_CHART_RANGE = intPreferencesKey("home_chart_range")
        val INSULIN_WHEEL = booleanPreferencesKey("insulin_wheel")
        val MEAL_CYCLE_INCLUDES_NIGHT = booleanPreferencesKey("meal_cycle_includes_night")
        val XDRIP_SENSOR_START = longPreferencesKey("xdrip_sensor_start")
        val XDRIP_SENSOR_END = longPreferencesKey("xdrip_sensor_end")
        val XDRIP_SENSOR_LIFETIME_HOURS = intPreferencesKey("xdrip_sensor_lifetime_hours")
        val URGENT_LOW_ENABLED = booleanPreferencesKey("urgent_low_enabled")
        val URGENT_LOW_MG_DL = intPreferencesKey("urgent_low_mg_dl")
        val URGENT_LOW_REPEAT_MINUTES = intPreferencesKey("urgent_low_repeat_minutes")
        val PREDICT_LOW_ENABLED = booleanPreferencesKey("predict_low_enabled")
        val BASAL_REMINDER_ENABLED = booleanPreferencesKey("basal_reminder_enabled")
        val BASAL_REMINDER_TIME = stringPreferencesKey("basal_reminder_time")
        val SENSOR_END_REMINDER_ENABLED = booleanPreferencesKey("sensor_end_reminder_enabled")
        val CHART_TARGET_LOW = intPreferencesKey("chart_target_low")
        val CHART_TARGET_HIGH = intPreferencesKey("chart_target_high")
        val DAY_SUMMARY_ON_HOME = booleanPreferencesKey("day_summary_on_home")
        val DAY_SUMMARY_ON_STATUS = booleanPreferencesKey("day_summary_on_status")
        val PATIENT_NAME = stringPreferencesKey("patient_name")
        val PATIENT_BIRTH_DATE = stringPreferencesKey("patient_birth_date")
    }

    private fun <T> allowed(value: T?, options: List<T>, default: T): T = value?.takeIf { it in options } ?: default

    /** Older versions stored the text field as typed, so an unfinished time may still be on the disk. */
    private fun nightTime(value: String?, default: String): String = value?.takeIf(NIGHT_TIME::matches) ?: default

    private fun repeatMode(value: String?): String =
        if (value == SoundRepeat.DURATION) SoundRepeat.DURATION else SoundRepeat.COUNT
    private fun repeatCount(value: Int?): Int = (value ?: 1).coerceIn(SoundRepeat.MIN_COUNT, SoundRepeat.MAX_COUNT)
    private fun repeatSeconds(value: Int?): Int = (value ?: 60).coerceIn(SoundRepeat.MIN_SECONDS, SoundRepeat.MAX_SECONDS)

    val settingsFlow: Flow<UserSettings> = context.settingsDataStore.data.map(::read)

    suspend fun getSettings(): UserSettings = settingsFlow.first()

    /**
     * The only way to change settings: [change] gets the stored values inside the DataStore transaction, so it can
     * neither undo a simultaneous change nor save defaults shown before loading. Returns the stored result.
     */
    suspend fun update(change: (UserSettings) -> UserSettings): UserSettings =
        read(context.settingsDataStore.edit { prefs -> write(prefs, change(read(prefs))) })

    suspend fun setSyncEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.IS_SYNC_ENABLED] = enabled
        }
    }

    private fun read(prefs: Preferences): UserSettings =
        UserSettings(
            unit = prefs[Keys.UNIT]?.let {
                try { GlucoseUnit.valueOf(it) } catch (e: Exception) { GlucoseUnit.MG_DL }
            } ?: GlucoseUnit.MG_DL,
            lowThreshold = prefs[Keys.LOW_THRESHOLD] ?: 70f,
            highThreshold = prefs[Keys.HIGH_THRESHOLD] ?: 180f,
            veryHighThreshold = prefs[Keys.VERY_HIGH_THRESHOLD] ?: 250f,
            pollIntervalMinutes = prefs[Keys.POLL_INTERVAL] ?: 5,
            showDemoButton = prefs[Keys.SHOW_DEMO_BUTTON] ?: true,
            appTheme = prefs[Keys.APP_THEME]?.let {
                try { AppTheme.valueOf(it) } catch (e: Exception) { AppTheme.DEFAULT }
            } ?: AppTheme.DEFAULT,
            themeMode = prefs[Keys.THEME_MODE]?.let {
                try { ThemeMode.valueOf(it) } catch (e: Exception) { ThemeMode.SYSTEM }
            } ?: ThemeMode.SYSTEM,
            notifyDisconnect = prefs[Keys.NOTIFY_DISCONNECT] ?: true,
            notifyOutOfRange = prefs[Keys.NOTIFY_OUT_OF_RANGE] ?: true,
            notifyStaleDataWatch = prefs[Keys.NOTIFY_STALE_DATA_WATCH] ?: true,
            staleDataMinutes = (prefs[Keys.STALE_DATA_MINUTES] ?: 10).coerceIn(1, 60),
            alertSnoozeMinutes = (prefs[Keys.ALERT_SNOOZE_MINUTES] ?: 15).coerceIn(0, 30),
            alertLowHapticEnabled = prefs[Keys.ALERT_LOW_HAPTIC_ENABLED] ?: true,
            alertHighHapticEnabled = prefs[Keys.ALERT_HIGH_HAPTIC_ENABLED] ?: true,
            trendStableEnabled = prefs[Keys.TREND_STABLE_ENABLED] ?: false,
            trendRisingPattern = TrendVibrationPattern.fromName(prefs[Keys.TREND_RISING_PATTERN]),
            trendFallingPattern = TrendVibrationPattern.fromName(prefs[Keys.TREND_FALLING_PATTERN]),
            trendStablePattern = TrendVibrationPattern.fromName(prefs[Keys.TREND_STABLE_PATTERN]),
            disconnectSoundUri = prefs[Keys.DISCONNECT_SOUND_URI],
            lowGlucoseSoundUri = prefs[Keys.LOW_GLUCOSE_SOUND_URI],
            highGlucoseSoundUri = prefs[Keys.HIGH_GLUCOSE_SOUND_URI],
            notificationVolume = prefs[Keys.NOTIFICATION_VOLUME] ?: 1.0f,
            nightModeEnabled = prefs[Keys.NIGHT_MODE_ENABLED] ?: true,
            nightStartTime = nightTime(prefs[Keys.NIGHT_START_TIME], "22:00"),
            nightEndTime = nightTime(prefs[Keys.NIGHT_END_TIME], "07:00"),
            nightNotificationVolume = prefs[Keys.NIGHT_NOTIFICATION_VOLUME] ?: 1.0f,
            logBackgroundColor = prefs[Keys.LOG_BACKGROUND_COLOR]?.let {
                try { com.mohgwatch.core.model.LogBgColor.valueOf(it) } catch (e: Exception) { com.mohgwatch.core.model.LogBgColor.WHITE }
            } ?: com.mohgwatch.core.model.LogBgColor.WHITE,
            notificationSoundDelaySeconds = prefs[Keys.NOTIFICATION_SOUND_DELAY_SECONDS] ?: 5,
            persistentWakeLockEnabled = prefs[Keys.PERSISTENT_WAKELOCK_ENABLED] ?: false,
            showInjectionSites = prefs[Keys.SHOW_INJECTION_SITES] ?: false,
            widgetPrimaryTheme = prefs[Keys.WIDGET_PRIMARY_THEME]?.let {
                try { AppTheme.valueOf(it) } catch (e: Exception) { AppTheme.DEFAULT }
            } ?: AppTheme.DEFAULT,
            widgetBgColor = prefs[Keys.WIDGET_BG_COLOR]?.let {
                try { com.mohgwatch.core.model.WidgetBgColor.valueOf(it) } catch (e: Exception) { com.mohgwatch.core.model.WidgetBgColor.SYSTEM }
            } ?: com.mohgwatch.core.model.WidgetBgColor.SYSTEM,
            widgetGlucoseColor = prefs[Keys.WIDGET_GLUCOSE_COLOR] ?: "by_range",
            colorPickerStyle = prefs[Keys.COLOR_PICKER_STYLE] ?: "list",
            hideStatusHeader = prefs[Keys.HIDE_STATUS_HEADER] ?: false,
            hideClearAlertsButton = prefs[Keys.HIDE_CLEAR_ALERTS_BUTTON] ?: false,
            mutePhoneWhenWatchConnected = prefs[Keys.MUTE_PHONE_WHEN_WATCH_CONNECTED] ?: true,
            isSyncEnabled = prefs[Keys.IS_SYNC_ENABLED] ?: true,
            showWristStatusInNotification = prefs[Keys.SHOW_WRIST_STATUS_IN_NOTIFICATION] ?: true,
            watchWristNotifyMode = prefs[Keys.WATCH_WRIST_NOTIFY_MODE] ?: "both",
            doseBreakfast = prefs[Keys.DOSE_BREAKFAST] ?: "",
            doseLunch = prefs[Keys.DOSE_LUNCH] ?: "",
            doseDinner = prefs[Keys.DOSE_DINNER] ?: "",
            doseNight = prefs[Keys.DOSE_NIGHT] ?: "",
            watchNotifyOutOfRange = prefs[Keys.WATCH_NOTIFY_OUT_OF_RANGE] ?: false,
            nightPhoneNotificationsEnabled = prefs[Keys.NIGHT_PHONE_NOTIFICATIONS_ENABLED] ?: false,
            // A missing key is an existing LibreLinkUp installation.
            dataSource = prefs[Keys.DATA_SOURCE]?.let { runCatching { DataSource.valueOf(it) }.getOrNull() } ?: DataSource.LIBRE_LINK_UP,
            xdripStaleDataMinutes = (prefs[Keys.XDRIP_STALE_DATA_MINUTES] ?: 15).coerceIn(1, 60),
            showSourceOnStatus = prefs[Keys.SHOW_SOURCE_ON_STATUS] ?: true,
            showSourceInNotification = prefs[Keys.SHOW_SOURCE_IN_NOTIFICATION] ?: true,
            lowSoundRepeatMode = repeatMode(prefs[Keys.LOW_SOUND_REPEAT_MODE]),
            lowSoundRepeatCount = repeatCount(prefs[Keys.LOW_SOUND_REPEAT_COUNT]),
            lowSoundRepeatSeconds = repeatSeconds(prefs[Keys.LOW_SOUND_REPEAT_SECONDS]),
            highSoundRepeatMode = repeatMode(prefs[Keys.HIGH_SOUND_REPEAT_MODE]),
            highSoundRepeatCount = repeatCount(prefs[Keys.HIGH_SOUND_REPEAT_COUNT]),
            highSoundRepeatSeconds = repeatSeconds(prefs[Keys.HIGH_SOUND_REPEAT_SECONDS]),
            disconnectSoundRepeatMode = repeatMode(prefs[Keys.DISCONNECT_SOUND_REPEAT_MODE]),
            disconnectSoundRepeatCount = repeatCount(prefs[Keys.DISCONNECT_SOUND_REPEAT_COUNT]),
            disconnectSoundRepeatSeconds = repeatSeconds(prefs[Keys.DISCONNECT_SOUND_REPEAT_SECONDS]),
            accentTheme = prefs[Keys.ACCENT_THEME]?.let { runCatching { AppTheme.valueOf(it) }.getOrNull() } ?: AppTheme.MATCH_BACKGROUND,
            historyTabEnabled = prefs[Keys.HISTORY_TAB_ENABLED] ?: true,
            historyRetentionDays = allowed(prefs[Keys.HISTORY_RETENTION_DAYS], UserSettings.HISTORY_RETENTION_DAYS, 365),
            bolusSuggestionStep = allowed(prefs[Keys.BOLUS_SUGGESTION_STEP], UserSettings.BOLUS_SUGGESTION_STEPS, 0.5f),
            notificationShowDelta = prefs[Keys.NOTIFICATION_SHOW_DELTA] ?: true,
            notificationChartEnabled = prefs[Keys.NOTIFICATION_CHART_ENABLED] ?: false,
            notificationChartHours = allowed(prefs[Keys.NOTIFICATION_CHART_HOURS], UserSettings.NOTIFICATION_CHART_HOURS, 3),
            notificationChartAlwaysVisible = prefs[Keys.NOTIFICATION_CHART_ALWAYS_VISIBLE] ?: false,
            chartInjectionLines = prefs[Keys.CHART_INJECTION_LINES]?.let { runCatching { ChartOverlayMode.valueOf(it) }.getOrNull() }
                ?: ChartOverlayMode.ON_HOLD,
            chartInjectionTimeAlways = prefs[Keys.CHART_INJECTION_TIME_ALWAYS] ?: false,
            chartScrubEnabled = prefs[Keys.CHART_SCRUB_ENABLED] ?: true,
            chartGridBaseMgDl = (prefs[Keys.CHART_GRID_BASE] ?: 100).coerceIn(UserSettings.CHART_GRID_BASE_RANGE),
            chartGridStepMgDl = (prefs[Keys.CHART_GRID_STEP] ?: 50).coerceIn(UserSettings.CHART_GRID_STEP_RANGE),
            multiplierWheel = prefs[Keys.MULTIPLIER_WHEEL] ?: true,
            homeChartRange = allowed(prefs[Keys.HOME_CHART_RANGE], UserSettings.HOME_CHART_RANGES, 12),
            insulinWheel = prefs[Keys.INSULIN_WHEEL] ?: true,
            mealCycleIncludesNight = prefs[Keys.MEAL_CYCLE_INCLUDES_NIGHT] ?: false,
            xdripSensorStartMillis = (prefs[Keys.XDRIP_SENSOR_START] ?: 0L).coerceAtLeast(0L),
            xdripSensorEndMillis = (prefs[Keys.XDRIP_SENSOR_END] ?: 0L).coerceAtLeast(0L),
            xdripSensorLifetimeHours = (prefs[Keys.XDRIP_SENSOR_LIFETIME_HOURS] ?: 240).coerceIn(1, SensorLife.MAX_LIFETIME_HOURS),
            urgentLowEnabled = prefs[Keys.URGENT_LOW_ENABLED] ?: true,
            urgentLowMgDl = (prefs[Keys.URGENT_LOW_MG_DL] ?: 54).coerceIn(UserSettings.URGENT_LOW_RANGE),
            urgentLowRepeatMinutes = (prefs[Keys.URGENT_LOW_REPEAT_MINUTES] ?: 5).coerceIn(UserSettings.URGENT_LOW_REPEAT_RANGE),
            predictLowEnabled = prefs[Keys.PREDICT_LOW_ENABLED] ?: true,
            basalReminderEnabled = prefs[Keys.BASAL_REMINDER_ENABLED] ?: true,
            basalReminderTime = nightTime(prefs[Keys.BASAL_REMINDER_TIME], "23:00"),
            sensorEndReminderEnabled = prefs[Keys.SENSOR_END_REMINDER_ENABLED] ?: true,
            chartTargetLowMgDl = (prefs[Keys.CHART_TARGET_LOW] ?: 70).coerceIn(UserSettings.CHART_TARGET_LOW_RANGE),
            chartTargetHighMgDl = (prefs[Keys.CHART_TARGET_HIGH] ?: 180).coerceIn(UserSettings.CHART_TARGET_HIGH_RANGE),
            daySummaryOnHome = prefs[Keys.DAY_SUMMARY_ON_HOME] ?: true,
            daySummaryOnStatus = prefs[Keys.DAY_SUMMARY_ON_STATUS] ?: true,
            patientName = (prefs[Keys.PATIENT_NAME] ?: "").take(UserSettings.PATIENT_NAME_MAX_LENGTH),
            patientBirthDate = prefs[Keys.PATIENT_BIRTH_DATE]?.takeIf(PatientProfile::isValidBirthDate) ?: ""
        )

    private fun write(prefs: MutablePreferences, settings: UserSettings) {
        prefs[Keys.UNIT] = settings.unit.name
        prefs[Keys.LOW_THRESHOLD] = settings.lowThreshold
        prefs[Keys.HIGH_THRESHOLD] = settings.highThreshold
        prefs[Keys.VERY_HIGH_THRESHOLD] = settings.veryHighThreshold
        prefs[Keys.POLL_INTERVAL] = settings.pollIntervalMinutes
        prefs[Keys.SHOW_DEMO_BUTTON] = settings.showDemoButton
        prefs[Keys.APP_THEME] = settings.appTheme.name
        prefs[Keys.THEME_MODE] = settings.themeMode.name
        prefs[Keys.NOTIFY_DISCONNECT] = settings.notifyDisconnect
        prefs[Keys.NOTIFY_OUT_OF_RANGE] = settings.notifyOutOfRange
        prefs[Keys.NOTIFY_STALE_DATA_WATCH] = settings.notifyStaleDataWatch
        prefs[Keys.STALE_DATA_MINUTES] = settings.staleDataMinutes.coerceIn(1, 60)
        prefs[Keys.ALERT_SNOOZE_MINUTES] = settings.alertSnoozeMinutes.coerceIn(0, 30)
        prefs[Keys.ALERT_LOW_HAPTIC_ENABLED] = settings.alertLowHapticEnabled
        prefs[Keys.ALERT_HIGH_HAPTIC_ENABLED] = settings.alertHighHapticEnabled
        prefs[Keys.TREND_STABLE_ENABLED] = settings.trendStableEnabled
        prefs[Keys.TREND_RISING_PATTERN] = settings.trendRisingPattern.name
        prefs[Keys.TREND_FALLING_PATTERN] = settings.trendFallingPattern.name
        prefs[Keys.TREND_STABLE_PATTERN] = settings.trendStablePattern.name
        settings.disconnectSoundUri?.let { prefs[Keys.DISCONNECT_SOUND_URI] = it } ?: prefs.remove(Keys.DISCONNECT_SOUND_URI)
        settings.lowGlucoseSoundUri?.let { prefs[Keys.LOW_GLUCOSE_SOUND_URI] = it } ?: prefs.remove(Keys.LOW_GLUCOSE_SOUND_URI)
        settings.highGlucoseSoundUri?.let { prefs[Keys.HIGH_GLUCOSE_SOUND_URI] = it } ?: prefs.remove(Keys.HIGH_GLUCOSE_SOUND_URI)
        prefs[Keys.NOTIFICATION_VOLUME] = settings.notificationVolume
        prefs[Keys.NIGHT_MODE_ENABLED] = settings.nightModeEnabled
        prefs[Keys.NIGHT_START_TIME] = settings.nightStartTime
        prefs[Keys.NIGHT_END_TIME] = settings.nightEndTime
        prefs[Keys.NIGHT_NOTIFICATION_VOLUME] = settings.nightNotificationVolume
        prefs[Keys.LOG_BACKGROUND_COLOR] = settings.logBackgroundColor.name
        prefs[Keys.NOTIFICATION_SOUND_DELAY_SECONDS] = settings.notificationSoundDelaySeconds
        prefs[Keys.PERSISTENT_WAKELOCK_ENABLED] = settings.persistentWakeLockEnabled
        prefs[Keys.SHOW_INJECTION_SITES] = settings.showInjectionSites
        prefs[Keys.WIDGET_PRIMARY_THEME] = settings.widgetPrimaryTheme.name
        prefs[Keys.WIDGET_BG_COLOR] = settings.widgetBgColor.name
        prefs[Keys.WIDGET_GLUCOSE_COLOR] = settings.widgetGlucoseColor
        prefs[Keys.COLOR_PICKER_STYLE] = settings.colorPickerStyle
        prefs[Keys.HIDE_STATUS_HEADER] = settings.hideStatusHeader
        prefs[Keys.HIDE_CLEAR_ALERTS_BUTTON] = settings.hideClearAlertsButton
        prefs[Keys.MUTE_PHONE_WHEN_WATCH_CONNECTED] = settings.mutePhoneWhenWatchConnected
        prefs[Keys.IS_SYNC_ENABLED] = settings.isSyncEnabled
        prefs[Keys.SHOW_WRIST_STATUS_IN_NOTIFICATION] = settings.showWristStatusInNotification
        prefs[Keys.WATCH_WRIST_NOTIFY_MODE] = settings.watchWristNotifyMode
        prefs[Keys.DOSE_BREAKFAST] = settings.doseBreakfast
        prefs[Keys.DOSE_LUNCH] = settings.doseLunch
        prefs[Keys.DOSE_DINNER] = settings.doseDinner
        prefs[Keys.DOSE_NIGHT] = settings.doseNight
        prefs[Keys.WATCH_NOTIFY_OUT_OF_RANGE] = settings.watchNotifyOutOfRange
        prefs[Keys.NIGHT_PHONE_NOTIFICATIONS_ENABLED] = settings.nightPhoneNotificationsEnabled
        prefs[Keys.DATA_SOURCE] = settings.dataSource.name
        prefs[Keys.XDRIP_STALE_DATA_MINUTES] = settings.xdripStaleDataMinutes.coerceIn(1, 60)
        prefs[Keys.SHOW_SOURCE_ON_STATUS] = settings.showSourceOnStatus
        prefs[Keys.SHOW_SOURCE_IN_NOTIFICATION] = settings.showSourceInNotification
        prefs[Keys.LOW_SOUND_REPEAT_MODE] = repeatMode(settings.lowSoundRepeatMode)
        prefs[Keys.LOW_SOUND_REPEAT_COUNT] = repeatCount(settings.lowSoundRepeatCount)
        prefs[Keys.LOW_SOUND_REPEAT_SECONDS] = repeatSeconds(settings.lowSoundRepeatSeconds)
        prefs[Keys.HIGH_SOUND_REPEAT_MODE] = repeatMode(settings.highSoundRepeatMode)
        prefs[Keys.HIGH_SOUND_REPEAT_COUNT] = repeatCount(settings.highSoundRepeatCount)
        prefs[Keys.HIGH_SOUND_REPEAT_SECONDS] = repeatSeconds(settings.highSoundRepeatSeconds)
        prefs[Keys.DISCONNECT_SOUND_REPEAT_MODE] = repeatMode(settings.disconnectSoundRepeatMode)
        prefs[Keys.DISCONNECT_SOUND_REPEAT_COUNT] = repeatCount(settings.disconnectSoundRepeatCount)
        prefs[Keys.DISCONNECT_SOUND_REPEAT_SECONDS] = repeatSeconds(settings.disconnectSoundRepeatSeconds)
        prefs[Keys.ACCENT_THEME] = settings.accentTheme.name
        prefs[Keys.HISTORY_TAB_ENABLED] = settings.historyTabEnabled
        prefs[Keys.HISTORY_RETENTION_DAYS] = allowed(settings.historyRetentionDays, UserSettings.HISTORY_RETENTION_DAYS, 365)
        prefs[Keys.BOLUS_SUGGESTION_STEP] = allowed(settings.bolusSuggestionStep, UserSettings.BOLUS_SUGGESTION_STEPS, 0.5f)
        prefs[Keys.NOTIFICATION_SHOW_DELTA] = settings.notificationShowDelta
        prefs[Keys.NOTIFICATION_CHART_ENABLED] = settings.notificationChartEnabled
        prefs[Keys.NOTIFICATION_CHART_HOURS] = allowed(settings.notificationChartHours, UserSettings.NOTIFICATION_CHART_HOURS, 3)
        prefs[Keys.NOTIFICATION_CHART_ALWAYS_VISIBLE] = settings.notificationChartAlwaysVisible
        prefs[Keys.CHART_INJECTION_LINES] = settings.chartInjectionLines.name
        prefs[Keys.CHART_INJECTION_TIME_ALWAYS] = settings.chartInjectionTimeAlways
        prefs[Keys.CHART_SCRUB_ENABLED] = settings.chartScrubEnabled
        prefs[Keys.CHART_GRID_BASE] = settings.chartGridBaseMgDl.coerceIn(UserSettings.CHART_GRID_BASE_RANGE)
        prefs[Keys.CHART_GRID_STEP] = settings.chartGridStepMgDl.coerceIn(UserSettings.CHART_GRID_STEP_RANGE)
        prefs[Keys.MULTIPLIER_WHEEL] = settings.multiplierWheel
        prefs[Keys.HOME_CHART_RANGE] = allowed(settings.homeChartRange, UserSettings.HOME_CHART_RANGES, 12)
        prefs[Keys.INSULIN_WHEEL] = settings.insulinWheel
        prefs[Keys.MEAL_CYCLE_INCLUDES_NIGHT] = settings.mealCycleIncludesNight
        prefs[Keys.XDRIP_SENSOR_START] = settings.xdripSensorStartMillis.coerceAtLeast(0L)
        prefs[Keys.XDRIP_SENSOR_END] = settings.xdripSensorEndMillis.coerceAtLeast(0L)
        prefs[Keys.XDRIP_SENSOR_LIFETIME_HOURS] = settings.xdripSensorLifetimeHours.coerceIn(1, SensorLife.MAX_LIFETIME_HOURS)
        prefs[Keys.URGENT_LOW_ENABLED] = settings.urgentLowEnabled
        prefs[Keys.URGENT_LOW_MG_DL] = settings.urgentLowMgDl.coerceIn(UserSettings.URGENT_LOW_RANGE)
        prefs[Keys.URGENT_LOW_REPEAT_MINUTES] = settings.urgentLowRepeatMinutes.coerceIn(UserSettings.URGENT_LOW_REPEAT_RANGE)
        prefs[Keys.PREDICT_LOW_ENABLED] = settings.predictLowEnabled
        prefs[Keys.BASAL_REMINDER_ENABLED] = settings.basalReminderEnabled
        prefs[Keys.BASAL_REMINDER_TIME] = settings.basalReminderTime
        prefs[Keys.SENSOR_END_REMINDER_ENABLED] = settings.sensorEndReminderEnabled
        prefs[Keys.CHART_TARGET_LOW] = settings.chartTargetLowMgDl.coerceIn(UserSettings.CHART_TARGET_LOW_RANGE)
        prefs[Keys.CHART_TARGET_HIGH] = settings.chartTargetHighMgDl.coerceIn(UserSettings.CHART_TARGET_HIGH_RANGE)
        prefs[Keys.DAY_SUMMARY_ON_HOME] = settings.daySummaryOnHome
        prefs[Keys.DAY_SUMMARY_ON_STATUS] = settings.daySummaryOnStatus
        prefs[Keys.PATIENT_NAME] = settings.patientName.take(UserSettings.PATIENT_NAME_MAX_LENGTH)
        prefs[Keys.PATIENT_BIRTH_DATE] = settings.patientBirthDate.takeIf(PatientProfile::isValidBirthDate) ?: ""
    }
}
