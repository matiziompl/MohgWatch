package com.mohgwatch.phone.service

import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import com.mohgwatch.core.api.LibreLinkUpClient
import com.mohgwatch.core.api.XDrip
import com.mohgwatch.core.api.XDripWebService
import com.mohgwatch.core.api.fetchWithSessionRecovery
import com.mohgwatch.core.model.*
import com.mohgwatch.core.util.GlucoseFormatter
import com.mohgwatch.phone.MainActivity
import com.mohgwatch.phone.R
import com.mohgwatch.phone.data.CredentialStore
import com.mohgwatch.phone.data.SettingsStore
import com.mohgwatch.phone.data.GlucoseHistoryStore
import com.mohgwatch.phone.data.WatchState
import com.mohgwatch.phone.data.Diagnostics
import com.mohgwatch.phone.data.NetworkObservationPolicy
import com.mohgwatch.phone.data.XDripStatusStore
import android.os.SystemClock
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Foreground Service pobierający odczyty z wybranego źródła (LibreLinkUp lub xDrip+)
 * i pushujący dane glukozy na zegarek przez Data Layer API.
 *
 * LibreLinkUp jest odpytywany co 1-5 minut; xDrip+ wysyła odczyty sam, a cykl tylko pilnuje świeżości.
 * Zegarek NIE łączy się z internetem — wszystkie dane przechodzą przez ten serwis.
 */
class GlucoseSyncService : Service() {

    companion object {
        private const val TAG = "GlucoseSyncService"
        const val CHANNEL_ID = "mohgwatch_sync"
        const val ALERT_LOW_CHANNEL_ID = "mohgwatch_alert_low"
        const val ALERT_HIGH_CHANNEL_ID = "mohgwatch_alert_high"
        const val ALERT_DISCONNECT_CHANNEL_ID = "mohgwatch_alert_disconnect"
        const val NOTIFICATION_ID = 1001
        const val ACTION_LOGOUT = "com.mohgwatch.LOGOUT"
        const val ACTION_TEST_ALERT = "com.mohgwatch.TEST_ALERT"
        const val ACTION_FORCE_SYNC = "com.mohgwatch.FORCE_SYNC"
        const val ACTION_ALARM_WAKEUP = "com.mohgwatch.ALARM_WAKEUP"
        const val ACTION_MUTE_ALERT = "com.mohgwatch.MUTE_ALERT"
        const val ACTION_UPDATE_WAKELOCK = "com.mohgwatch.UPDATE_WAKELOCK"

        const val ACTION_CLEAR_NOTIFICATIONS = "com.mohgwatch.CLEAR_NOTIFICATIONS"
        const val ACTION_SNOOZE_ALERTS = "com.mohgwatch.SNOOZE_ALERTS"
        const val ACTION_XDRIP_READING = "com.mohgwatch.XDRIP_READING"
        const val ACTION_STOP_ALERT_SOUND = "com.mohgwatch.STOP_ALERT_SOUND"
        const val XDRIP_ACCOUNT_KEY = "xdrip:local"
        private const val XDRIP_GAP_MS = 7 * 60_000L
        /** Process-wide so the receiver can queue broadcasts before the service instance exists. */
        internal val xdripConfirmer = XDripConfirmer()
        private val controlScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        private val controlMutex = Mutex()

        fun updateWakeLock(context: Context) {
            val intent = Intent(context, GlucoseSyncService::class.java).apply {
                action = ACTION_UPDATE_WAKELOCK
            }
            context.startService(intent)
        }

        fun start(context: Context) {
            val app = context.applicationContext
            controlScope.launch {
                controlMutex.withLock {
                    val store = SettingsStore(app)
                    store.setSyncEnabled(true)
                    SyncScheduler.enable(app)
                    SyncScheduler.schedule(app, store.getSettings().activePollIntervalMinutes * 60_000L)
                    SyncWatchdogWorker.schedule(app)
                    SyncScheduler.resumeService(app)
                }
            }
        }

        fun stop(context: Context) {
            val app = context.applicationContext
            controlScope.launch {
                controlMutex.withLock {
                    SettingsStore(app).setSyncEnabled(false)
                    SyncScheduler.cancel(app)
                    SyncWatchdogWorker.cancel(app)
                    app.stopService(Intent(app, GlucoseSyncService::class.java))
                }
            }
        }

        fun logout(context: Context) {
            context.startForegroundService(Intent(context, GlucoseSyncService::class.java).setAction(ACTION_LOGOUT))
        }

        /** Plays one alarm sound with its repetition settings; [forceMode] is "day" or "night" volume. */
        fun testAlert(context: Context, type: AlarmSoundType, forceMode: String) {
            context.startService(Intent(context, GlucoseSyncService::class.java).setAction(ACTION_TEST_ALERT)
                .putExtra("type", type.name).putExtra("force_mode", forceMode))
        }

        const val ACTION_INJECT_READING = "com.mohgwatch.INJECT_READING"

        /** Shows a made-up value marked as a test; [alarms] also runs the real alarm rules on it. */
        fun injectReading(context: Context, value: Float, trendArrow: TrendArrow = TrendArrow.STABLE, alarms: Boolean = true) {
            val intent = Intent(context, GlucoseSyncService::class.java).apply {
                action = ACTION_INJECT_READING
                putExtra("glucose_value", value)
                putExtra("trend_arrow", trendArrow.apiValue)
                putExtra("alarms", alarms)
            }
            context.startForegroundService(intent)
        }


        /** Silences low/high alarms on the phone and the watch for the given minutes. */
        fun snoozeAlerts(context: Context, minutes: Int) {
            val until = AlertSnoozePolicy.until(System.currentTimeMillis(), minutes)
            AlertSnooze.set(context, until)
            Diagnostics.record(context, "ALERT_SNOOZE", "minutes=$minutes untilMs=$until")
            context.startService(Intent(context, GlucoseSyncService::class.java).setAction(ACTION_SNOOZE_ALERTS))
        }

        fun cancelSnooze(context: Context) {
            AlertSnooze.set(context, 0L)
            Diagnostics.record(context, "ALERT_SNOOZE_CANCELLED")
        }

        /** Stops only the sound playing now; notifications and later alarms are unaffected. */
        fun stopAlertSound(context: Context, origin: String) {
            Diagnostics.record(context, "PHONE_ALERT_SOUND_STOP_REQUEST", "origin=$origin")
            try {
                context.startService(Intent(context, GlucoseSyncService::class.java).setAction(ACTION_STOP_ALERT_SOUND))
            } catch (error: IllegalStateException) {
                // No running service means no alarm sound is playing.
                Diagnostics.record(context, "PHONE_ALERT_SOUND_STOP_SKIPPED", "reason=service_not_running")
            }
        }

        fun clearNotifications(context: Context) {
            context.startService(Intent(context, GlucoseSyncService::class.java).apply { action = ACTION_CLEAR_NOTIFICATIONS })
        }

        fun forceSync(context: Context) {
            start(context)
        }

        /** Fetches now only if sync is already enabled; never turns sync on by itself. */
        fun refreshNow(context: Context) {
            androidx.core.content.ContextCompat.startForegroundService(context,
                Intent(context, GlucoseSyncService::class.java).setAction(ACTION_FORCE_SYNC))
        }
    }

    private val serviceScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    @Volatile private var activeApiStage = "latest"
    private val apiClient = LibreLinkUpClient { event, details ->
        Diagnostics.record(this, event, "stage=$activeApiStage $details", activeCycleId)
    }
    private val xdripWebService = XDripWebService(diagnostic = { event, details -> Diagnostics.record(this, event, details, activeCycleId) })
    private val accountMutex = Mutex()
    private lateinit var dataLayerSender: DataLayerSender
    private lateinit var credentialStore: CredentialStore
    private lateinit var settingsStore: SettingsStore
    private lateinit var logsStore: com.mohgwatch.phone.data.LogsStore
    private lateinit var historyStore: GlucoseHistoryStore
    private lateinit var historyRecorder: com.mohgwatch.phone.data.history.HistoryRecorder

    @Volatile private var activeCycleId: String? = null
    private val readingMutex = Mutex()
    private var syncJob: Job? = null
    private var pollTimerJob: Job? = null
    private var persistentWakeLock: android.os.PowerManager.WakeLock? = null

    // State tracking for alerts
    private var glucoseRange = GlucoseRange.NORMAL
    @Volatile private var isCurrentlyDisconnected = false
    @Volatile private var missingDataAlerted = false
    @Volatile private var failingSince = 0L
    private var missingDataJob: Job? = null
    /** Error or missing-data text shown under the title until a fresh reading arrives. */
    @Volatile private var notificationError: String? = null
    @Volatile private var lastNotification: Notification? = null
    private var phoneAlertContext: String? = null
    private var testEndJob: Job? = null
    private var testUsedAlarms = false
    private var activeAccountId: String? = null
    private var lastGraphFetch = 0L
    @Volatile private var destroyed = false
    @Volatile private var stopping = false
    @Volatile private var watchConnected = false
    private val watchHistory = WatchHistoryTracker()
    @Volatile private var networkBlocked: Boolean? = null
    @Volatile private var blockedNetwork: android.net.Network? = null
    @Volatile private var snoozedHazard: GlucoseRange? = null
    /** Elapsed time of the last urgent-low alarm; null when the next urgent reading must alarm at once. */
    private var urgentAlarmAt: Long? = null
    private var urgentRepeatJob: Job? = null
    private var predictionShownAt: Long? = null
    private lateinit var alerts: AlertPlayer

    @Synchronized private fun updatePersistentWakeLock(enabled: Boolean) {
        if (enabled && GlucoseSyncState.isSyncing.value) {
            if (persistentWakeLock == null) {
                val powerManager = getSystemService(Context.POWER_SERVICE) as android.os.PowerManager
                persistentWakeLock = powerManager.newWakeLock(android.os.PowerManager.PARTIAL_WAKE_LOCK, "MohgWatch::PersistentWakeLock")
                persistentWakeLock?.setReferenceCounted(false)
            }
            persistentWakeLock?.let {
                val wasHeld = it.isHeld
                if (wasHeld) it.release()
                it.acquire(15 * 60_000L)
                Diagnostics.record(this, "WAKELOCK_ACQUIRED", "type=persistent renewed=$wasHeld held=${it.isHeld} timeoutMs=900000", activeCycleId)
            }
        } else {
            persistentWakeLock?.let {
                val held = it.isHeld
                if (held) it.release()
                Diagnostics.record(this, "WAKELOCK_RELEASED", "type=persistent wasHeld=$held held=${it.isHeld}", activeCycleId)
            }
            persistentWakeLock = null
        }
    }

    private var networkCallback: android.net.ConnectivityManager.NetworkCallback? = null
    /** Remembers when internet disappeared so a long overnight loss can be reported the next morning. */
    private fun markOffline() {
        val screenOff = getSystemService(android.os.PowerManager::class.java)?.isInteractive == false
        val started = com.mohgwatch.phone.data.NightReadinessStore.markOffline(this, System.currentTimeMillis(), screenOff)
        if (started && screenOff) serviceScope.launch {
            val settings = settingsStore.getSettings()
            if (settings.nightModeEnabled && !settings.isNightTime()) {
                com.mohgwatch.phone.data.NightReadinessStore.refineOfflineAsleep(this@GlucoseSyncService, false)
            }
        }
    }

    private fun markOnline() = com.mohgwatch.phone.data.NightReadinessStore.markOnline(this, System.currentTimeMillis())
    private val networkObservations = NetworkObservationPolicy()

    override fun onCreate() {
        super.onCreate()
        dataLayerSender = DataLayerSender(this) { activeCycleId }
        Diagnostics.record(this, "SERVICE_CREATE", Diagnostics.snapshot(this))
        registerPowerEvents()
        credentialStore = CredentialStore(this)
        settingsStore = SettingsStore(this)
        logsStore = com.mohgwatch.phone.data.LogsStore(this)
        historyStore = GlucoseHistoryStore(this)
        historyRecorder = com.mohgwatch.phone.data.history.HistoryRecorder(
            com.mohgwatch.phone.data.history.HistoryDatabase.get(this).dao())
        alerts = AlertPlayer(this, serviceScope, settingsStore, dataLayerSender)
        createNotificationChannels()
        registerNetworkCallback()
        observeWristState()
        observeWidgetFreshness()
    }

    private val clock = flow {
        while (currentCoroutineContext().isActive) {
            emit(System.currentTimeMillis())
            delay(30_000L)
        }
    }

    /** Widgets are redrawn with every reading; this also marks the last one as outdated when no new one comes. */
    private fun observeWidgetFreshness() {
        serviceScope.launch {
            combine(GlucoseSyncState.latestReading, clock, settingsStore.settingsFlow) { reading, _, settings ->
                reading?.isFreshAt(System.currentTimeMillis(), settings.staleAfterMillis)
            }.distinctUntilChanged().collect {
                com.mohgwatch.phone.widget.WidgetUpdateHelper.updateAllWidgets(this@GlucoseSyncService)
            }
        }
    }

    private fun observeWristState() {
        serviceScope.launch {
            // Settings changes (e.g. the ongoing-notification page) are shown without waiting for a reading.
            combine(WatchState.wristStatus, WatchState.lastUpdateTimestamp, clock, settingsStore.settingsFlow) { status, timestamp, _, settings ->
                status.at(timestamp, System.currentTimeMillis()) to settings
            }.distinctUntilChanged().collect {
                if (GlucoseSyncState.latestReading.value != null || notificationError != null) refreshNotification()
            }
        }
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        // The chart palette follows the system night mode of the notification shade.
        serviceScope.launch { refreshNotification() }
    }

    private var powerEventsRegistered = false
    private val powerEvents = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            Diagnostics.record(context, "POWER_STATE", "action=${intent.action}; ${Diagnostics.snapshot(context)}", activeCycleId)
        }
    }

    private fun registerPowerEvents() {
        val filter = android.content.IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(android.os.PowerManager.ACTION_DEVICE_IDLE_MODE_CHANGED)
            addAction(android.os.PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
            if (Build.VERSION.SDK_INT >= 33) addAction(android.os.PowerManager.ACTION_LOW_POWER_STANDBY_ENABLED_CHANGED)
        }
        androidx.core.content.ContextCompat.registerReceiver(this, powerEvents, filter,
            androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED)
        powerEventsRegistered = true
    }

    private fun registerNetworkCallback() {
        val cm = getSystemService(android.net.ConnectivityManager::class.java) ?: return
        networkCallback = object : android.net.ConnectivityManager.NetworkCallback() {
            override fun onBlockedStatusChanged(network: android.net.Network, blocked: Boolean) {
                blockedNetwork = network
                networkBlocked = blocked
                Diagnostics.record(this@GlucoseSyncService, if (blocked) "NETWORK_BLOCKED" else "NETWORK_UNBLOCKED",
                    "network=$network blocked=$blocked", activeCycleId)
                val pm = getSystemService(android.os.PowerManager::class.java)
                Log.w(TAG, "Android network blocked=$blocked, idle=${pm.isDeviceIdleMode}, batteryExempt=${pm.isIgnoringBatteryOptimizations(packageName)}")
                if (blocked) markOffline() else markOnline()
                if (blocked) {
                    GlucoseSyncState.lastError.value = "Android zgłosił blokadę sieci aplikacji (przyczyna nieznana)"
                } else if (GlucoseSyncState.isSyncing.value) {
                    doSyncAndScheduleNext("network_unblocked")
                }
            }

            override fun onLost(network: android.net.Network) {
                if (network == blockedNetwork) { networkBlocked = null; blockedNetwork = null }
                markOffline()
                networkObservations.lost(network.toString())
                Diagnostics.record(this@GlucoseSyncService, "NETWORK_LOST", "network=$network", activeCycleId)
            }

            override fun onCapabilitiesChanged(network: android.net.Network, capabilities: android.net.NetworkCapabilities) {
                val transports = listOf(
                    android.net.NetworkCapabilities.TRANSPORT_WIFI to "wifi",
                    android.net.NetworkCapabilities.TRANSPORT_CELLULAR to "cellular",
                    android.net.NetworkCapabilities.TRANSPORT_ETHERNET to "ethernet",
                    android.net.NetworkCapabilities.TRANSPORT_VPN to "vpn",
                    android.net.NetworkCapabilities.TRANSPORT_BLUETOOTH to "bluetooth"
                ).filter { capabilities.hasTransport(it.first) }.joinToString("+") { it.second }.ifEmpty { "other" }
                val observed = "transport=$transports validated=${capabilities.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED)} " +
                    "internet=${capabilities.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)} " +
                    "notRestricted=${capabilities.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_NOT_RESTRICTED)} " +
                    "notMetered=${capabilities.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_NOT_METERED)} " +
                    "notSuspended=${capabilities.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_NOT_SUSPENDED)}"
                if (networkObservations.shouldRecord(network.toString(), observed)) {
                    Diagnostics.record(this@GlucoseSyncService, "NETWORK_CAPABILITIES", "network=$network $observed", activeCycleId)
                }
            }

            override fun onAvailable(network: android.net.Network) {
                networkBlocked = null
                blockedNetwork = network
                markOnline()
                Diagnostics.record(this@GlucoseSyncService, "NETWORK_AVAILABLE", "network=$network", activeCycleId)
                serviceScope.launch {
                    val settings = settingsStore.getSettings()
                    if (settings.isSyncEnabled) {
                        val lastSync = GlucoseSyncState.lastSyncTimestamp.value
                        val intervalMs = settings.activePollIntervalMinutes * 60_000L
                        if (System.currentTimeMillis() - lastSync >= intervalMs || isCurrentlyDisconnected) {
                            Log.d(TAG, "Połączenie sieciowe przywrócone — wznawiam synchronizację")
                            doSyncAndScheduleNext("network_available")
                        }
                    }
                }
            }
        }
        try {
            cm.registerDefaultNetworkCallback(networkCallback!!)
        } catch (e: Exception) {
            Log.e(TAG, "Nie udało się zarejestrować network callback", e)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Diagnostics.record(this, "SERVICE_START", "action=${intent?.action ?: "sticky_restart"} flags=$flags startId=$startId", activeCycleId)
        when (intent?.action) {
            ACTION_LOGOUT -> {
                startForegroundWithNotification()
                stopping = true
                SyncScheduler.cancel(this)
                controlScope.launch {
                    controlMutex.withLock {
                        settingsStore.setSyncEnabled(false)
                        GlucoseSyncState.isSyncing.value = false
                        pollTimerJob?.cancelAndJoin()
                        syncJob?.cancelAndJoin()
                        alerts.stopSoundAndJoin()
                        credentialStore.clear()
                        apiClient.clearSession()
                        stopSync()
                        stopSelf()
                    }
                }
                return START_NOT_STICKY
            }
            ACTION_MUTE_ALERT -> {
                alerts.mute(intent.getIntExtra(AlertPlayer.EXTRA_ALERT_ID, -1))
                return START_STICKY
            }
            ACTION_STOP_ALERT_SOUND -> {
                Diagnostics.record(this, "PHONE_ALERT_SOUND_STOPPED", "playing=${alerts.isPlaying}", activeCycleId)
                alerts.stopSound()
                return START_STICKY
            }
            ACTION_SNOOZE_ALERTS -> {
                alerts.cancelGlucose()
                alerts.stopSound()
                phoneAlertContext = null
                return START_STICKY
            }
            ACTION_CLEAR_NOTIFICATIONS -> {
                alerts.clearAll()
                return START_STICKY
            }
            ACTION_TEST_ALERT -> {
                val type = AlarmSoundType.valueOf(intent.getStringExtra("type")!!)
                val (title, content) = when (type) {
                    AlarmSoundType.LOW -> "Testowy Niski" to "To jest alert testowy dla niskiego stężenia glukozy."
                    AlarmSoundType.HIGH -> "Testowy Wysoki" to "To jest alert testowy dla wysokiego stężenia glukozy."
                    AlarmSoundType.DISCONNECT -> "Testowe Rozłączenie" to "To jest alert testowy o błędzie połączenia."
                }
                alerts.show(type, title, content, forceMode = intent.getStringExtra("force_mode"))
                return START_STICKY
            }
            ACTION_INJECT_READING -> {
                val value = intent?.getFloatExtra("glucose_value", 100f) ?: 100f
                val trend = TrendArrow.fromApiValue(intent?.getIntExtra("trend_arrow", TrendArrow.STABLE.apiValue) ?: TrendArrow.STABLE.apiValue)
                startForegroundWithNotification()
                serviceScope.launch {
                    val settings = settingsStore.getSettings()
                    val reading = com.mohgwatch.core.model.GlucoseReading(
                        value = value,
                        trendArrow = trend,
                        timestamp = System.currentTimeMillis(),
                        isHigh = value > settings.highThreshold,
                        isLow = value < settings.lowThreshold
                    )
                    showTestReading(reading, intent?.getBooleanExtra("alarms", true) ?: true)
                }
                return START_STICKY
            }
            ACTION_UPDATE_WAKELOCK -> {
                serviceScope.launch {
                    val settings = settingsStore.getSettings()
                    updatePersistentWakeLock(settings.persistentWakeLockEnabled)
                }
                return START_STICKY
            }
            ACTION_XDRIP_READING -> {
                startForegroundWithNotification()
                // Taken before the receiver lets the phone sleep again; confirming a reading may wait for the Web Service.
                val wakeLock = getSystemService(android.os.PowerManager::class.java)
                    .newWakeLock(android.os.PowerManager.PARTIAL_WAKE_LOCK, "MohgWatch::XDripWakeLock")
                wakeLock.acquire(60_000L)
                serviceScope.launch {
                    if (stopping || !settingsStore.getSettings().isSyncEnabled) {
                        stopSync()
                        stopSelf()
                    } else if (!GlucoseSyncState.isSyncing.value) {
                        // The cycle confirms queued broadcasts first.
                        GlucoseSyncState.isSyncing.value = true
                        doSyncAndScheduleNext("xdrip_broadcast")
                    } else {
                        confirmXDripBroadcasts()
                    }
                }.invokeOnCompletion { if (wakeLock.isHeld) runCatching { wakeLock.release() } }
                return START_STICKY
            }
            ACTION_FORCE_SYNC -> {
                startForegroundWithNotification()
                resumeIfEnabled("user")
                return START_STICKY
            }
            ACTION_ALARM_WAKEUP -> {
                startForegroundWithNotification()
                resumeIfEnabled(intent.getStringExtra("sync_trigger") ?: "alarm")
                return START_STICKY
            }
            else -> {
                startForegroundWithNotification()
                resumeIfEnabled("sticky_restart")
            }
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun resumeIfEnabled(trigger: String) {
        serviceScope.launch {
            if (stopping || !settingsStore.getSettings().isSyncEnabled) {
                stopSync()
                stopSelf()
                return@launch
            }
            GlucoseSyncState.isSyncing.value = true
            doSyncAndScheduleNext(trigger)
        }
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        Log.e(TAG, "Android zakończył limit czasu usługi: $fgsType")
        Diagnostics.record(this, "SERVICE_TIMEOUT", "fgsType=$fgsType startId=$startId")
        SyncScheduler.schedule(this, 60_000L)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        destroyed = true
        Diagnostics.record(this, "SERVICE_DESTROY", "explicitStop=$stopping; ${Diagnostics.snapshot(this)}", activeCycleId)
        if (powerEventsRegistered) runCatching { unregisterReceiver(powerEvents) }
        networkCallback?.let {
            val cm = getSystemService(android.net.ConnectivityManager::class.java)
            try { cm?.unregisterNetworkCallback(it) } catch (e: Exception) {}
        }
        alerts.stopSound()
        serviceScope.cancel()
        GlucoseSyncState.isSyncing.value = false
        updatePersistentWakeLock(false)
        super.onDestroy()
    }

    private fun startForegroundWithNotification() {
        // Foreground promotion has a system deadline; do not wait for disk on the main thread.
        // Re-promotion keeps the last reading instead of flashing the start-up text.
        val notification = lastNotification ?: buildNotification(OngoingNotificationText(
            "Uruchamianie synchronizacji…", null, null))
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    @Synchronized private fun doSyncAndScheduleNext(trigger: String = "unknown") {
        if (stopping || destroyed || !GlucoseSyncState.isSyncing.value) return
        if (syncJob?.isActive == true) {
            Diagnostics.record(this, "SYNC_SKIPPED_ACTIVE", "trigger=$trigger cycle still active", activeCycleId)
            return
        }
        pollTimerJob?.cancel()
        syncJob = serviceScope.launch(start = CoroutineStart.LAZY) {
            val cycle = java.util.UUID.randomUUID().toString()
            activeCycleId = cycle
            val started = SystemClock.elapsedRealtime()
            val pm = getSystemService(android.os.PowerManager::class.java)
            val wakeLock = pm.newWakeLock(android.os.PowerManager.PARTIAL_WAKE_LOCK, "MohgWatch::SyncWakeLock")
            var nextPoll = started + 5 * 60_000L
            var outcome = "cancelled"
            Diagnostics.record(this@GlucoseSyncService, "SYNC_START", "trigger=$trigger uid=${android.os.Process.myUid()} " +
                "fgsType=${if (Build.VERSION.SDK_INT >= 29) foregroundServiceType else 0} ${Diagnostics.snapshot(this@GlucoseSyncService)}", cycle)
            try {
                wakeLock.acquire(3 * 60_000L)
                Diagnostics.record(this@GlucoseSyncService, "WAKELOCK_ACQUIRED", "type=sync timeoutMs=180000 held=${wakeLock.isHeld}", cycle)
                withTimeout(150_000L) {
                    val settings = settingsStore.getSettings()
                    if (!settings.isSyncEnabled || stopping) { outcome = "disabled"; return@withTimeout }
                    val interval = settings.activePollIntervalMinutes * 60_000L
                    nextPoll = started + interval
                    SyncScheduler.schedule(this@GlucoseSyncService, interval)
                    updatePersistentWakeLock(settings.persistentWakeLockEnabled)
                    launch {
                        withTimeoutOrNull(5_000L) {
                            val connected = dataLayerSender.isWatchConnected()
                            // Only the newest reading waits for a disconnected watch, so it needs the whole chart again.
                            if (connected && !watchConnected) watchHistory.reset()
                            watchConnected = connected
                            GlucoseSyncState.watchConnected.value = connected
                            dataLayerSender.requestWristCheck()
                        }
                    }
                    // Every cycle wakes the phone anyway, so reminders need no alarms of their own.
                    launch { withTimeoutOrNull(5_000L) { Reminders.check(this@GlucoseSyncService, settings, System.currentTimeMillis()) } }
                    Diagnostics.record(this@GlucoseSyncService, "SYNC_STAGE", "credentials_and_cache source=${settings.dataSource}", cycle)
                    val success = if (settings.dataSource == DataSource.XDRIP) {
                        selectAccount(XDRIP_ACCOUNT_KEY)
                        syncXDrip(settings)
                    } else {
                        val creds = credentialStore.getCredentials()
                        if (creds == null) {
                            reportFailure(DisconnectReason.AUTH_ERROR, "Brak danych logowania — otwórz aplikację")
                            outcome = "auth_error"
                            return@withTimeout
                        }
                        selectAccount(creds.userId)
                        if (!apiClient.isAuthenticated()) {
                            apiClient.restoreSession(creds.token, creds.userId, creds.region, creds.expires, creds.patientId)
                        }
                        syncOnce()
                    }
                    outcome = if (success) "success" else "failed"
                }
            } catch (error: TimeoutCancellationException) {
                currentCoroutineContext().ensureActive()
                outcome = "timeout"
                Diagnostics.record(this@GlucoseSyncService, "SYNC_TIMEOUT", "limitMs=150000", cycle)
                reportCycleFailure(networkFailureReason(), "Przekroczono czas synchronizacji. ${networkDiagnostics()}")
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                outcome = "error"
                Diagnostics.record(this@GlucoseSyncService, "SYNC_ERROR", Diagnostics.error(error), cycle)
                reportCycleFailure(DisconnectReason.API_ERROR, "Błąd synchronizacji: ${error.javaClass.simpleName}")
            } finally {
                if (!destroyed && !stopping && outcome != "disabled") withContext(NonCancellable) {
                    runCatching { withTimeoutOrNull(10_000L) { resumeUrgentLow() } }
                }
                val held = wakeLock.isHeld
                if (held) wakeLock.release()
                Diagnostics.record(this@GlucoseSyncService, "WAKELOCK_RELEASED", "type=sync wasHeld=$held held=${wakeLock.isHeld}", cycle)
                Diagnostics.record(this@GlucoseSyncService, "SYNC_END", "result=$outcome durationMs=${SystemClock.elapsedRealtime() - started} lastSuccess=${GlucoseSyncState.lastSyncTimestamp.value} measurementAgeMs=${GlucoseSyncState.latestReading.value?.let { System.currentTimeMillis() - it.timestamp } ?: "nieznane"}", cycle)
                activeCycleId = null
                activeApiStage = "latest"
                if (!destroyed && !stopping && GlucoseSyncState.isSyncing.value) {
                    Diagnostics.record(this@GlucoseSyncService, "TIMER_PLANNED", "dueElapsed=$nextPoll", cycle)
                    pollTimerJob = serviceScope.launch {
                        delay((nextPoll - SystemClock.elapsedRealtime()).coerceAtLeast(1_000L))
                        Diagnostics.record(this@GlucoseSyncService, "TIMER_DELIVERED", "dueElapsed=$nextPoll lateMs=${SystemClock.elapsedRealtime() - nextPoll}")
                        doSyncAndScheduleNext("timer")
                    }
                }
            }
        }.also { it.start() }
    }

    private suspend fun reportCycleFailure(reason: DisconnectReason, message: String) {
        // Error reporting has a separate bounded budget.
        withTimeoutOrNull(15_000L) {
            try {
                reportFailure(reason, message)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                Diagnostics.record(this@GlucoseSyncService, "FAILURE_REPORT_ERROR", Diagnostics.error(failure), activeCycleId)
            }
        } ?: Diagnostics.record(this, "FAILURE_REPORT_TIMEOUT", "limitMs=15000", activeCycleId)
    }

    /** History belongs to one source and account; a switch must never merge it with the previous one. */
    private suspend fun selectAccount(key: String) = accountMutex.withLock {
        if (activeAccountId == key) return@withLock
        val switched = activeAccountId != null
        activeAccountId = key
        apiClient.clearSession()
        glucoseRange = GlucoseRange.NORMAL
        phoneAlertContext = null
        urgentAlarmAt = null
        lastGraphFetch = 0L
        alerts.cancelGlucose()
        if (switched) {
            // The new source reports its own outage.
            endOutage()
        }
        GlucoseSyncState.history.value = historyStore.load(key)
        GlucoseSyncState.latestReading.value = GlucoseSyncState.history.value.lastOrNull()
        GlucoseSyncState.lastSyncTimestamp.value = historyStore.lastSuccessfulSync()
    }

    /** Short hash sent with the watch history so the watch drops data of another source or account. */
    private fun historySourceKey(): String? = activeAccountId?.let { key ->
        java.security.MessageDigest.getInstance("SHA-256").digest(key.toByteArray(Charsets.UTF_8))
            .take(8).joinToString("") { "%02x".format(it) }
    }

    /** The whole chart goes to the watch only when it may miss something; new readings are sent one by one. */
    private suspend fun sendHistory() {
        val history = GlucoseSyncState.history.value
        val source = historySourceKey()
        val now = SystemClock.elapsedRealtime()
        val full = watchHistory.needsFull(source, history.map { it.timestamp }, now)
        val sent = dataLayerSender.sendGlucoseHistory(if (full) history else WatchHistoryTracker.tail(history), source)
        if (full && sent) watchHistory.fullSent(source, history.map { it.timestamp }, now)
    }

    private suspend fun mergeHistory(readings: List<GlucoseReading>) {
        GlucoseSyncState.history.value = GlucoseHistoryPolicy.merge(
            GlucoseSyncState.history.value, readings, System.currentTimeMillis())
        activeAccountId?.let { historyStore.save(it, GlucoseSyncState.history.value) }
        recordHistory(readings)
    }

    /**
     * Long-term history gets only readings that came from the source (never demo values). A database
     * failure is logged without data and never interrupts the sync cycle or an alarm.
     */
    private suspend fun recordHistory(readings: List<GlucoseReading>) {
        val source = activeAccountId?.let { if (it == XDRIP_ACCOUNT_KEY) DataSource.XDRIP else DataSource.LIBRE_LINK_UP } ?: return
        try {
            historyRecorder.record(source, readings, settingsStore.getSettings().historyRetentionDays, System.currentTimeMillis())
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Diagnostics.record(this, "HISTORY_DB_ERROR", "count=${readings.size} error=${error.javaClass.simpleName}", activeCycleId)
        }
    }

    /** xDrip+ pushes readings; this cycle confirms queued broadcasts, refreshes history and watches freshness. */
    private suspend fun syncXDrip(settings: UserSettings): Boolean {
        confirmXDripBroadcasts()
        val now = System.currentTimeMillis()
        if (lastGraphFetch == 0L || now - lastGraphFetch >= 60 * 60_000L) fetchXDripHistory("cycle")
        val reading = GlucoseSyncState.latestReading.value
        if (reading != null && reading.isFreshAt(System.currentTimeMillis(), settings.staleAfterMillis)) {
            // Keeps the watchdog's last-success mark moving between pushed readings.
            activeAccountId?.let { historyStore.save(it, GlucoseSyncState.history.value) }
            sendHistory()
            dataLayerSender.sendSettings(settings)
            return true
        }
        val message = XDripStatusStore.missingDataMessage(XDripStatusStore.read(this),
            reading?.getMinutesAgo(), System.currentTimeMillis(), settings.staleAfterMillis)
        reportFailure(DisconnectReason.API_ERROR, message, notice = message)
        sendHistory()
        return false
    }

    /** Alarms use only values confirmed by the local Web Service (or a sender Android verified). */
    private suspend fun confirmXDripBroadcasts() {
        if (settingsStore.getSettings().dataSource != DataSource.XDRIP) return
        selectAccount(XDRIP_ACCOUNT_KEY)
        val outcome = xdripConfirmer.confirm { xdripWebService.readings(XDrip.LATEST_URL) } ?: return
        outcome.webServiceAvailable?.let { XDripStatusStore.recordWebService(this, it) }
        if (outcome.confirmed > 0) XDripStatusStore.recordConfirmed(this)
        if (outcome.unconfirmed.isNotEmpty()) {
            XDripStatusStore.recordRejected(this, outcome.unconfirmed.size)
            Diagnostics.record(this, "XDRIP_BROADCAST_REJECTED", "reason=not_in_web_service count=${outcome.unconfirmed.size} " +
                "webService=${outcome.webServiceAvailable} timestamps=${outcome.unconfirmed.takeLast(5).joinToString("+") { it.timestamp.toString() }}", activeCycleId)
        }
        val newest = outcome.readings.lastOrNull() ?: return
        outcome.readings.filter { XDrip.isBoundary(it.value.toDouble()) }.forEach {
            Diagnostics.record(this, "XDRIP_BOUNDARY", "source=web_service sgv=${it.value} trend=${it.trendArrow} low=${it.isLow} high=${it.isHigh} timestamp=${it.timestamp}", activeCycleId)
        }
        val previous = GlucoseSyncState.latestReading.value?.timestamp ?: 0L
        // The newest value is handled before any history work, so history never delays its alarm.
        processReading(newest, persistReading = true)
        mergeHistory(outcome.readings)
        if (previous == 0L || newest.timestamp - previous > XDRIP_GAP_MS) fetchXDripHistory("gap") else sendHistory()
    }

    private suspend fun fetchXDripHistory(reason: String) {
        Diagnostics.record(this, "SYNC_STAGE", "history_download source=xdrip reason=$reason", activeCycleId)
        val readings = withTimeoutOrNull(10_000L) { xdripWebService.readings(XDrip.HISTORY_URL) }
        XDripStatusStore.recordWebService(this, readings != null)
        if (readings == null) {
            Diagnostics.record(this, "HISTORY_ERROR", "stage=history source=xdrip outcome=unavailable", activeCycleId)
            return
        }
        lastGraphFetch = System.currentTimeMillis()
        val newest = readings.lastOrNull()
        if (newest != null && newest.timestamp > (GlucoseSyncState.latestReading.value?.timestamp ?: 0L)) {
            processReading(newest, persistReading = true)
        }
        mergeHistory(readings)
        sendHistory()
    }

    private suspend fun syncOnce(): Boolean {
        val settings = settingsStore.getSettings()
        Diagnostics.record(this, "SYNC_STAGE", "latest_reading", activeCycleId)
        val result = fetchWithSessionRecovery(
            fetch = { activeApiStage = "latest"; apiClient.getLatestReading() },
            recoverSession = {
                Diagnostics.record(this, "SYNC_STAGE", "automatic_session_recovery", activeCycleId)
                val creds = credentialStore.getCredentials()
                if (creds?.email.isNullOrBlank() || creds?.password.isNullOrBlank()) {
                    LibreLinkUpClient.ApiResult.LoginRequired
                } else {
                    activeApiStage = "login"
                    val login = apiClient.login(creds!!.email!!, creds.password!!, creds.region)
                    if (login is LibreLinkUpClient.ApiResult.Success) {
                        val session = login.data
                        credentialStore.saveCredentials(session.token, session.userId, session.region,
                            session.expires, session.patientId, creds.email, creds.password)
                    }
                    login
                }
            }
        )
        when (result) {
            is LibreLinkUpClient.ApiResult.Success -> {
                val now = System.currentTimeMillis()
                val previousSync = GlucoseSyncState.lastSyncTimestamp.value
                // A graph download must never delay the alarm for the latest measurement.
                processReading(result.data, persistReading = true)
                val fresh = result.data.isFreshAt(now, settings.staleAfterMillis)
                if (!fresh) {
                    reportFailure(DisconnectReason.API_ERROR,
                        "Brak świeżych pomiarów LibreLinkUp — ostatni pomiar ma ${result.data.getMinutesAgo()} min")
                    sendHistory()
                    return false
                }
                val needsGraph = lastGraphFetch == 0L || now - lastGraphFetch >= 60 * 60_000L ||
                    now - previousSync > settings.activePollIntervalMinutes * 2 * 60_000L
                if (needsGraph) {
                    Diagnostics.record(this, "SYNC_STAGE", "history_download", activeCycleId)
                    activeApiStage = "history"
                    when (val graph = withTimeoutOrNull(30_000L) { apiClient.getGraphData() }) {
                        is LibreLinkUpClient.ApiResult.Success -> {
                            lastGraphFetch = System.currentTimeMillis()
                            mergeHistory(graph.data)
                        }
                        else -> {
                            Diagnostics.record(this, "HISTORY_ERROR", "stage=history outcome=${if (graph == null) "timeout" else "unavailable"}", activeCycleId)
                            Log.w(TAG, "Historia niedostępna; bieżący odczyt i alarm zostały już obsłużone")
                        }
                    }
                    activeApiStage = "latest"
                }
                sendHistory()
                dataLayerSender.sendSettings(settings)
                return true
            }
            is LibreLinkUpClient.ApiResult.LoginRequired ->
                reportFailure(DisconnectReason.AUTH_ERROR, "LibreLinkUp odrzucił sesję — sprawdź zapisane dane logowania")
            is LibreLinkUpClient.ApiResult.Error -> {
                Diagnostics.record(this, "API_ERROR", "HTTP=${result.code}", activeCycleId)
                reportFailure(DisconnectReason.API_ERROR, result.message)
            }
            is LibreLinkUpClient.ApiResult.NetworkError ->
                reportFailure(networkFailureReason(), "${result.message} ${networkDiagnostics()}")
        }
        return false
    }

    private fun networkDiagnostics(): String =
        "Android: networkBlocked=${networkBlocked ?: "nieznane"}; ${Diagnostics.snapshot(this)}"

    private fun networkFailureReason(): DisconnectReason =
        if (networkBlocked == true) DisconnectReason.ANDROID_NETWORK_BLOCKED else DisconnectReason.NETWORK_ERROR

    /** Missing-data messages always name the failing source, regardless of the visibility switches. */
    internal suspend fun reportFailure(reason: DisconnectReason, message: String, notice: String? = null) {
        Log.w(TAG, message)
        Diagnostics.record(this, "SYNC_FAILURE", "reason=$reason; $message", activeCycleId)
        val settings = settingsStore.getSettings()
        val source = settings.dataSource.displayName
        val now = System.currentTimeMillis()
        if (!isCurrentlyDisconnected) failingSince = now
        isCurrentlyDisconnected = true
        handleDisconnect(reason, settings.dataSource)
        val notificationText = notice ?: when (reason) {
            DisconnectReason.NETWORK_ERROR, DisconnectReason.ANDROID_NETWORK_BLOCKED ->
                "Brak połączenia z internetem. Aplikacja ponawia pobieranie z $source."
            DisconnectReason.AUTH_ERROR -> "Nie można odnowić połączenia z kontem $source. Sprawdź konto w ustawieniach."
            else -> "Brak nowych danych glukozy z $source. Aplikacja ponawia pobieranie."
        }
        GlucoseSyncState.syncStatusText.value = notificationText
        GlucoseSyncState.lastError.value = message
        notificationError = notificationText
        refreshNotification()
        missingDataJob?.cancel()
        if (!settings.notifyDisconnect) return
        val wait = PhoneGlucoseAlertPolicy.missingDataAlarmDelay(reason, GlucoseSyncState.latestReading.value?.timestamp,
            failingSince, now, settings.staleAfterMillis)
        suspend fun alarm() = readingMutex.withLock {
            if (!isCurrentlyDisconnected || missingDataAlerted) return@withLock
            missingDataAlerted = true
            alerts.show(AlarmSoundType.DISCONNECT, "Brak danych z $source", notificationText,
                measurementTimestamp = GlucoseSyncState.latestReading.value?.timestamp)
        }
        // The limit may pass between two sync cycles.
        if (wait == 0L) alarm() else missingDataJob = serviceScope.launch {
            delay(wait)
            if (settingsStore.getSettings().notifyDisconnect) alarm()
        }
    }

    private fun endOutage() {
        isCurrentlyDisconnected = false
        missingDataAlerted = false
        missingDataJob?.cancel()
        notificationError = null
        alerts.cancel(AlarmSoundType.DISCONNECT)
    }

    /** A made-up value lives only in [GlucoseSyncState.testReading]: never in the readings, history or sync status. */
    private suspend fun showTestReading(reading: GlucoseReading, alarms: Boolean) {
        readingMutex.withLock {
            val previous = GlucoseSyncState.testReading.value
            GlucoseSyncState.testReading.value = reading
            if (alarms) {
                if (!testUsedAlarms) {
                    // The first test starts from a clean state, whatever the real glucose is.
                    glucoseRange = GlucoseRange.NORMAL
                    phoneAlertContext = null
                    urgentAlarmAt = null
                    testUsedAlarms = true
                }
                handleGlucoseAlarms(reading, previous, settingsStore.getSettings(), System.currentTimeMillis(), test = true)
            }
            dataLayerSender.sendGlucoseReading(reading, test = true)
            refreshNotification()
            testEndJob?.cancel()
            testEndJob = serviceScope.launch {
                delay(GlucoseReading.TEST_DURATION_MILLIS)
                readingMutex.withLock { endTestReading() }
                refreshNotification()
                // The test may have started the service only for itself.
                if (!settingsStore.getSettings().isSyncEnabled) stopSelf()
            }
        }
    }

    /** Forgets the alarm state too, so the next real reading outside the range alarms again. */
    private fun endTestReading() {
        GlucoseSyncState.testReading.value = null
        if (!testUsedAlarms) return
        testUsedAlarms = false
        alerts.cancelGlucose()
        glucoseRange = GlucoseRange.NORMAL
        phoneAlertContext = null
        snoozedHazard = null
        urgentAlarmAt = null
    }

    internal suspend fun processReading(
        rawReading: GlucoseReading,
        persistReading: Boolean = false
    ) = readingMutex.withLock {
        val settings = settingsStore.getSettings()
        val now = System.currentTimeMillis()
        val previousReading = GlucoseSyncState.latestReading.value
        GlucoseSyncState.history.value = GlucoseHistoryPolicy.merge(
            GlucoseSyncState.history.value, listOf(rawReading), now)
        if (previousReading != null && rawReading.timestamp <= previousReading.timestamp) {
            if (rawReading.timestamp == previousReading.timestamp && rawReading.isFreshAt(now, settings.staleAfterMillis)) {
                GlucoseSyncState.lastSyncTimestamp.value = now
                GlucoseSyncState.lastError.value = null
                endOutage()
                if (persistReading) activeAccountId?.let {
                    historyStore.save(it, GlucoseSyncState.history.value)
                    Diagnostics.record(this, "MEASUREMENT_SAVED", "duplicate=true timestamp=${rawReading.timestamp}", activeCycleId)
                }
                handleConnect()
                refreshNotification()
            }
            Diagnostics.record(this, "MEASUREMENT_IGNORED", "duplicateOrOlder=true timestamp=${rawReading.timestamp} ageMs=${now - rawReading.timestamp}", activeCycleId)
            if (persistReading) recordHistory(listOf(rawReading))
            return@withLock
        }

        if (GlucoseSyncState.testReading.value != null) {
            testEndJob?.cancel()
            endTestReading()
        }
        val reading = rawReading
        val fresh = reading.isFreshAt(now, settings.staleAfterMillis)
        GlucoseSyncState.latestReading.value = reading
        if (persistReading) {
            activeAccountId?.let {
                historyStore.save(it, GlucoseSyncState.history.value, recordSuccessfulSync = fresh)
                Diagnostics.record(this, "MEASUREMENT_SAVED", "duplicate=false timestamp=${reading.timestamp} fresh=$fresh", activeCycleId)
            }
        }
        val sourceName = settings.dataSource.displayName
        GlucoseSyncState.syncStatusText.value = "Pobrano z $sourceName"
        if (fresh) {
            GlucoseSyncState.lastError.value = null
            GlucoseSyncState.lastSyncTimestamp.value = now
            endOutage()
        }

        Diagnostics.record(this, "MEASUREMENT", "timestamp=${reading.timestamp} ageMs=${now - reading.timestamp} fresh=$fresh", activeCycleId)
        handleGlucoseAlarms(reading, previousReading, settings, now)
        warnBeforeLow(reading, settings, now)

        // Persisted history makes the next service instance re-evaluate a pending fresh hazard.
        if (fresh) handleConnect()
        // Stored after the alarm decision so a slow or broken database never delays it.
        if (persistReading) recordHistory(listOf(reading))
        if (dataLayerSender.sendGlucoseReading(reading)) watchHistory.readingSent(reading.timestamp)
        try {
            com.mohgwatch.phone.widget.WidgetUpdateHelper.updateAllWidgets(this)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            Log.e(TAG, "Failed to update widgets", error)
        }
        refreshNotification()
    }

    /** Low and high alarms on the phone and the watch; [test] marks them as simulated. */
    private suspend fun handleGlucoseAlarms(
        reading: GlucoseReading, previousReading: GlucoseReading?, settings: UserSettings, now: Long, test: Boolean = false
    ) {
        val fresh = reading.isFreshAt(now, settings.staleAfterMillis)
        val range = GlucoseAlertPolicy.range(reading.value, settings.lowThreshold, settings.highThreshold)
        val urgent = fresh && settings.isUrgentLow(reading.value)
        val repeatMillis = settings.urgentLowRepeatMinutes * 60_000L
        if (!fresh || range == GlucoseRange.NORMAL || !settings.notifyOutOfRange) {
            alerts.cancelGlucose()
            phoneAlertContext = null
        }
        var newAlert = false
        val snoozed = !urgent && AlertSnooze.isActive(this, now)
        if (fresh && range != GlucoseRange.NORMAL && settings.notifyOutOfRange && snoozed) {
            // Keep silent but remember the hazard so the watch hears about it when the snooze ends.
            alerts.cancelGlucose()
            phoneAlertContext = null
            snoozedHazard = range
        } else if (fresh && range != GlucoseRange.NORMAL && settings.notifyOutOfRange) {
            val gap = previousReading != null &&
                GlucoseAlertPolicy.isGap(previousReading.timestamp, reading.timestamp, settings.staleAfterMillis)
            val newHazard = GlucoseAlertPolicy.shouldAlert(if (gap) GlucoseRange.NORMAL else glucoseRange, range)
            val muted = PhoneGlucoseAlertPolicy.shouldMute(settings, range, watchConnected,
                WatchState.wristStatus.value == WristStatus.ON_WRIST, WatchState.lastUpdateTimestamp.value, now)
            val context = "${range.name}:${settings.isNightTime()}:$muted"
            // An urgent low keeps its own rhythm; readings come a few seconds early or late.
            newAlert = if (urgent) newHazard || urgentAlarmAt.let { it == null || SystemClock.elapsedRealtime() - it >= repeatMillis - 30_000L }
                else newHazard || phoneAlertContext == null
            val low = range == GlucoseRange.LOW
            val value = GlucoseFormatter.formatWithUnit(reading.value, settings.unit)
            val title = "Uwaga na glukozę!"
            val content = "Ostatni odczyt to $value (${if (low) "Niski" else "Wysoki"})"
            // Putting the watch on during a lasting hazard must not ring the phone again.
            if (newAlert || (phoneAlertContext != null && context != phoneAlertContext && !muted)) {
                alerts.cancelGlucose()
                if (urgent) {
                    urgentAlarmAt = SystemClock.elapsedRealtime()
                    // A repeated alarm needs a new confirmation; the old one would keep the phone silent.
                    WatchState.alertAck.value = null
                    alerts.show(AlarmSoundType.LOW, "Pilnie niski cukier: $value",
                        "Alarm powtarza się co ${settings.urgentLowRepeatMinutes} min, dopóki cukier nie wzrośnie.",
                        measurementTimestamp = reading.timestamp, test = test)
                } else alerts.show(if (low) AlarmSoundType.LOW else AlarmSoundType.HIGH, title, content,
                    measurementTimestamp = reading.timestamp, test = test)
            } else if (low && !urgent && urgentRepeatJob != null) {
                // No longer urgent: the notification must not promise further repeats.
                alerts.updateText(AlarmSoundType.LOW, title, content)
            }
            phoneAlertContext = context
        }
        val transition = TrendHaptics.nextDirection(reading, previousReading, now, settings)
            ?: AlertSnoozePolicy.resumedHazard(snoozedHazard, if (fresh) range else GlucoseRange.NORMAL, snoozed)?.let {
                if (it == GlucoseRange.LOW) TrendDirection.FALLING else TrendDirection.RISING
            }
            // The watch gets every alarm the phone raises, e.g. after a restart, a data gap or a threshold change.
            ?: if (newAlert) (if (range == GlucoseRange.LOW) TrendDirection.FALLING else TrendDirection.RISING) else null
        if (!snoozed) snoozedHazard = null
        if (transition != null && snoozed && transition != TrendDirection.STABLE) {
            Diagnostics.record(this, "WATCH_ALERT_SNOOZED", "type=${transition.hapticType}", activeCycleId)
        } else if (transition != null && TrendHaptics.shouldSendAlert(settings, transition.hapticType, settings.watchNotifyOutOfRange)) {
            // STABLE also clears a notification when its optional vibration is disabled.
            dataLayerSender.sendHapticAlert(transition.hapticType, reading.value,
                showNotification = settings.watchNotifyOutOfRange,
                pattern = TrendHaptics.patternFor(settings, transition),
                measurementTimestamp = reading.timestamp, test = test, repeat = urgent && newAlert)
        }
        glucoseRange = if (fresh) range else GlucoseRange.NORMAL
        if (!test) scheduleUrgentRepeat(urgent, repeatMillis)
    }

    /** Repeats the alarm also without a new reading; the wake lock keeps the timer running while the phone lies idle. */
    private fun scheduleUrgentRepeat(urgent: Boolean, repeatMillis: Long) {
        urgentRepeatJob?.cancel()
        urgentRepeatJob = null
        val last = urgentAlarmAt
        if (!urgent || last == null) return
        val wait = (last + repeatMillis - SystemClock.elapsedRealtime()).coerceAtLeast(1_000L)
        val wakeLock = getSystemService(android.os.PowerManager::class.java)
            .newWakeLock(android.os.PowerManager.PARTIAL_WAKE_LOCK, "MohgWatch::UrgentLowWakeLock")
        wakeLock.acquire(wait + 30_000L)
        urgentRepeatJob = serviceScope.launch {
            delay(wait)
            repeatUrgentLow()
        }.also { it.invokeOnCompletion { runCatching { if (wakeLock.isHeld) wakeLock.release() } } }
    }

    internal suspend fun repeatUrgentLow() = readingMutex.withLock {
        val reading = GlucoseSyncState.latestReading.value ?: return@withLock
        if (GlucoseSyncState.testReading.value != null) return@withLock
        // The reading is its own predecessor, so only the urgent rule can alarm; freshness is checked again.
        handleGlucoseAlarms(reading, reading, settingsStore.getSettings(), System.currentTimeMillis())
    }

    /** Restarts lost repeats when no new reading comes, e.g. after a service restart or a test reading. */
    internal suspend fun resumeUrgentLow() {
        if (urgentRepeatJob?.isActive == true) return
        val reading = GlucoseSyncState.latestReading.value ?: return
        val settings = settingsStore.getSettings()
        if (settings.isUrgentLow(reading.value) && reading.isFreshAt(System.currentTimeMillis(), settings.staleAfterMillis)) repeatUrgentLow()
    }

    /** One ordinary notification, at most every half hour; the real low alarm does not depend on it. */
    private fun warnBeforeLow(reading: GlucoseReading, settings: UserSettings, now: Long) {
        val minutes = if (settings.notifyOutOfRange && settings.predictLowEnabled && reading.isFreshAt(now, settings.staleAfterMillis)) {
            LowPrediction.minutesToLow(GlucoseSyncState.history.value, reading, settings.lowThreshold)
        } else null
        if (minutes == null) {
            Reminders.cancel(this, Reminders.Kind.PREDICTED_LOW)
            return
        }
        val elapsed = SystemClock.elapsedRealtime()
        if (AlertSnooze.isActive(this, now) || predictionShownAt?.let { elapsed - it < 30 * 60_000L } == true) return
        predictionShownAt = elapsed
        Diagnostics.record(this, "LOW_PREDICTED", "minutes=$minutes", activeCycleId)
        Reminders.show(this, Reminders.Kind.PREDICTED_LOW, "Cukier może być niski za ok. $minutes min",
            "Teraz ${GlucoseFormatter.formatWithUnit(reading.value, settings.unit)} ${reading.trendArrow.symbol}. " +
                "Przy tym tempie spadnie poniżej ${GlucoseFormatter.formatWithUnit(settings.lowThreshold, settings.unit)}.",
            timeoutMillis = LowPrediction.HORIZON_MINUTES * 60_000L)
    }

    private suspend fun handleDisconnect(reason: DisconnectReason, source: DataSource) {
        val logs = logsStore.logsFlow.first().toMutableList()
        val activeLog = logs.find { it.reconnectTime == null }
        if (activeLog == null) {
            logs.add(com.mohgwatch.core.model.DisconnectLog(disconnectTime = System.currentTimeMillis(), reason = reason, source = source))
            logsStore.saveLogs(logs)
        }
    }

    private suspend fun handleConnect() {
        val logs = logsStore.logsFlow.first().toMutableList()
        val activeLogIndex = logs.indexOfLast { it.reconnectTime == null }
        if (activeLogIndex != -1) {
            val activeLog = logs[activeLogIndex]
            val reconnectTime = System.currentTimeMillis()
            val duration = reconnectTime - activeLog.disconnectTime
            if (duration >= 5 * 60 * 1000) {
                logs[activeLogIndex] = activeLog.copy(reconnectTime = reconnectTime)
                val filtered = logs.filter { it.reconnectTime != null }.takeLast(100)
                logsStore.saveLogs(filtered)
            } else {
                logs.removeAt(activeLogIndex)
                logsStore.saveLogs(logs)
            }
        }
    }

    private fun stopSync() {
        stopping = true
        Diagnostics.record(this, "SYNC_STOP", "explicit request", activeCycleId)
        GlucoseSyncState.isSyncing.value = false
        pollTimerJob?.cancel()
        pollTimerJob = null
        syncJob?.cancel()
        syncJob = null
        missingDataJob?.cancel()
        urgentRepeatJob?.cancel()
        SyncScheduler.cancel(this)
        SyncWatchdogWorker.cancel(this)
        alerts.stopSound()
        GlucoseSyncState.syncStatusText.value = "Synchronizacja zatrzymana"
        updatePersistentWakeLock(false)
    }

    private fun createNotificationChannels() {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL_ID, getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_LOW).apply {
            description = getString(R.string.notification_channel_desc)
            setShowBadge(false)
        })
        listOf(
            Triple(ALERT_LOW_CHANNEL_ID, "Alert Niskiego Stężenia Glukozy", "Alarmy ostrzegające o spadku stężenia glukozy"),
            Triple(ALERT_HIGH_CHANNEL_ID, "Alert Wysokiego Stężenia Glukozy", "Alarmy ostrzegające o wzroście stężenia glukozy"),
            Triple(ALERT_DISCONNECT_CHANNEL_ID, "Alert Połączenia", "Alarmy dotyczące rozłączenia z serwerami")
        ).forEach { (id, name, about) ->
            manager.createNotificationChannel(NotificationChannel(id, name, NotificationManager.IMPORTANCE_HIGH).apply {
                description = about
                // AlertPlayer plays the chosen sound itself.
                setSound(null, null)
                enableVibration(true)
            })
        }
    }

    private fun buildNotification(
        content: OngoingNotificationText,
        chart: android.graphics.Bitmap? = null,
        compactChart: android.graphics.Bitmap? = null
    ): Notification {
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // The app name in the small header comes from Android; the title is the reading itself.
        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(content.title)
            .setContentText(content.text)
            .setSubText(content.subText)
            .setSmallIcon(R.drawable.ic_glucose)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
        if (chart != null && compactChart != null) {
            // Custom views keep a small chart visible while collapsed; the decorated style adds the system header.
            fun views(layout: Int, bitmap: android.graphics.Bitmap) = android.widget.RemoteViews(packageName, layout).apply {
                setTextViewText(R.id.notification_title, content.title)
                setTextViewText(R.id.notification_text, content.text.orEmpty())
                setViewVisibility(R.id.notification_text, if (content.text == null) android.view.View.GONE else android.view.View.VISIBLE)
                setImageViewBitmap(R.id.notification_chart, bitmap)
            }
            builder.setStyle(NotificationCompat.DecoratedCustomViewStyle())
                .setCustomContentView(views(R.layout.notification_ongoing_collapsed, compactChart))
                .setCustomBigContentView(views(R.layout.notification_ongoing_expanded, chart))
        } else if (chart != null) {
            builder.setStyle(NotificationCompat.BigPictureStyle().bigPicture(chart).setSummaryText(content.text))
        }
        return builder.build()
    }

    /** Rebuilds the silent ongoing notification from the current state; never schedules extra wake-ups. */
    private suspend fun refreshNotification() {
        val settings = settingsStore.getSettings()
        val now = System.currentTimeMillis()
        val latest = GlucoseSyncState.latestReading.value
        val history = GlucoseSyncState.history.value
        val previous = latest?.let { reading -> history.lastOrNull { it.timestamp < reading.timestamp } }
        val content = GlucoseSyncState.testReading.value?.let { OngoingNotificationContent.test(settings, it) }
            ?: OngoingNotificationContent.build(settings, latest, previous, WatchState.statusAt(now), notificationError, now)
        val night = (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES
        val density = resources.displayMetrics.density
        val chart = if (settings.notificationChartEnabled) {
            NotificationChartRenderer.render(history, settings, now, night, density)
        } else null
        val compactChart = if (chart != null && settings.notificationChartAlwaysVisible) {
            NotificationChartRenderer.render(history, settings, now, night, density, compact = true)
        } else null
        val notification = buildNotification(content, chart, compactChart)
        lastNotification = notification
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification)
    }
}
