package com.meteomontana.android.ui.screens.propose

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.Block
import com.meteomontana.android.ui.components.floating.FloatingSheet
import com.meteomontana.android.ui.components.floating.SheetNote
import com.meteomontana.android.ui.components.floating.WideButton
import com.meteomontana.android.ui.components.floating.WideButtonLook
import com.meteomontana.android.ui.components.stoneName
import com.meteomontana.android.ui.screens.FullPage
import com.meteomontana.android.ui.screens.PageCard
import com.meteomontana.android.ui.screens.schools.map.WallEditState
import com.meteomontana.android.ui.theme.Sans

/** Qué foto y qué línea hay abiertas en el editor, y si se está dibujando. */
internal class EditorFocus(face: Int, line: String?) {
    var face by mutableIntStateOf(face)
    var line by mutableStateOf(line)
    var drawing by mutableStateOf(false)
    fun open(editor: StoneFacesEditor, index: Int) {
        face = index
        // Con una sola línea en blanco, se abre ella sola: tener que tocar «Sin nombre» para empezar es un paso de más.
        line = editor.faces.getOrNull(index)?.lines?.singleOrNull()?.takeIf { it.isBlank }?.id
    }
}

/** Una piedra nueva: fotos, líneas, sector, forma y orientación. */
@Composable
internal fun NewStonePage(
    state: ProposalState, step: ProposeStep.Stone, sectors: List<Block>, sending: Sending, onSend: () -> Unit, onSaveOffline: () -> Unit, onLeave: () -> Unit
) {
    val stone = state.stone
    val editor = remember(stone) { NewStoneFaces(stone) }
    val focus = remember(stone) { EditorFocus(0, null).also { it.open(editor, 0) } }
    FullPage(stringResource(R.string.pr_new_stone), onLeave, footer = { EditorFooter(editor, focus, sending, true, onSend, onSaveOffline) }) {
        PageCard { PlaceRow(step.lat, step.lon, state::changePlace) }
        EditorBody(editor, focus)
        StoneKindCard(editor)
        StoneSectorCard(stone, sectors)
        ShapeCard(editor, traced = true, onTrace = state::traceWall)
        StoneAspectPicker(stone, focus.face)
    }
}

/** Editar una piedra que ya existe: corregir sus líneas, añadir más y poner o cambiar fotos. */
@Composable
internal fun EditStonePage(edit: WallEditState, block: Block, sending: Sending, onSend: () -> Unit, onLeave: () -> Unit) {
    val editor = remember(block.id) { EditedStoneFaces(edit) }
    val focus = remember(block.id) {
        val face = edit.faces.indexOfFirst { f -> f.bloques.any { it.existingLineId == edit.openLineId } }.coerceAtLeast(0)
        EditorFocus(face, null).also { f ->
            f.open(editor, face)
            edit.openLineId?.let { id -> edit.faces.getOrNull(face)?.bloques?.firstOrNull { it.existingLineId == id }?.let { f.line = it.id } }
        }
    }
    FullPage(stringResource(R.string.pr_edit_stone, stoneName(block.name)), onLeave, footer = { EditorFooter(editor, focus, sending, edit.changed, onSend) }) {
        EditorBody(editor, focus)
        StoneKindCard(editor)
        ShapeCard(editor, traced = edit.tracedPath != null, onTrace = edit::startTracing)
    }
}

@Composable
private fun ColumnScope.EditorBody(editor: StoneFacesEditor, focus: EditorFocus) {
    val face = focus.face.coerceIn(0, editor.faces.lastIndex.coerceAtLeast(0))
    FacesCard(editor, face, onSelect = { focus.open(editor, it) }, onDraw = { focus.drawing = true })
    LinesCard(editor, face, focus.line) { focus.line = it }
    val current = editor.faces.getOrNull(face)
    if (focus.drawing && current?.photo != null) TopoDrawingPage(
        current.photo, current.lines, first = current.lines.indexOfFirst { it.id == focus.line }.takeIf { it >= 0 } ?: current.lines.indexOfFirst { it.linePath.isEmpty() },
        number = { editor.number(face, it) }, onSave = { editor.setLines(face, it); focus.drawing = false }, onDismiss = { focus.drawing = false }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditorFooter(editor: StoneFacesEditor, focus: EditorFocus, sending: Sending, changed: Boolean, onSend: () -> Unit, onSaveOffline: (() -> Unit)? = null) {
    val problem = editor.problem()
    // Escribiendo, el teclado deja media pantalla: ahí la guía estorba.
    if (WindowInsets.isImeVisible) return
    SendFooter(sending, enabled = changed && problem == null, onSend = onSend, onSaveOffline = onSaveOffline) {
        val face = editor.faces.getOrNull(focus.face)
        if (!changed) SheetNote(stringResource(R.string.pr_no_changes)) else if (problem != null && guideStep(face) == GuideStep.SEND) SheetNote(stringResource(
            when (problem) {
                StoneProblem.NO_LINES -> R.string.pr_problem_no_lines
                StoneProblem.PHOTO_WITHOUT_LINES -> R.string.pr_problem_photo
                StoneProblem.WALL_NOT_TRACED -> R.string.pr_problem_wall
            }
        )) else Guide(guideStep(face))
    }
}

internal enum class GuideStep(val title: Int, val body: Int) {
    PHOTO(R.string.propose_guide_photo_title, R.string.propose_guide_photo_body),
    DATA(R.string.propose_guide_data_title, R.string.propose_guide_data_body),
    DRAW(R.string.propose_guide_draw_title, R.string.propose_guide_draw_body),
    SEND(R.string.propose_guide_send_title, R.string.propose_guide_send_body)
}

/** Lo siguiente que falta en la foto que se está rellenando. */
internal fun guideStep(face: EditorFace?): GuideStep = when {
    face?.photo == null -> GuideStep.PHOTO
    face.lines.isEmpty() || face.lines.any { it.name.isBlank() && it.grade == null } -> GuideStep.DATA
    face.lines.any { it.linePath.size < 2 } -> GuideStep.DRAW
    else -> GuideStep.SEND
}

@Composable
private fun Guide(step: GuideStep) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            GuideStep.entries.forEach { s ->
                Box(Modifier.weight(1f).height(4.dp).background(if (s <= step) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, CircleShape))
            }
        }
        Text(stringResource(step.title) + ". " + stringResource(step.body), color = MaterialTheme.colorScheme.onSurfaceVariant, fontFamily = Sans, fontSize = 13.5.sp, lineHeight = 18.sp)
    }
}

/** Salir con cosas sin enviar: guardarlas en el móvil para seguir otro día, o tirarlas. */
@Composable
internal fun KeepDraftSheet(onKeep: () -> Unit, onDiscard: () -> Unit, onDismiss: () -> Unit) = TwoWaySheet(
    stringResource(R.string.pr_keep_title), stringResource(R.string.pr_keep_note), stringResource(R.string.pr_keep), stringResource(R.string.pr_discard), onKeep, onDiscard, onDismiss
)

/** Al volver a una piedra que se dejó a medias. */
@Composable
internal fun ResumeDraftSheet(onResume: () -> Unit, onDiscard: () -> Unit, onDismiss: () -> Unit) = TwoWaySheet(
    stringResource(R.string.pr_unsent_title), stringResource(R.string.pr_unsent_note), stringResource(R.string.pr_unsent_continue), stringResource(R.string.pr_discard), onResume, onDiscard, onDismiss
)

@Composable
private fun TwoWaySheet(title: String, note: String, yes: String, no: String, onYes: () -> Unit, onNo: () -> Unit, onDismiss: () -> Unit) =
    FloatingSheet(title, onDismiss, footer = {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            WideButton(no, onNo, Modifier.weight(1f), WideButtonLook.Danger)
            WideButton(yes, onYes, Modifier.weight(1.4f))
        }
    }) { SheetNote(note) }
