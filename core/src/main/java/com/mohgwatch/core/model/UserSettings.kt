package com.mohgwatch.core.model

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi

enum class AppTheme(val label: String) {
    DEFAULT("Domyślny"),
    TEAL("Morski (Teal)"),
    BLUE("Niebieski"),
    RED("Czerwony"),
    GREEN("Zielony"),
    PURPLE("Fioletowy"),
    ORANGE("Pomarańczowy"),
    PINK("Różowy"),
    AMBER("Bursztynowy"),
    CYAN("Cyjanowy"),
    MONOCHROME("Monochromatyczny"),
    GRAY("Szary"),
    LIGHT_GRAY("Jasno Szary"),
    BLACK("Czarny"),
    MATCH_BACKGROUND("Uzależnij od koloru tła"),
    MATCH_GLUCOSE("Taki sam jak kolor glukozy")
}

enum class ThemeMode(val label: String) {
    SYSTEM("Systemowy"),
    LIGHT("Jasny"),
    DARK("Ciemny")
}

enum class LogBgColor(val label: String) {
    DEFAULT("Domyślny"),
    WHITE("Biały"),
    GRAY("Szary"),
    ORANGE("Pomarańczowy"),
    LIGHT_BLUE("Jasno-niebieski"),
    MONOCHROME("Monochromatyczny"),
    PURPLE("Fioletowy"),
    DARK_GREEN("Ciemno-zielony"),
    CRIMSON("Crimson"),
    VAPOR("Vapor"),
    TIDE("Tide"),
    PULSE("Pulse"),
    ACID("Acid")
}

enum class WidgetBgColor(val label: String) {
    SYSTEM("Systemowy"),
    LIGHT("Jasny"),
    DARK("Ciemny"),
    LIGHT_GRAY("Jasny szary"),
    GRAY("Szary"),
    DARK_GRAY("Ciemny szary"),
    ORANGE("Pomarańczowy"),
    LIGHT_BLUE("Jasno-niebieski"),
    MONOCHROME("Monochromatyczny"),
    PURPLE("Fioletowy"),
    DARK_GREEN("Ciemno-zielony"),
    CRIMSON("Crimson"),
    VAPOR("Vapor"),
    TIDE("Tide"),
    PULSE("Pulse"),
    ACID("Acid")
}

enum class ChartOverlayMode { NEVER, ON_HOLD, ALWAYS }

private val settingsJsonAdapter by lazy { Moshi.Builder().build().adapter(UserSettings::class.java) }

/**
 * Ustawienia użytkownika synchronizowane między telefonem a zegarkiem.
 */
@JsonClass(generateAdapter = true)
data class UserSettings(
    val unit: GlucoseUnit = GlucoseUnit.MG_DL,
    val lowThreshold: Float = 70f,
    val highThreshold: Float = 180f,
    val veryHighThreshold: Float = 250f,
    val pollIntervalMinutes: Int = 5,
    val showDemoButton: Boolean = true,
    val appTheme: AppTheme = AppTheme.DEFAULT,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val notifyDisconnect: Boolean = true,
    val notifyOutOfRange: Boolean = true,
    val disconnectSoundUri: String? = null,
    val lowGlucoseSoundUri: String? = null,
    val highGlucoseSoundUri: String? = null,
    val notificationVolume: Float = 1.0f,
    val nightModeEnabled: Boolean = true,
    val nightStartTime: String = "22:00",
    val nightEndTime: String = "07:00",
    val nightNotificationVolume: Float = 1.0f,
    val logBackgroundColor: LogBgColor = LogBgColor.WHITE,
    val notificationSoundDelaySeconds: Int = 5,
    val notifyStaleDataWatch: Boolean = true,
    val persistentWakeLockEnabled: Boolean = false,
    val showInjectionSites: Boolean = false,
    val widgetPrimaryTheme: AppTheme = AppTheme.DEFAULT,
    val widgetBgColor: WidgetBgColor = WidgetBgColor.SYSTEM,
    val widgetGlucoseColor: String = "by_range",
    val colorPickerStyle: String = "list",
    val hideStatusHeader: Boolean = false,
    val hideClearAlertsButton: Boolean = false,
    val mutePhoneWhenWatchConnected: Boolean = true,
    val isSyncEnabled: Boolean = true,
    val showWristStatusInNotification: Boolean = true,
    val watchWristNotifyMode: String = "both", // "both", "off_only"
    val doseBreakfast: String = "",
    val doseLunch: String = "",
    val doseDinner: String = "",
    val doseNight: String = "",
    val watchNotifyOutOfRange: Boolean = false,
    val nightPhoneNotificationsEnabled: Boolean = false,
    val alertLowHapticEnabled: Boolean = true,
    val alertHighHapticEnabled: Boolean = true,
    val trendStableEnabled: Boolean = false,
    val trendRisingPattern: TrendVibrationPattern = TrendVibrationPattern.STRONG,
    val trendFallingPattern: TrendVibrationPattern = TrendVibrationPattern.STRONG,
    val trendStablePattern: TrendVibrationPattern = TrendVibrationPattern.STRONG,
    val staleDataMinutes: Int = 10,
    /** Length of the Status-screen snooze for low/high alarms; 0 hides the button. */
    val alertSnoozeMinutes: Int = 15,
    val dataSource: DataSource = DataSource.LIBRE_LINK_UP,
    /** xDrip+ gets a G7 reading every 5 min, so one missed reading must not raise the missing-data alarm. */
    val xdripStaleDataMinutes: Int = 15,
    val showSourceOnStatus: Boolean = true,
    val showSourceInNotification: Boolean = true,
    val lowSoundRepeatMode: String = SoundRepeat.COUNT,
    val lowSoundRepeatCount: Int = 1,
    val lowSoundRepeatSeconds: Int = 60,
    val highSoundRepeatMode: String = SoundRepeat.COUNT,
    val highSoundRepeatCount: Int = 1,
    val highSoundRepeatSeconds: Int = 60,
    val disconnectSoundRepeatMode: String = SoundRepeat.COUNT,
    val disconnectSoundRepeatCount: Int = 1,
    val disconnectSoundRepeatSeconds: Int = 60,
    /** Third theme colour for secondary/tertiary roles; by default derived from the background. */
    val accentTheme: AppTheme = AppTheme.MATCH_BACKGROUND,
    val historyTabEnabled: Boolean = true,
    /** Local glucose history (Room) retention; injections are never pruned automatically. */
    val historyRetentionDays: Int = 365,
    /** Rounding step of the carbs-based bolus hint, in insulin units. */
    val bolusSuggestionStep: Float = 0.5f,
    val notificationShowDelta: Boolean = true,
    val notificationChartEnabled: Boolean = false,
    val notificationChartHours: Int = 3,
    /** Small chart also in the collapsed notification; Android cannot be forced to keep it expanded. */
    val notificationChartAlwaysVisible: Boolean = false,
    /** Vertical lines at injection times on the Home chart. */
    val chartInjectionLines: ChartOverlayMode = ChartOverlayMode.ON_HOLD,
    /** Injection time above its dose label: always, or only while the chart is held. */
    val chartInjectionTimeAlways: Boolean = false,
    /** Holding and dragging on the Home chart shows the reading under the finger. */
    val chartScrubEnabled: Boolean = true,
    /** Horizontal grid lines at base, base + step, …; in mg/dL. */
    val chartGridBaseMgDl: Int = 100,
    val chartGridStepMgDl: Int = 50,
    /** Injection form: the multiplier is picked on a scroll wheel instead of typed. */
    val multiplierWheel: Boolean = true,
    /** Range the Home chart opens with: 6, 12 or 24 h back, or 0 for the whole calendar day. */
    val homeChartRange: Int = 12,
    /** Injection form: insulin units are picked on a scroll wheel (pen step) instead of typed. */
    val insulinWheel: Boolean = true,
    /** The automatic injection cycle continues dinner → night → breakfast. */
    val mealCycleIncludesNight: Boolean = false,
    /** xDrip+ only: manually entered sensor start; 0 = not set. */
    val xdripSensorStartMillis: Long = 0L,
    /** xDrip+ only: sensor lifetime, 10 days (Dexcom G7) by default. */
    val xdripSensorLifetimeHours: Int = 240,
    /** xDrip+ only: manually entered end of the current sensor; 0 = start plus lifetime. */
    val xdripSensorEndMillis: Long = 0L,
    /** A second, repeated alarm far below the low threshold; it also breaks the snooze. */
    val urgentLowEnabled: Boolean = true,
    val urgentLowMgDl: Int = 54,
    val urgentLowRepeatMinutes: Int = 5,
    /** One extra notification when the current trend reaches the low threshold within 20 minutes. */
    val predictLowEnabled: Boolean = true,
    val basalReminderEnabled: Boolean = true,
    val basalReminderTime: String = "23:00",
    /** xDrip+ only: a day and two hours before the sensor ends. */
    val sensorEndReminderEnabled: Boolean = true,
    /** Green area of the Home chart and the bounds of the day summary; independent of the alarm thresholds. */
    val chartTargetLowMgDl: Int = 70,
    val chartTargetHighMgDl: Int = 180,
    val daySummaryOnHome: Boolean = true,
    val daySummaryOnStatus: Boolean = true,
    /** Profile: shown only in the PDF report header; never sent to the watch or written to a settings export. */
    @Json(ignore = true) val patientName: String = "",
    /** Profile: ISO date (yyyy-MM-dd) or empty. */
    @Json(ignore = true) val patientBirthDate: String = ""
) {
    val activeStaleDataMinutes: Int
        get() = (if (dataSource == DataSource.XDRIP) xdripStaleDataMinutes else staleDataMinutes).coerceIn(1, 60)
    val staleAfterMillis: Long get() = activeStaleDataMinutes * 60_000L
    /** xDrip+ pushes readings; its cycle only checks freshness and history, so it has a fixed cadence. */
    val activePollIntervalMinutes: Int
        get() = if (dataSource == DataSource.XDRIP) XDRIP_CHECK_MINUTES else pollIntervalMinutes.coerceIn(1, 5)

    /** Never above the low threshold, so an urgent value is always a low one too. */
    fun isUrgentLow(valueMgDl: Float): Boolean =
        notifyOutOfRange && urgentLowEnabled && valueMgDl < minOf(urgentLowMgDl.toFloat(), lowThreshold)

    /** JSON for the watch; without the patient fields. */
    fun toJson(): String = settingsJsonAdapter.toJson(this)

    companion object {
        /** Throws for invalid JSON or an enum value unknown to this version; a missing field gets its default. */
        fun fromJson(json: String): UserSettings = requireNotNull(settingsJsonAdapter.fromJson(json))

        const val XDRIP_CHECK_MINUTES = 2
        val HISTORY_RETENTION_DAYS = listOf(90, 365, 730)
        val BOLUS_SUGGESTION_STEPS = listOf(0.1f, 0.5f, 1f)
        val NOTIFICATION_CHART_HOURS = listOf(1, 3, 6)
        val CHART_GRID_BASE_RANGE = 40..400
        val CHART_GRID_STEP_RANGE = 10..200
        /** 0 is "Doba": one calendar day 00:00–24:00. */
        val HOME_CHART_RANGES = listOf(6, 12, 24, 0)
        const val PATIENT_NAME_MAX_LENGTH = 80
        val URGENT_LOW_RANGE = 40..80
        val URGENT_LOW_REPEAT_RANGE = 1..30
        /** The two ranges do not meet, so the lower bound can never pass the upper one. */
        val CHART_TARGET_LOW_RANGE = 50..120
        val CHART_TARGET_HIGH_RANGE = 130..300
    }


    fun isNightTime(currentMinutes: Int? = null): Boolean {
        if (!nightModeEnabled) return false
        val minutes = currentMinutes ?: run {
            val cal = java.util.Calendar.getInstance()
            cal.get(java.util.Calendar.HOUR_OF_DAY) * 60 + cal.get(java.util.Calendar.MINUTE)
        }
        val startParts = nightStartTime.split(":")
        val startMinutes = (startParts.getOrNull(0)?.toIntOrNull() ?: 22) * 60 + (startParts.getOrNull(1)?.toIntOrNull() ?: 0)
        val endParts = nightEndTime.split(":")
        val endMinutes = (endParts.getOrNull(0)?.toIntOrNull() ?: 7) * 60 + (endParts.getOrNull(1)?.toIntOrNull() ?: 0)
        return if (startMinutes > endMinutes) {
            minutes >= startMinutes || minutes < endMinutes
        } else {
            minutes in startMinutes..<endMinutes
        }
    }

    fun shouldMutePhoneAlert(isWatchConnected: Boolean, isWatchWorn: Boolean, currentMinutes: Int? = null): Boolean {
        if (!mutePhoneWhenWatchConnected) return false
        if (!isWatchConnected || !isWatchWorn) return false
        if (isNightTime(currentMinutes) && nightPhoneNotificationsEnabled) {
            return false
        }
        return true
    }
}
