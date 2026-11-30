package com.mohgwatch.core.model

/** Phone alarm sounds; each has its own sound file and repetition. */
enum class AlarmSoundType { LOW, HIGH, DISCONNECT }

/**
 * How often an alarm sound file is played: a number of whole plays, or looping for a duration
 * (the last play may be cut short). The default of one play keeps the pre-v2.0 behaviour.
 */
data class SoundRepeat(val mode: String = COUNT, val count: Int = 1, val seconds: Int = 60) {
    val isDuration: Boolean get() = mode == DURATION
    val maxPlays: Int get() = if (isDuration) Int.MAX_VALUE else count.coerceIn(MIN_COUNT, MAX_COUNT)
    val totalLimitMillis: Long
        get() = if (isDuration) seconds.coerceIn(MIN_SECONDS, MAX_SECONDS) * 1_000L else MAX_TOTAL_MILLIS

    companion object {
        const val COUNT = "count"
        const val DURATION = "duration"
        const val MIN_COUNT = 1
        const val MAX_COUNT = 10
        const val MIN_SECONDS = 15
        const val MAX_SECONDS = 180
        const val SECONDS_STEP = 15
        /** Hard cap for any repetition, in both modes. */
        const val MAX_TOTAL_MILLIS = MAX_SECONDS * 1_000L
        /** A single play keeps the previous 60 s limit. */
        const val MAX_SINGLE_PLAY_MILLIS = 60_000L
    }
}

fun UserSettings.soundRepeat(type: AlarmSoundType): SoundRepeat = when (type) {
    AlarmSoundType.LOW -> SoundRepeat(lowSoundRepeatMode, lowSoundRepeatCount, lowSoundRepeatSeconds)
    AlarmSoundType.HIGH -> SoundRepeat(highSoundRepeatMode, highSoundRepeatCount, highSoundRepeatSeconds)
    AlarmSoundType.DISCONNECT -> SoundRepeat(disconnectSoundRepeatMode, disconnectSoundRepeatCount, disconnectSoundRepeatSeconds)
}

fun UserSettings.withSoundRepeat(type: AlarmSoundType, repeat: SoundRepeat): UserSettings = when (type) {
    AlarmSoundType.LOW -> copy(lowSoundRepeatMode = repeat.mode, lowSoundRepeatCount = repeat.count, lowSoundRepeatSeconds = repeat.seconds)
    AlarmSoundType.HIGH -> copy(highSoundRepeatMode = repeat.mode, highSoundRepeatCount = repeat.count, highSoundRepeatSeconds = repeat.seconds)
    AlarmSoundType.DISCONNECT -> copy(disconnectSoundRepeatMode = repeat.mode, disconnectSoundRepeatCount = repeat.count, disconnectSoundRepeatSeconds = repeat.seconds)
}
