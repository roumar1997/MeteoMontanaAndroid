package com.meteomontana.android.ui.screens.propose

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meteomontana.android.R
import com.meteomontana.android.ui.components.stoneName
import com.meteomontana.android.domain.model.Block
import com.meteomontana.android.domain.model.School
import com.meteomontana.android.domain.model.UserLocation
import com.meteomontana.android.domain.util.StonePlace
import com.meteomontana.android.ui.components.floating.Floating
import com.meteomontana.android.ui.components.floating.FloatingRoundButton
import com.meteomontana.android.ui.components.floating.WideButton
import com.meteomontana.android.ui.components.floating.WideButtonLook
import com.meteomontana.android.ui.components.floating.floatingCard
import com.meteomontana.android.ui.screens.schools.map.WallEditState
import com.meteomontana.android.ui.icons.CumbreIcons
import com.meteomontana.android.ui.theme.Sans
import com.meteomontana.android.ui.theme.Serif

/** Lo que dice la barra de colocar y lo que se puede hacer desde ella. */
internal class PlacingStep(
    val title: String, val note: String, val next: String?, val canGoOn: Boolean, val onNext: () -> Unit, val onCancel: () -> Unit,
    val onUndo: (() -> Unit)? = null, val other: Pair<String, () -> Unit>? = null, val busy: Boolean = false, val error: String? = null,
    /** Llevar la punta a donde está la persona. */
    val onLocate: (() -> Unit)? = null
)

/** La tarjeta de abajo mientras se señala algo en el mapa: qué tocar, cancelar y seguir. El mapa se ve entero. */
@Composable
internal fun PlacingBar(step: PlacingStep, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxWidth().padding(horizontal = Floating.Side).floatingCard().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    step.title, color = MaterialTheme.colorScheme.onBackground,
                    style = TextStyle(fontFamily = Serif, fontWeight = FontWeight.Bold, fontSize = 17.sp, lineHeight = 21.sp)
                )
                Text(
                    step.error ?: step.note, color = if (step.error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    style = TextStyle(fontFamily = Sans, fontSize = 13.5.sp, lineHeight = 18.sp)
                )
            }
            step.onLocate?.let { FloatingRoundButton(CumbreIcons.Location, stringResource(R.string.fl_my_location), it) }
            step.onUndo?.let { FloatingRoundButton(CumbreIcons.Undo, stringResource(R.string.pr_undo), it) }
        }
        step.other?.let { (label, go) -> WideButton(label, go, Modifier.fillMaxWidth(), WideButtonLook.Soft, icon = CumbreIcons.Pencil) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            WideButton(stringResource(R.string.common_cancel), step.onCancel, Modifier.weight(1f), WideButtonLook.Soft, enabled = !step.busy)
            if (step.next != null) WideButton(
                if (step.busy) stringResource(R.string.pr_sending) else step.next, step.onNext, Modifier.weight(1.4f), enabled = step.canGoOn && !step.busy
            )
        }
    }
}

/** Trazar el muro de una piedra que ya existe. */
@Composable
internal fun wallEditStep(edit: WallEditState) = PlacingStep(
    title = stringResource(R.string.pr_trace_title), note = tracedPoints(edit.preview.size), next = stringResource(R.string.pr_done),
    canGoOn = edit.preview.size >= 2, onNext = edit::finishTracing, onCancel = edit::cancelTracing,
    onUndo = (edit::undoPoint).takeIf { edit.preview.isNotEmpty() }
)

@Composable
private fun tracedPoints(count: Int) =
    if (count < 2) stringResource(R.string.pr_trace_note) else pluralStringResource(R.plurals.pr_points, count, count)

/** Lo que toca hacer en el mapa en este paso de la propuesta; null si el paso no es del mapa. */
@Composable
internal fun placingStep(state: ProposalState, blocks: List<Block>, school: School, user: UserLocation?, sending: Sending, onSendMove: () -> Unit): PlacingStep? = when (val s = state.step) {
    is ProposeStep.Place -> PlacingStep(
        title = stringResource(
            when {
                s.kind == PlaceKind.STONE -> R.string.pr_place_stone
                s.kind == PlaceKind.PARKING -> R.string.pr_place_parking
                else -> R.string.pr_place_sector
            }
        ),
        note = if (!s.close) stringResource(R.string.pr_zoom_in) else when (val at = state.photoPlace.takeIf { s.kind == PlaceKind.STONE }) {
            null -> stringResource(R.string.pr_place_note)
            PhotoPlace.Here -> stringResource(R.string.pp_place_photo_here)
            PhotoPlace.Unknown -> stringResource(R.string.pp_place_photo_unknown)
            is PhotoPlace.Far -> stringResource(R.string.pp_place_photo_far, at.km.toString(), school.name)
        },
        // Desde lejos la punta tapa medio valle: el mismo botón acerca, en vez de quedarse apagado.
        next = stringResource(if (s.close) R.string.pr_go_on else R.string.pr_closer), canGoOn = s.lat != null,
        onNext = { if (s.close) state.confirmPlace(blocks) else state.comeCloser() }, onCancel = state::cancelPlacing, onLocate = user?.let { { state.goTo(it.lat, it.lon) } }
    )
    ProposeStep.PickTarget -> PlacingStep(
        stringResource(R.string.pr_pick_title), stringResource(R.string.pr_pick_note), next = null, canGoOn = false, onNext = {}, onCancel = state::close,
        other = stringResource(R.string.pr_pick_school) to state::correctSchool
    )
    is ProposeStep.Move -> {
        val name = if (s.target.id == null) stringResource(R.string.pr_the_school) else if (s.target.type == "BLOCK") stoneName(s.target.name) else s.target.name.trim()
        val meters = s.lat?.let { lat -> s.lon?.let { StonePlace.meters(s.target.lat, s.target.lon, lat, it) } }
        PlacingStep(
            title = stringResource(R.string.pr_move_title, name),
            note = meters?.let { stringResource(R.string.pr_moved, it) } ?: stringResource(R.string.pr_move_note),
            next = stringResource(R.string.pr_send), canGoOn = meters != null, onNext = onSendMove, onCancel = state::close,
            busy = sending.busy, error = sending.error, onLocate = user?.let { { state.goTo(it.lat, it.lon) } }
        )
    }
    is ProposeStep.TraceWall -> PlacingStep(
        title = stringResource(R.string.pr_trace_title), note = tracedPoints(state.stone.path.size), next = stringResource(R.string.pr_done),
        canGoOn = state.stone.path.size >= 2, onNext = state::finishWall, onCancel = state::cancelWall,
        onUndo = (state::undoWallPoint).takeIf { state.stone.path.isNotEmpty() }
    )
    else -> null
}
