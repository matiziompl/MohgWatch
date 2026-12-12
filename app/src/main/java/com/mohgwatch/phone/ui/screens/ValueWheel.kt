package com.mohgwatch.phone.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.mohgwatch.phone.data.history.InjectionForm
import com.mohgwatch.phone.util.tr
import kotlin.math.abs
import kotlinx.coroutines.launch

private val ITEM_HEIGHT = 56.dp
private const val VISIBLE_ITEMS = 5

/** One column of a [WheelDialog]: its values (largest on top) and the starting position. */
internal class WheelSpec(val values: List<String>, val initialIndex: Int, val suffix: String? = null)

/** Bolus multiplier in steps of 0,1 (Injection form and Settings → Doses). */
@Composable
internal fun MultiplierWheelDialog(current: String, onDismiss: () -> Unit, title: String? = null, onPick: (String) -> Unit) {
    val values = remember { InjectionForm.stepValues(0.1, MULTIPLIER_MAX) }
    val start = InjectionForm.parseDecimal(current) ?: 1.0
    WheelDialog(title ?: tr("Aktualny mnożnik", "Current multiplier"),
        listOf(WheelSpec(values, InjectionForm.wheelIndex(0.1, MULTIPLIER_MAX, start))), onDismiss) { onPick(values[it[0]]) }
}

private const val MULTIPLIER_MAX = 10.0

/**
 * Scroll wheels: larger values above, smaller below. Tapping the middle value of any column saves the whole
 * choice; tapping another value scrolls it to the middle; tapping outside the dialog cancels.
 */
@Composable
internal fun WheelDialog(title: String, columns: List<WheelSpec>, onDismiss: () -> Unit, onPick: (List<Int>) -> Unit) {
    val states = columns.map { rememberLazyListState(initialFirstVisibleItemIndex = it.initialIndex) }
    val centres = states.map { state ->
        remember(state) {
            derivedStateOf {
                val info = state.layoutInfo
                val middle = (info.viewportStartOffset + info.viewportEndOffset) / 2
                info.visibleItemsInfo.minByOrNull { abs(it.offset + it.size / 2 - middle) }?.index ?: state.firstVisibleItemIndex
            }
        }
    }
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = MaterialTheme.shapes.extraLarge, tonalElevation = 6.dp) {
            Column(Modifier.padding(vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 24.dp))
                Box(Modifier.padding(vertical = 12.dp).width(if (columns.size > 1) 280.dp else 220.dp).height(ITEM_HEIGHT * VISIBLE_ITEMS)) {
                    Box(
                        Modifier.align(Alignment.Center).fillMaxWidth().height(ITEM_HEIGHT).padding(horizontal = 16.dp)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f), RoundedCornerShape(12.dp))
                    )
                    Row(Modifier.fillMaxSize()) {
                        columns.forEachIndexed { column, spec ->
                            WheelColumn(spec, states[column], centres[column].value, Modifier.weight(1f)) {
                                onPick(centres.map { it.value })
                            }
                        }
                    }
                }
                Text(tr("Przewiń i dotknij środkowej wartości, aby ją zapisać.", "Scroll and tap the middle value to save it."),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 24.dp))
            }
        }
    }
}

@Composable
private fun WheelColumn(spec: WheelSpec, state: LazyListState, centre: Int, modifier: Modifier, onPickCentre: () -> Unit) {
    val scope = rememberCoroutineScope()
    val pickHint = tr("Dotknij, aby wybrać", "Tap to choose")
    LazyColumn(
        state = state,
        flingBehavior = rememberSnapFlingBehavior(state, SnapPosition.Center),
        contentPadding = PaddingValues(vertical = ITEM_HEIGHT * (VISIBLE_ITEMS / 2)),
        modifier = modifier.fillMaxHeight()
    ) {
        itemsIndexed(spec.values) { index, value ->
            val distance = abs(index - centre)
            val text = if (spec.suffix != null && distance == 0) "$value ${spec.suffix}" else value
            Text(
                text,
                style = if (distance == 0) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleLarge,
                color = if (distance == 0) MaterialTheme.colorScheme.onSurface
                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = (1f - 0.3f * distance).coerceAtLeast(0.15f)),
                textAlign = TextAlign.Center,
                maxLines = 1,
                modifier = Modifier.fillMaxWidth().height(ITEM_HEIGHT).wrapContentHeight(Alignment.CenterVertically)
                    .clickable { if (index == centre) onPickCentre() else scope.launch { state.animateScrollToItem(index) } }
                    .semantics { if (index == centre) contentDescription = "$text, $pickHint" }
            )
        }
    }
}
