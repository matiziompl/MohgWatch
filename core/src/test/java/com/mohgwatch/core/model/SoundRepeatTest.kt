package com.mohgwatch.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

class SoundRepeatTest {
    @Test fun `each alarm keeps its own repetition and defaults to one play`() {
        val defaults = UserSettings()
        AlarmSoundType.entries.forEach { assertEquals(SoundRepeat(), defaults.soundRepeat(it)) }
        val low = SoundRepeat(SoundRepeat.DURATION, count = 2, seconds = 90)
        val updated = defaults.withSoundRepeat(AlarmSoundType.LOW, low)
        assertEquals(low, updated.soundRepeat(AlarmSoundType.LOW))
        assertEquals(SoundRepeat(), updated.soundRepeat(AlarmSoundType.HIGH))
        assertEquals(SoundRepeat(), updated.soundRepeat(AlarmSoundType.DISCONNECT))
    }

    @Test fun `limits are clamped and capped at 180 s`() {
        assertEquals(1, SoundRepeat().maxPlays)
        assertEquals(10, SoundRepeat(count = 50).maxPlays)
        assertEquals(1, SoundRepeat(count = 0).maxPlays)
        assertEquals(180_000L, SoundRepeat().totalLimitMillis)
        assertEquals(15_000L, SoundRepeat(SoundRepeat.DURATION, seconds = 1).totalLimitMillis)
        assertEquals(180_000L, SoundRepeat(SoundRepeat.DURATION, seconds = 999).totalLimitMillis)
        assertEquals(Int.MAX_VALUE, SoundRepeat(SoundRepeat.DURATION).maxPlays)
    }
}
