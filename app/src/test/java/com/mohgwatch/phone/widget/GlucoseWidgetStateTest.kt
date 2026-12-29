package com.mohgwatch.phone.widget

import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.RemoteViews
import android.widget.TextView
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.emptyPreferences
import androidx.glance.ExperimentalGlanceApi
import androidx.glance.appwidget.runComposition
import com.mohgwatch.core.model.GlucoseReading
import com.mohgwatch.core.model.TrendArrow
import com.mohgwatch.core.model.UserSettings
import com.mohgwatch.phone.data.GlucoseHistoryStore
import com.mohgwatch.phone.data.SettingsStore
import com.mohgwatch.phone.service.GlucoseSyncState
import java.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class GlucoseWidgetStateTest {
    private val context = RuntimeEnvironment.getApplication()
    private val measured = Instant.parse("2026-01-15T13:05:00Z").toEpochMilli()
    private val reading = GlucoseReading(120f, TrendArrow.STABLE, measured, false, false)
    private fun state(now: Long, reading: GlucoseReading? = this.reading) =
        GlucoseWidgetState(reading, UserSettings(staleDataMinutes = 10), now)

    @Before @After fun clear() {
        GlucoseSyncState.latestReading.value = null
        GlucoseSyncState.isSyncing.value = false
    }

    @Test fun `a fresh reading shows its measurement time`() {
        assertEquals("14:05", state(measured).timeText)
        assertEquals("14:05", state(measured + 9 * 60_000L).timeText)
        assertEquals(reading, state(measured).freshReading)
    }

    @Test fun `a reading past the limit is marked as outdated and loses its range colour`() {
        val stale = state(measured + 10 * 60_000L)
        assertEquals("14:05 · nieaktualne", stale.timeText)
        assertNull(stale.freshReading)
    }

    @Test fun `a reading from another day also shows the date`() {
        assertEquals("15.01 14:05 · nieaktualne", state(measured + 12 * 3_600_000L).timeText)
    }

    @Test fun `after a process restart the widget shows the stored reading`() = runBlocking {
        val now = System.currentTimeMillis()
        val stored = reading.copy(timestamp = now - 60_000L)
        GlucoseHistoryStore(context).save("account", listOf(stored))
        assertEquals(stored, GlucoseWidgetState.load(context).reading)
        // A running service knows the selected account, so an empty state means no data.
        GlucoseSyncState.isSyncing.value = true
        assertNull(GlucoseWidgetState.load(context).reading)
    }

    /** All texts of one drawn widget. */
    private fun texts(views: RemoteViews): List<String> {
        fun collect(view: View): List<String> = when (view) {
            is TextView -> listOf(view.text.toString())
            is ViewGroup -> (0 until view.childCount).flatMap { collect(view.getChildAt(it)) }
            else -> emptyList()
        }
        return collect(views.apply(context, FrameLayout(context)))
    }

    @OptIn(ExperimentalGlanceApi::class)
    @Test fun `every glucose widget redraws an open session when the reading becomes outdated`() = runBlocking {
        val now = System.currentTimeMillis()
        SettingsStore(context).update { UserSettings(staleDataMinutes = 10) }
        val widgets = listOf(MohgWatchWidget(), CompactBarWidget(), CombinedWidget(), DashboardWidget(), GlucoseDoseSitesWidget())
        for (widget in widgets) {
            val name = widget.javaClass.simpleName
            GlucoseSyncState.latestReading.value = reading.copy(timestamp = now)
            var redrawn = false
            withTimeout(20_000L) {
                widget.runComposition(context, sizes = listOf(DpSize(180.dp, 180.dp)), state = emptyPreferences()).first { views ->
                    val shown = texts(views)
                    assertTrue("$name: $shown", shown.contains("120") && shown.none { it.contains("teraz") })
                    if (!redrawn) {
                        redrawn = true
                        assertTrue("$name: $shown", shown.none { it.contains("nieaktualne") })
                        GlucoseSyncState.latestReading.value = reading.copy(timestamp = now - 11 * 60_000L)
                        GlucoseWidgetState.reload()
                    }
                    shown.any { it.contains("nieaktualne") }
                }
            }
        }
    }
}
