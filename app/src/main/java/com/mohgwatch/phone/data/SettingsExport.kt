package com.mohgwatch.phone.data

import com.mohgwatch.core.model.AlarmSoundType
import com.mohgwatch.core.model.SoundRepeat
import com.mohgwatch.core.model.SensorLife
import com.mohgwatch.core.model.UserSettings
import com.mohgwatch.core.model.soundRepeat
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.io.File
import java.io.InputStream
import java.io.ByteArrayOutputStream
import java.time.Instant

internal object SettingsExport {
    const val MAX_IMPORT_BYTES = 256 * 1024

    private val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
    private val adapter = moshi.adapter(Map::class.java).indent("  ")
    private val settingsAdapter = moshi.adapter(UserSettings::class.java)
    private val fieldTypes = settingsAdapter.serializeNulls().toJsonValue(UserSettings()) as Map<*, *>

    fun fromJson(json: String): UserSettings {
        require(json.length <= MAX_IMPORT_BYTES && json.toByteArray(Charsets.UTF_8).size <= MAX_IMPORT_BYTES)
        val document = requireNotNull(adapter.fromJson(json))
        require(document["schemaVersion"] == 1.0) { "Unsupported settings schema" }
        val values = document["settings"] as? Map<*, *> ?: error("Missing settings")
        require(values.keys.any { it in fieldTypes }) { "Empty settings" }
        // Moshi accepts numeric strings; imports must preserve the actual JSON field types.
        values.filterKeys { it in fieldTypes }.forEach { (key, value) ->
            val valid = when (fieldTypes[key]) {
                null -> value == null || value is String
                is Boolean -> value is Boolean
                is Int -> value is Number && value.toDouble() == value.toInt().toDouble()
                is Long -> value is Number && value.toDouble() == value.toLong().toDouble()
                is Number -> value is Number && value.toFloat().isFinite()
                else -> value is String
            }
            require(valid) { "Invalid settings field: $key" }
        }
        val settings = requireNotNull(settingsAdapter.fromJsonValue(values))
        with(settings) {
            listOf(lowThreshold, highThreshold, veryHighThreshold).forEach {
                require(it.isFinite() && it > 0f) { "Invalid glucose threshold" }
            }
            require(lowThreshold < highThreshold) { "Inverted glucose thresholds" }
            require(pollIntervalMinutes in listOf(1, 2, 3, 5))
            require(staleDataMinutes in 1..60 && xdripStaleDataMinutes in 1..60)
            require(notificationVolume in 0f..1f && nightNotificationVolume in 0f..1f)
            require(notificationSoundDelaySeconds in 0..30)
            require(alertSnoozeMinutes in 0..30)
            AlarmSoundType.entries.map { soundRepeat(it) }.forEach {
                require(it.mode == SoundRepeat.COUNT || it.mode == SoundRepeat.DURATION) { "Invalid sound repeat mode" }
                require(it.count in SoundRepeat.MIN_COUNT..SoundRepeat.MAX_COUNT && it.seconds in SoundRepeat.MIN_SECONDS..SoundRepeat.MAX_SECONDS)
            }
            require(historyRetentionDays in UserSettings.HISTORY_RETENTION_DAYS) { "Invalid history retention" }
            require(bolusSuggestionStep in UserSettings.BOLUS_SUGGESTION_STEPS) { "Invalid bolus suggestion step" }
            require(notificationChartHours in UserSettings.NOTIFICATION_CHART_HOURS) { "Invalid notification chart window" }
            require(chartGridBaseMgDl in UserSettings.CHART_GRID_BASE_RANGE && chartGridStepMgDl in UserSettings.CHART_GRID_STEP_RANGE) {
                "Invalid chart grid"
            }
            require(homeChartRange in UserSettings.HOME_CHART_RANGES) { "Invalid home chart range" }
            require(xdripSensorStartMillis >= 0L && xdripSensorEndMillis >= 0L && xdripSensorLifetimeHours in 1..SensorLife.MAX_LIFETIME_HOURS) { "Invalid sensor life" }
            require(NIGHT_TIME.matches(nightStartTime) && NIGHT_TIME.matches(nightEndTime) && NIGHT_TIME.matches(basalReminderTime))
            require(urgentLowMgDl in UserSettings.URGENT_LOW_RANGE && urgentLowRepeatMinutes in UserSettings.URGENT_LOW_REPEAT_RANGE) {
                "Invalid urgent low alarm"
            }
            require(chartTargetLowMgDl in UserSettings.CHART_TARGET_LOW_RANGE && chartTargetHighMgDl in UserSettings.CHART_TARGET_HIGH_RANGE) {
                "Invalid chart target range"
            }
        }
        return settings
    }

    /** The source belongs with the credentials; like them, the patient profile is never imported. */
    fun forImport(imported: UserSettings, current: UserSettings): UserSettings = imported.copy(
        dataSource = current.dataSource, patientName = current.patientName, patientBirthDate = current.patientBirthDate)

    fun read(input: InputStream): UserSettings {
        val bytes = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (true) {
            val count = input.read(buffer, 0, minOf(buffer.size, MAX_IMPORT_BYTES - bytes.size() + 1))
            if (count == -1) break
            bytes.write(buffer, 0, count)
            require(bytes.size() <= MAX_IMPORT_BYTES) { "Settings file is too large" }
        }
        return fromJson(bytes.toString(Charsets.UTF_8.name()))
    }

    fun toJson(settings: UserSettings, nowMillis: Long): String =
        adapter.toJson(mapOf("schemaVersion" to 1, "exportedAt" to Instant.ofEpochMilli(nowMillis).toString(), "settings" to settings))

    fun write(directory: File, settings: UserSettings, nowMillis: Long): File {
        directory.mkdirs()
        val file = directory.resolve("mohgwatch-settings-$nowMillis.json")
        file.writeText(toJson(settings, nowMillis), Charsets.UTF_8)
        directory.listFiles()?.filter { it.name.startsWith("mohgwatch-settings-") && it.extension == "json" && it != file }
            ?.sortedByDescending { it.lastModified() }?.drop(2)?.forEach { it.delete() }
        return file
    }
}
