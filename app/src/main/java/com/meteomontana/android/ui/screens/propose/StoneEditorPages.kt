package com.meteomontana.android.ui.screens.propose

import com.meteomontana.android.ui.screens.detail.BoulderBloqueForm
import androidx.compose.runtime.Stable
import android.net.Uri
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
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.LaunchedEffect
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
@Stable
internal class EditorFocus(face: Int, target: String?, drawing: Boolean) {
    var face by mutableIntStateOf(face)
        private set
    /** La línea con su hoja de datos abierta. */
    var line by mutableStateOf<String?>(null)
    /** La que se dibuja; null = la primera sin dibujar. */
    var target by mutableStateOf(target)
        private set
    var drawing by mutableStateOf(drawing)
        private set
    /** Recién añadida: si se cierra sin poner nada, no se queda. */
    private var fresh: String? = null

    fun open(index: Int) { face = index; line = null; target = null }

    fun addLine(editor: StoneFacesEditor) {
        val added = BoulderBloqueForm()
        editor.setLines(face, editor.faces[face].lines + added)
        fresh = added.id
        line = added.id
    }

    fun closeLine(editor: StoneFacesEditor) {
        val lines = editor.faces.getOrNull(face)?.lines.orEmpty()
        // «Listo» en la única línea sin rellenar vale: es «aquí hay algo».
        if (lines.size > 1 && lines.any { it.id == fresh && it.id == line && it.isBlank }) editor.setLines(face, lines.filter { it.id != fresh })
        fresh = null
        line = null
    }

    fun draw(lineId: String?) { line = null; fresh = null; target = lineId; drawing = true }
    fun review() { line = null; drawing = false }

    /** Otra foto: se añade ya con ella puesta y se pasa a sus líneas, empezando por los datos de la primera. */
    fun addPhoto(editor: StoneFacesEditor, photo: Uri, aspect: String?) {
        // Si alguna estaba sin foto, es la suya.
        val empty = editor.faces.indexOfFirst { it.photo == null }
        if (empty < 0) editor.addFace()
        val at = if (empty < 0) editor.faces.lastIndex else empty
        editor.setPhoto(at, photo, aspect)
        open(at)
        drawing = true
        askFirst(editor)
    }

    /** Con una sola línea en blanco, se abre ella sola: primero los datos y luego el dibujo. */
    fun askFirst(editor: StoneFacesEditor) { if (drawing) line = editor.faces.getOrNull(face)?.lines?.singleOrNull()?.takeIf { it.isBlank }?.id }
}

/** Una piedra nueva: primero sus líneas sobre la foto y, al repasar, cómo quedará con todo lo demás. */
@Composable
internal fun NewStonePage(
    state: ProposalState, step: ProposeStep.Stone, sectors: List<Block>, sending: Sending, onSend: () -> Unit, onSaveOffline: () -> Unit, onLeave: () -> Unit
) {
    val stone = state.stone
    val editor = remember(stone) { NewStoneFaces(stone) }
    // Al volver del mapa ya tiene líneas: se sigue en el repaso, que es de donde se fue.
    val focus = remember(stone) {
        EditorFocus(0, null, drawing = stone.faces.first().photoUri != null && stone.faces.all { f -> f.bloques.all { it.isBlank } }).also { it.askFirst(editor) }
    }
    FullPage(stringResource(R.string.pr_review_new), onLeave, footer = { EditorFooter(editor, focus, sending, true, onSend, onSaveOffline) }) {
        FacesCard(editor, focus)
        LinesCard(editor, focus)
        PageCard { PlaceRow(step.lat, step.lon, state::changePlace) }
        StoneSectorCard(stone, sectors, state.sectorGuessed, state::pickSector)
        StoneAspectPicker(stone, focus.face)
        StoneKindCard(editor)
        ShapeCard(editor, traced = true, onTrace = state::traceWall)
    }
    EditorWindows(editor, focus, stringResource(R.string.pr_the_lines))
}

/** Editar una piedra que ya existe: corregir sus líneas, añadir más y poner o cambiar fotos. */
@Composable
internal fun EditStonePage(edit: WallEditState, block: Block, sending: Sending, onSend: () -> Unit, onLeave: () -> Unit) {
    val editor = remember(block.id) { EditedStoneFaces(edit) }
    val focus = remember(block.id) {
        val face = edit.openFace ?: edit.faces.indexOfFirst { f -> f.bloques.any { it.existingLineId == edit.openLineId } }.coerceAtLeast(0)
        val line = edit.faces.getOrNull(face)?.bloques?.firstOrNull { edit.openLineId != null && it.existingLineId == edit.openLineId }
        EditorFocus(face, line?.id, drawing = edit.faces.getOrNull(face)?.photoModel != null && !edit.changedShape).also { it.askFirst(editor) }
    }
    val name = stringResource(R.string.pr_edit_stone, stoneName(block.name))
    FullPage(if (edit.changed) stringResource(R.string.pr_review_edit) else name, onLeave, footer = { EditorFooter(editor, focus, sending, edit.changed, onSend) }) {
        FacesCard(editor, focus)
        LinesCard(editor, focus)
        StoneKindCard(editor)
        ShapeCard(editor, traced = edit.tracedPath != null, onTrace = edit::startTracing)
    }
    EditorWindows(editor, focus, stoneName(block.name))
}

/** Lo que se abre encima del repaso: dibujar y los datos de una línea. */
@Composable
private fun EditorWindows(editor: StoneFacesEditor, focus: EditorFocus, title: String) {
    // La hoja espera a que la página de dibujar esté puesta: abiertas a la vez, quedaría debajo y no se vería.
    var settled by remember { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(focus.drawing) { withFrameNanos {}; settled = focus.drawing }
    if (focus.drawing) LinesPage(editor, focus, title)
    if (settled == focus.drawing) OpenLineSheet(editor, focus)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditorFooter(editor: StoneFacesEditor, focus: EditorFocus, sending: Sending, changed: Boolean, onSend: () -> Unit, onSaveOffline: (() -> Unit)? = null) {
    val problem = editor.problem()
    // Escribiendo, el teclado deja media pantalla: ahí la guía estorba.
    if (WindowInsets.isImeVisible) return
    SendFooter(sending, enabled = changed && problem == null, onSend = onSend, onSaveOffline = onSaveOffline) {
        val face = editor.faces.getOrNull(focus.face)
        if (!changed) SheetNote(stringResource(R.string.pr_no_changes)) else if (problem != null && (problem == StoneProblem.WALL_NOT_TRACED || guideStep(face) == GuideStep.SEND)) SheetNote(stringResource(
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
