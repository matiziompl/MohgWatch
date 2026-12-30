package com.mohgwatch.phone.service

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationCompat
import com.mohgwatch.core.model.*
import com.mohgwatch.phone.MainActivity
import com.mohgwatch.phone.R
import com.mohgwatch.phone.data.Diagnostics
import com.mohgwatch.phone.data.SettingsStore
import com.mohgwatch.phone.data.WatchState
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Alarm notifications of the phone and their sound; GlucoseSyncService decides when an alarm is raised. */
internal class AlertPlayer(
    private val context: Context,
    private val scope: CoroutineScope,
    private val settingsStore: SettingsStore,
    private val dataLayerSender: DataLayerSender
) {
    companion object {
        private const val TAG = "AlertPlayer"
        private const val WATCH_CONFIRMATION_WAIT_MS = 5_000L
        const val EXTRA_ALERT_ID = "alert_id"

        private fun channelOf(type: AlarmSoundType) = when (type) {
            AlarmSoundType.LOW -> GlucoseSyncService.ALERT_LOW_CHANNEL_ID
            AlarmSoundType.HIGH -> GlucoseSyncService.ALERT_HIGH_CHANNEL_ID
            AlarmSoundType.DISCONNECT -> GlucoseSyncService.ALERT_DISCONNECT_CHANNEL_ID
        }
    }

    private val manager = context.getSystemService(NotificationManager::class.java)
    private val soundMutex = Mutex()
    @Volatile private var soundJob: Job? = null
    @Volatile private var soundAlertId: Int? = null
    @Volatile private var soundType: AlarmSoundType? = null
    private val alertIds = ConcurrentHashMap<AlarmSoundType, Int>()
    private val nextAlertId = AtomicInteger(10_000)

    val isPlaying: Boolean get() = soundJob?.isActive == true

    @Synchronized fun stopSound() {
        soundJob?.cancel()
        soundJob = null
        soundAlertId = null
        soundType = null
    }

    suspend fun stopSoundAndJoin() {
        soundJob?.cancelAndJoin()
    }

    /** Stops the sound only if it still belongs to the dismissed notification. */
    fun mute(alertId: Int) {
        if (alertId == soundAlertId) stopSound()
    }

    fun cancel(type: AlarmSoundType) {
        alertIds.remove(type)?.let(manager::cancel)
        if (soundType == type) stopSound()
    }

    fun cancelGlucose() {
        cancel(AlarmSoundType.LOW)
        cancel(AlarmSoundType.HIGH)
    }

    fun clearAll() {
        manager.cancelAll()
        stopSound()
        alertIds.clear()
    }

    private fun notification(channelId: String, alertId: Int, title: String, content: String): android.app.Notification {
        val pendingIntent = PendingIntent.getActivity(context, alertId, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val muteIntent = Intent(context, GlucoseSyncService::class.java).setAction(GlucoseSyncService.ACTION_MUTE_ALERT)
            .putExtra(EXTRA_ALERT_ID, alertId)
        val mutePendingIntent = PendingIntent.getService(context, alertId, muteIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(context, channelId)
            .setContentTitle(title)
            .setContentText(content)
            .setSmallIcon(R.drawable.ic_glucose)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setSilent(true)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Pomiń (Wycisz)", mutePendingIntent)
            .setDeleteIntent(mutePendingIntent)
            .build()
    }

    /** Changes the text of a visible alarm; its sound and buttons stay as they are. */
    fun updateText(type: AlarmSoundType, title: String, content: String) {
        val alertId = alertIds[type] ?: return
        if (manager.activeNotifications.any { it.id == alertId }) manager.notify(alertId, notification(channelOf(type), alertId, title, content))
    }

    /** [forceMode] ("day" or "night") plays a sound test: at once, at that volume and without the muting rules. */
    @Synchronized fun show(
        type: AlarmSoundType, title: String, content: String, forceMode: String? = null,
        measurementTimestamp: Long? = null, test: Boolean = false
    ) {
        if (!scope.isActive) return
        val channelId = channelOf(type)
        cancel(type)
        stopSound()
        val alertId = nextAlertId.incrementAndGet()
        alertIds[type] = alertId
        manager.notify(alertId, notification(channelId, alertId, if (forceMode != null || test) "$title (Test)" else title, content))
        val pm = context.getSystemService(android.os.PowerManager::class.java)
        val wakeLock = pm.newWakeLock(android.os.PowerManager.PARTIAL_WAKE_LOCK, "MohgWatch::AlertWakeLock")
        wakeLock.setReferenceCounted(false)
        // Sound delay (max 30 s) + repetition cap + margin; released as soon as playback ends.
        val alertWakeMillis = 30_000L + SoundRepeat.MAX_TOTAL_MILLIS + 30_000L
        wakeLock.acquire(alertWakeMillis)
        Diagnostics.record(context, "WAKELOCK_ACQUIRED", "type=alert timeoutMs=$alertWakeMillis held=${wakeLock.isHeld}")
        soundAlertId = alertId
        soundType = type
        val job = scope.launch(Dispatchers.Main.immediate, start = CoroutineStart.LAZY) {
            try {
                // Serialize cleanup and playback so cancelling an old alert cannot restore
                // its volume while a new alert is already playing.
                soundMutex.withLock {
                    val initial = settingsStore.getSettings()
                    if (forceMode == null) delay(initial.notificationSoundDelaySeconds.coerceIn(0, 30) * 1000L)
                    val expected = when (type) {
                        AlarmSoundType.LOW -> GlucoseRange.LOW
                        AlarmSoundType.HIGH -> GlucoseRange.HIGH
                        AlarmSoundType.DISCONNECT -> null
                    }
                    // Checked before the first play and again before every repetition.
                    suspend fun allowed(settings: UserSettings, awaitWatch: Boolean = false): Boolean {
                        if (forceMode != null) return true
                        val connected = withTimeoutOrNull(2_000L) { dataLayerSender.isWatchConnected() } ?: false
                        val expectedAck = measurementTimestamp?.let { WatchAlertAck(expected?.name ?: WatchAlertAck.MISSING_DATA, it) }
                        if (awaitWatch && PhoneGlucoseAlertPolicy.shouldMute(settings, expected, connected,
                                WatchState.wristStatus.value == WristStatus.ON_WRIST, WatchState.lastUpdateTimestamp.value, System.currentTimeMillis())) {
                            withTimeoutOrNull(WATCH_CONFIRMATION_WAIT_MS) { WatchState.alertAck.first { it != null && it == expectedAck } }
                        }
                        val confirmed = expectedAck != null && WatchState.alertAck.value == expectedAck
                        val current = if (test) GlucoseSyncState.testReading.value else GlucoseSyncState.latestReading.value
                        val now = System.currentTimeMillis()
                        val urgent = type == AlarmSoundType.LOW && current != null && settings.isUrgentLow(current.value)
                        if (expected != null && !urgent && AlertSnooze.isActive(context, now)) {
                            Diagnostics.record(context, "PHONE_ALERT_SOUND_SKIPPED", "channel=$channelId snoozed=true")
                            return false
                        }
                        if (!PhoneGlucoseAlertPolicy.shouldPlaySound(settings, current, expected, connected,
                                WatchState.wristStatus.value == WristStatus.ON_WRIST, WatchState.lastUpdateTimestamp.value, now, confirmedByWatch = confirmed)) {
                            Diagnostics.record(context, "PHONE_ALERT_SOUND_SKIPPED", "channel=$channelId watchConfirmed=$confirmed")
                            return false
                        }
                        return true
                    }
                    fun volumeFor(settings: UserSettings) = when (forceMode) {
                        "day" -> settings.notificationVolume
                        "night" -> settings.nightNotificationVolume
                        else -> if (settings.isNightTime()) settings.nightNotificationVolume else settings.notificationVolume
                    }.coerceIn(0f, 1f)
                    val settings = settingsStore.getSettings()
                    if (!allowed(settings, awaitWatch = true)) return@withLock
                    if (volumeFor(settings) <= 0f) return@withLock
                    val repeat = settings.soundRepeat(type)
                    val audio = context.getSystemService(android.media.AudioManager::class.java)
                    val originalVolume = audio.getStreamVolume(android.media.AudioManager.STREAM_ALARM)
                    val player = android.media.MediaPlayer()
                    try {
                        AlarmSoundLoop.open(
                            chosen = when (type) {
                                AlarmSoundType.LOW -> settings.lowGlucoseSoundUri
                                AlarmSoundType.HIGH -> settings.highGlucoseSoundUri
                                AlarmSoundType.DISCONNECT -> settings.disconnectSoundUri
                            }?.let { android.net.Uri.parse(it) },
                            default = android.media.RingtoneManager.getDefaultUri(android.media.RingtoneManager.TYPE_ALARM),
                            onFailure = { error ->
                                Log.w(TAG, "Nie można otworzyć wybranego dźwięku alarmu; używam domyślnego", error)
                                Diagnostics.record(context, "PHONE_ALERT_SOUND_FALLBACK",
                                    "channel=$channelId ${Diagnostics.error(error)}")
                            }
                        ) { uri ->
                            // Also clears the error state left by a sound that could not be opened.
                            player.reset()
                            player.setAudioAttributes(android.media.AudioAttributes.Builder()
                                .setUsage(android.media.AudioAttributes.USAGE_ALARM)
                                .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                            player.setDataSource(context, uri)
                            suspendCancellableCoroutine<Unit> { continuation ->
                                player.setOnErrorListener { _, what, extra ->
                                    if (continuation.isActive) continuation.resumeWithException(java.io.IOException("Błąd przygotowania alarmu: $what/$extra"))
                                    true
                                }
                                player.setOnPreparedListener { if (continuation.isActive) continuation.resume(Unit) }
                                player.prepareAsync()
                            }
                        }
                        audio.setStreamVolume(android.media.AudioManager.STREAM_ALARM,
                            audio.getStreamMaxVolume(android.media.AudioManager.STREAM_ALARM), 0)
                        var volume = volumeFor(settings)
                        val plays = AlarmSoundLoop.play(
                            repeat = repeat,
                            now = SystemClock::elapsedRealtime,
                            canContinue = {
                                val current = settingsStore.getSettings()
                                volume = volumeFor(current)
                                volume > 0f && allowed(current)
                            }
                        ) { limitMillis ->
                            val completed = withTimeoutOrNull(limitMillis) {
                                suspendCancellableCoroutine<Boolean> { continuation ->
                                    player.setOnCompletionListener { if (continuation.isActive) continuation.resume(true) }
                                    player.setOnErrorListener { _, what, extra ->
                                        Log.e(TAG, "Błąd odtwarzania alarmu: $what/$extra")
                                        if (continuation.isActive) continuation.resume(false)
                                        true
                                    }
                                    player.setVolume(volume, volume)
                                    player.seekTo(0)
                                    player.start()
                                }
                            }
                            // A timeout cuts the play short; pausing lets the next repetition restart cleanly.
                            if (completed == null) runCatching { player.pause() }
                            completed != false
                        }
                        Diagnostics.record(context, "PHONE_ALERT_SOUND_PLAYED",
                            "channel=$channelId mode=${repeat.mode} plays=$plays limitMs=${repeat.totalLimitMillis}")
                    } finally {
                        runCatching { player.setOnCompletionListener(null) }
                        runCatching { player.setOnPreparedListener(null) }
                        runCatching { player.setOnErrorListener(null) }
                        runCatching { player.release() }
                        runCatching { audio.setStreamVolume(android.media.AudioManager.STREAM_ALARM, originalVolume, 0) }
                    }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Log.e(TAG, "Nie udało się odtworzyć dźwięku alarmu", error)
                Diagnostics.record(context, "PHONE_ALERT_SOUND_FAILED", "channel=$channelId ${Diagnostics.error(error)}")
            } finally {
                val held = wakeLock.isHeld
                if (held) wakeLock.release()
                Diagnostics.record(context, "WAKELOCK_RELEASED", "type=alert wasHeld=$held held=${wakeLock.isHeld}")
            }
        }
        soundJob = job
        job.invokeOnCompletion {
            if (wakeLock.isHeld) runCatching { wakeLock.release() }
        }
        job.start()
    }
}
