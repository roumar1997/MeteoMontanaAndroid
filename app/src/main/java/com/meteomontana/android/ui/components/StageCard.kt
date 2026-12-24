package com.meteomontana.android.ui.components

import com.meteomontana.android.ui.icons.CumbreIcons
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.meteomontana.android.R

/** Cuánto enseña la tarjeta de hoy: solo el veredicto, también las horas, o además el porqué. */
enum class TodayStage { FOLDED, HOURS, FULL }

private val DRAG_TO_CHANGE = 26.dp

/** Arrastrar arriba o abajo cambia de tamaño; tocar pliega y despliega. */
@Composable
internal fun Modifier.stageGestures(stage: TodayStage, onStage: (TodayStage) -> Unit): Modifier {
    val now by rememberUpdatedState(stage)
    var dragged by remember { mutableFloatStateOf(0f) }
    val threshold = with(LocalDensity.current) { DRAG_TO_CHANGE.toPx() }
    return this
        .draggable(
            rememberDraggableState { dragged += it }, Orientation.Vertical,
            onDragStarted = { dragged = 0f },
            onDragStopped = {
                val next = now.ordinal + if (dragged < -threshold) 1 else if (dragged > threshold) -1 else 0
                onStage(TodayStage.entries[next.coerceIn(0, TodayStage.entries.lastIndex)])
            }
        )
        .clickable { onStage(if (now == TodayStage.FOLDED) TodayStage.HOURS else TodayStage.FOLDED) }
}

/** El asa de la tarjeta. */
@Composable
internal fun StageGrip(modifier: Modifier = Modifier) = Box(
    modifier.padding(top = 6.dp).size(width = 32.dp, height = 4.dp).clip(CircleShape).background(MaterialTheme.colorScheme.outline)
)

/** Menos y más, para quien no arrastra. */
@Composable
internal fun StageArrows(stage: TodayStage, onStage: (TodayStage) -> Unit) = Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    if (stage != TodayStage.FOLDED) StageArrow(CumbreIcons.ChevronDown, stringResource(R.string.fl_card_less)) { onStage(TodayStage.entries[stage.ordinal - 1]) }
    if (stage != TodayStage.FULL) StageArrow(CumbreIcons.ChevronUp, stringResource(R.string.fl_card_more)) { onStage(TodayStage.entries[stage.ordinal + 1]) }
}

@Composable
internal fun StageArrow(icon: ImageVector, description: String, onClick: () -> Unit) {
    Box(
        Modifier.size(36.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surface).clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Icon(icon, description, tint = MaterialTheme.colorScheme.onBackground, modifier = Modifier.size(21.dp)) }
}

