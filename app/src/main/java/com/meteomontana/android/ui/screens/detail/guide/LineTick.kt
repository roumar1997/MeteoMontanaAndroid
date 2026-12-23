package com.meteomontana.android.ui.screens.detail.guide

import com.meteomontana.android.ui.screens.detail.ascent.UnmarkDialog
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.LineSearchHit
import com.meteomontana.android.ui.screens.detail.Center
import com.meteomontana.android.ui.screens.detail.SchoolBlocksViewModel
import com.meteomontana.android.ui.theme.Ok
import com.meteomontana.android.ui.theme.Warn

/** Lo que hace falta para pintar y tocar los ✓ de una lista. */
@Stable
internal class GuideTicks(val done: Set<String>, val projects: Set<String>, val actions: GuideActions, val askUnmark: (LineSearchHit) -> Unit)

/** Los ✓ de la guía; quitar uno pide confirmación. */
@Composable
internal fun rememberTicks(state: SchoolBlocksViewModel.UiState, actions: GuideActions): GuideTicks {
    var unmarking by remember { mutableStateOf<LineSearchHit?>(null) }
    unmarking?.let { h ->
        UnmarkDialog(onConfirm = { unmarking = null; actions.onUnmark(h) }) { unmarking = null }
    }
    return remember(state.doneIds, state.projectIds, actions) { GuideTicks(state.doneIds, state.projectIds, actions) { unmarking = it } }
}

/**
 * ✓ relleno = hecha · ◐ = proyecto · hueco = sin hacer. Tocar una abre la página «Hecho», para apuntarla o corregirla. Mantener pulsado = marcarla o quitarla como proyecto.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun TickButton(h: LineSearchHit, ticks: GuideTicks) {
    val haptics = LocalHapticFeedback.current
    val done = h.lineId in ticks.done
    val project = h.lineId in ticks.projects
    val label = stringResource(if (done) R.string.sguide_done else if (project) R.string.sguide_project else R.string.sguide_mark_done)
    Box(
        Modifier.size(36.dp).clip(CircleShape).background(if (done) Ok else Color.Transparent)
            .border(1.5.dp, if (done) Ok else if (project) Warn else MaterialTheme.colorScheme.outline, CircleShape)
            .combinedClickable(
                onClick = { if (done && !ticks.actions.canEdit(h)) ticks.askUnmark(h) else ticks.actions.onTick(h) },
                onLongClick = {
                    if (!done) {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        ticks.actions.onToggleProject(h, !project)
                    }
                }
            ).semantics { contentDescription = label },
        contentAlignment = Alignment.Center
    ) {
        if (project && !done) Box(Modifier.size(14.dp).clip(CircleShape).border(1.5.dp, Warn, CircleShape)) {
            Box(Modifier.fillMaxHeight().width(7.dp).background(Warn))
        } else Icon(Icons.Outlined.Check, null, Modifier.size(19.dp), tint = if (done) Color.White else MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
