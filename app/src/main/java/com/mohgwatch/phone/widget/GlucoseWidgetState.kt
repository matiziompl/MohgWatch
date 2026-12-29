package com.mohgwatch.phone.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import com.mohgwatch.core.model.GlucoseReading
import com.mohgwatch.core.model.UserSettings
import com.mohgwatch.phone.data.GlucoseHistoryStore
import com.mohgwatch.phone.data.SettingsStore
import com.mohgwatch.phone.data.history.HistoryCsv
import com.mohgwatch.phone.service.GlucoseSyncState
import java.time.Instant
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/** What the glucose widgets draw. A widget stays on screen between redraws, so it shows a clock time, never "now". */
internal data class GlucoseWidgetState(val reading: GlucoseReading?, val settings: UserSettings, val nowMillis: Long) {
    /** Null once the reading is outdated, which also turns off its range colour. */
    val freshReading: GlucoseReading? get() = reading?.takeIf { it.isFreshAt(nowMillis, settings.staleAfterMillis) }

    val timeText: String get() {
        val measured = Instant.ofEpochMilli((reading ?: return "").timestamp).atZone(HistoryCsv.POLAND)
        val today = Instant.ofEpochMilli(nowMillis).atZone(HistoryCsv.POLAND).toLocalDate()
        val time = measured.format(if (measured.toLocalDate() == today) hourMinute else dayAndTime)
        return if (freshReading == null) "$time · nieaktualne" else time
    }

    companion object {
        private val hourMinute = DateTimeFormatter.ofPattern("HH:mm")
        private val dayAndTime = DateTimeFormatter.ofPattern("dd.MM HH:mm")
        private val reloads = MutableStateFlow(0)

        suspend fun load(context: Context): GlucoseWidgetState {
            // Android may redraw a widget in a new process, before the service has loaded anything.
            val reading = GlucoseSyncState.latestReading.value
                ?: if (GlucoseSyncState.isSyncing.value) null else GlucoseHistoryStore(context).lastReading()
            return GlucoseWidgetState(reading, SettingsStore(context).getSettings(), System.currentTimeMillis())
        }

        /** Glance keeps a session open for a while and does not call provideGlance again, so an open one reloads here. */
        @Composable
        fun current(context: Context, initial: GlucoseWidgetState): GlucoseWidgetState {
            val reload by reloads.collectAsState()
            return produceState(initial, reload) { value = load(context) }.value
        }

        fun reload() = reloads.update { it + 1 }
    }
}
