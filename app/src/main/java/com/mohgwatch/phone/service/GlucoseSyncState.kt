package com.mohgwatch.phone.service

import com.mohgwatch.core.model.GlucoseReading
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Singleton przechowujący aktualny stan synchronizacji z LibreLinkUp
 * widoczny na żywo na ekranie Status w aplikacji na telefonie.
 */
object GlucoseSyncState {
    val latestReading = MutableStateFlow<GlucoseReading?>(null)
    /** A simulated or demo value; shown with a test mark and never mixed with the real readings. */
    val testReading = MutableStateFlow<GlucoseReading?>(null)
    val history = MutableStateFlow<List<GlucoseReading>>(emptyList())
    val syncStatusText = MutableStateFlow("Zatrzymany — brak logowania")
    val isSyncing = MutableStateFlow(false)
    val lastError = MutableStateFlow<String?>(null)
    /** Null until the first check. */
    val watchConnected = MutableStateFlow<Boolean?>(null)
    val lastSyncTimestamp = MutableStateFlow(0L)
}
