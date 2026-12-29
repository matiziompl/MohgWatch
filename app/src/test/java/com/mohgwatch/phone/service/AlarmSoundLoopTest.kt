package com.mohgwatch.phone.service

import com.mohgwatch.core.model.SoundRepeat
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.*
import org.junit.Test

class AlarmSoundLoopTest {
    /** A file of [fileMillis]; returns how long each play actually lasted. */
    private fun TestScope.player(fileMillis: Long, durations: MutableList<Long>): suspend (Long) -> Boolean = { limit ->
        val start = testScheduler.currentTime
        withTimeoutOrNull(limit) { delay(fileMillis) }
        durations += testScheduler.currentTime - start
        true
    }

    private suspend fun TestScope.run(repeat: SoundRepeat, fileMillis: Long, canContinue: suspend () -> Boolean = { true }): Pair<Int, List<Long>> {
        val durations = mutableListOf<Long>()
        val plays = AlarmSoundLoop.play(repeat, { testScheduler.currentTime }, canContinue, player(fileMillis, durations))
        return plays to durations
    }

    @Test fun `default plays the file once like before`() = runTest {
        val (plays, durations) = run(SoundRepeat(), 8_000L)
        assertEquals(1, plays)
        assertEquals(listOf(8_000L), durations)
    }

    @Test fun `count mode plays the whole file the chosen number of times`() = runTest {
        val (plays, durations) = run(SoundRepeat(SoundRepeat.COUNT, count = 3), 8_000L)
        assertEquals(3, plays)
        assertEquals(listOf(8_000L, 8_000L, 8_000L), durations)
    }

    @Test fun `duration mode loops until time runs out and cuts the last play`() = runTest {
        val (plays, durations) = run(SoundRepeat(SoundRepeat.DURATION, seconds = 30), 12_000L)
        assertEquals(3, plays)
        assertEquals(listOf(12_000L, 12_000L, 6_000L), durations)
        assertEquals(30_000L, testScheduler.currentTime)
    }

    @Test fun `hard cap of 180 s applies to both modes`() = runTest {
        val (_, countDurations) = run(SoundRepeat(SoundRepeat.COUNT, count = 10), 50_000L)
        assertEquals(180_000L, countDurations.sum())
        val start = testScheduler.currentTime
        run(SoundRepeat(SoundRepeat.DURATION, seconds = 999), 10_000L)
        assertEquals(180_000L, testScheduler.currentTime - start)
    }

    @Test fun `a single play keeps the previous 60 s limit`() = runTest {
        val (plays, durations) = run(SoundRepeat(), 300_000L)
        assertEquals(1, plays)
        assertEquals(listOf(60_000L), durations)
    }

    @Test fun `muting conditions are rechecked before each repetition`() = runTest {
        var checks = 0
        val (plays, _) = run(SoundRepeat(SoundRepeat.COUNT, count = 5), 5_000L) { ++checks < 2 }
        assertEquals(2, plays)
        assertEquals(2, checks)
    }

    @Test fun `stopping the alarm cancels the loop immediately`() = runTest {
        val durations = mutableListOf<Long>()
        var plays = 0
        val job = launch {
            plays = AlarmSoundLoop.play(SoundRepeat(SoundRepeat.DURATION, seconds = 180), { testScheduler.currentTime }, { true }) { limit ->
                plays++
                player(10_000L, durations)(limit)
            }
        }
        advanceTimeBy(25_000L)
        job.cancel()
        job.join()
        assertEquals(25_000L, testScheduler.currentTime)
        assertEquals(3, plays)
        advanceTimeBy(60_000L)
        assertEquals(3, plays)
    }

    @Test fun `playback error or an empty file ends the loop`() = runTest {
        assertEquals(1, AlarmSoundLoop.play(SoundRepeat(SoundRepeat.COUNT, count = 5), { testScheduler.currentTime }, { true }) { false })
        val (plays, _) = run(SoundRepeat(SoundRepeat.DURATION, seconds = 60), 0L)
        assertEquals(1, plays)
    }

    @Test fun `sound that cannot be opened is replaced by the default alarm`() = runTest {
        val opened = mutableListOf<String>()
        val failures = mutableListOf<Exception>()
        AlarmSoundLoop.open("deleted", "default", { failures += it }) {
            opened += it
            if (it == "deleted") throw java.io.FileNotFoundException()
        }
        assertEquals(listOf("deleted", "default"), opened)
        assertEquals(1, failures.size)
    }

    @Test fun `sound that never finishes opening is replaced by the default alarm`() = runTest {
        val opened = mutableListOf<String>()
        val failures = mutableListOf<Exception>()
        AlarmSoundLoop.open("hanging", "default", { failures += it }) {
            opened += it
            if (it == "hanging") delay(60 * 60_000L)
        }
        assertEquals(listOf("hanging", "default"), opened)
        assertEquals(1, failures.size)
        assertTrue(testScheduler.currentTime <= 10_000L)
    }

    @Test fun `working sound is opened once and stopping the alarm never starts the default`() = runTest {
        val opened = mutableListOf<String>()
        AlarmSoundLoop.open("chosen", "default", { fail() }) { opened += it }
        AlarmSoundLoop.open(null, "default", { fail() }) { opened += it }
        val job = launch { AlarmSoundLoop.open("stopped", "default", { fail() }) { opened += it; delay(2_000L) } }
        advanceTimeBy(1_000L)
        job.cancel()
        job.join()
        assertEquals(listOf("chosen", "default", "stopped"), opened)
    }
}
