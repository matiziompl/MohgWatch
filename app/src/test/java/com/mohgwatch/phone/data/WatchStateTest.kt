package com.mohgwatch.phone.data

import com.mohgwatch.core.model.WristStatus
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class WatchStateTest {
    private val now = 1_000_000_000L

    @Before @After fun clear() {
        WatchState.wristStatus.value = WristStatus.UNKNOWN
        WatchState.lastUpdateTimestamp.value = 0L
    }

    @Test fun `a watch clock slightly ahead still counts as worn now`() {
        assertTrue(WatchState.accept(WristStatus.ON_WRIST, now + 2_000L, now))
        assertEquals(WristStatus.ON_WRIST, WatchState.statusAt(now))
        // The next status, sent a second later, must not look older than the first one.
        assertTrue(WatchState.accept(WristStatus.OFF_WRIST, now + 3_000L, now + 1_000L))
        assertEquals(WristStatus.OFF_WRIST, WatchState.statusAt(now + 1_000L))
    }

    @Test fun `a far future, missing or older time is refused`() {
        assertTrue(WatchState.accept(WristStatus.OFF_WRIST, now, now))
        assertFalse(WatchState.accept(WristStatus.ON_WRIST, now + 31_000L, now))
        assertFalse(WatchState.accept(WristStatus.ON_WRIST, 0L, now))
        assertFalse(WatchState.accept(WristStatus.ON_WRIST, now - 1L, now))
        assertEquals(WristStatus.OFF_WRIST, WatchState.wristStatus.value)
    }
}
