package com.mohgwatch.phone.service

import com.mohgwatch.core.model.SoundRepeat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException

/**
 * Plays an alarm sound repeatedly within [SoundRepeat] limits. Stopping the alarm cancels the
 * calling coroutine, which ends the loop at once; [canContinue] is re-checked before every
 * repetition (snooze, watch on wrist, night rules).
 */
internal object AlarmSoundLoop {
    /** Plays shorter than this mean a broken or empty file; looping it would only spin. */
    private const val MIN_PLAY_MILLIS = 50L
    private const val OPEN_TIMEOUT_MILLIS = 5_000L

    /** Opens the chosen sound, or [default] when nothing was chosen or it cannot be opened. */
    suspend fun <T : Any> open(chosen: T?, default: T, onFailure: (Exception) -> Unit, prepare: suspend (T) -> Unit) {
        if (chosen != null) {
            try {
                withTimeoutOrNull(OPEN_TIMEOUT_MILLIS) { prepare(chosen) } ?: throw IOException("Przekroczono czas otwierania dźwięku")
                return
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                onFailure(error)
            }
        }
        prepare(default)
    }

    /**
     * [playOnce] plays the whole file once, at most for the given limit, and returns false on a
     * playback error. Returns the number of started plays.
     */
    suspend fun play(
        repeat: SoundRepeat,
        now: () -> Long,
        canContinue: suspend () -> Boolean,
        playOnce: suspend (limitMillis: Long) -> Boolean
    ): Int {
        val started = now()
        var plays = 0
        while (plays < repeat.maxPlays) {
            val remaining = repeat.totalLimitMillis - (now() - started)
            if (remaining <= 0L) break
            if (plays > 0 && !canContinue()) break
            val playStarted = now()
            plays++
            if (!playOnce(minOf(remaining, SoundRepeat.MAX_SINGLE_PLAY_MILLIS))) break
            if (now() - playStarted < MIN_PLAY_MILLIS) break
        }
        return plays
    }
}
