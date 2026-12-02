package com.mohgwatch.phone.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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

/**
 * Scroll wheel for the bolus multiplier in steps of 0,1: larger values above, smaller below.
 * Tapping the middle value picks it; tapping another one scrolls it to the middle; outside the dialog cancels.
 */
@Composable
internal fun MultiplierWheelDialog(current: String, onDismiss: () -> Unit, title: String? = null, onPick: (String) -> Unit) {
    val values = InjectionForm.MULTIPLIER_WHEEL
    val state = rememberLazyListState(initialFirstVisibleItemIndex = InjectionForm.wheelIndex(current))
    val scope = rememberCoroutineScope()
    val centre by remember {
        derivedStateOf {
            val info = state.layoutInfo
            val middle = (info.viewportStartOffset + info.viewportEndOffset) / 2
            info.visibleItemsInfo.minByOrNull { abs(it.offset + it.size / 2 - middle) }?.index ?: state.firstVisibleItemIndex
        }
    }
    val pickHint = tr("Dotknij, aby wybrać", "Tap to choose")

    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = MaterialTheme.shapes.extraLarge, tonalElevation = 6.dp) {
            Column(Modifier.padding(vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(title ?: tr("Aktualny mnożnik", "Current multiplier"), style = MaterialTheme.typography.titleMedium)
                Box(Modifier.padding(vertical = 12.dp).width(220.dp).height(ITEM_HEIGHT * VISIBLE_ITEMS)) {
                    Box(
                        Modifier.align(Alignment.Center).fillMaxWidth().height(ITEM_HEIGHT).padding(horizontal = 24.dp)
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f), RoundedCornerShape(12.dp))
                    )
                    LazyColumn(
                        state = state,
                        flingBehavior = rememberSnapFlingBehavior(state, SnapPosition.Center),
                        contentPadding = PaddingValues(vertical = ITEM_HEIGHT * (VISIBLE_ITEMS / 2)),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        itemsIndexed(values) { index, value ->
                            val distance = abs(index - centre)
                            Text(
                                value,
                                style = if (distance == 0) MaterialTheme.typography.headlineLarge else MaterialTheme.typography.headlineSmall,
                                color = if (distance == 0) MaterialTheme.colorScheme.onSurface
                                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = (1f - 0.3f * distance).coerceAtLeast(0.15f)),
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth().height(ITEM_HEIGHT).wrapContentHeight(Alignment.CenterVertically)
                                    .clickable {
                                        if (index == centre) onPick(value) else scope.launch { state.animateScrollToItem(index) }
                                    }
                                    .semantics { if (index == centre) contentDescription = "$value, $pickHint" }
                            )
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
