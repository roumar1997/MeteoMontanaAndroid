package com.meteomontana.android.ui.screens.propose

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.input.pointer.pointerInput
import com.meteomontana.android.ui.components.LocalSheetInsets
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import com.meteomontana.android.ui.components.floating.floatingCard
import com.meteomontana.android.ui.icons.CumbreIcons
import com.meteomontana.android.ui.theme.onSoftTerraColor
import com.meteomontana.android.ui.theme.softTerraColor
import com.meteomontana.android.util.CatalogLabels
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meteomontana.android.R
import com.meteomontana.android.domain.util.StoneStage
import com.meteomontana.android.domain.util.StoneTour
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.ui.platform.LocalFocusManager
import com.meteomontana.android.domain.model.Block
import com.meteomontana.android.ui.components.floating.FloatingSheet
import com.meteomontana.android.ui.components.floating.SheetNote
import com.meteomontana.android.ui.components.floating.WideButton
import com.meteomontana.android.ui.components.floating.WideButtonLook
import com.meteomontana.android.ui.components.stoneName
import com.meteomontana.android.ui.screens.FloatingPage
import com.meteomontana.android.ui.screens.PageCard
import com.meteomontana.android.ui.screens.schools.map.WallEditState
import com.meteomontana.android.ui.theme.Sans

/** Una piedra nueva: foto a foto, sus líneas y su dibujo; al final, cómo quedará con todo lo demás. */
@Composable
internal fun NewStonePage(
    state: ProposalState, step: ProposeStep.Stone, sectors: List<Block>, sending: Sending, onSend: () -> Unit, onKeep: () -> Unit, onLeave: () -> Unit
) {
    val stone = state.stone
    val editor = remember(stone) { NewStoneFaces(stone) }
    // El recorrido vive con la piedra: ir al mapa a cambiar el sitio y volver no lo empieza otra vez.
    val focus = remember(stone) { EditorFocus(stone.tour) { stone.tour = it }.also { it.askFirst(editor) } }
    EditorWindows(editor, focus, stringResource(R.string.pr_the_lines), onKeep, onLeave) {
        EditorPage(stringResource(R.string.pr_review_new), onLeave, onKeep.takeUnless { sending.busy }, footer = { EditorFooter(editor, focus, sending, true, onSend) }) {
            // Lo primero: debajo de las fotos y las líneas no se veía y se olvidaba.
            val facts = listOfNotNull(
                kindLabel(editor), sectors.firstOrNull { it.id == stone.sectorBlockId }?.name?.trim(), stone.orientation?.let { CatalogLabels.aspect(it) } ?: stringResource(R.string.pp_no_aspect), shapeLabel(editor)
            )
            MoreCard(stringResource(R.string.pp_more), facts, mustOpen = editor.problem() == StoneProblem.WALL_NOT_TRACED) {
                StoneKindCard(editor)
                StoneSectorCard(stone, sectors, state.sectorGuessed, state::pickSector)
                StoneAspectPicker(stone, focus.face)
                ShapeCard(editor, traced = true, onTrace = state::traceWall)
            }
            FacesCard(editor, focus)
            LinesCard(editor, focus)
            PageCard { PlaceRow(step.lat, step.lon, state::changePlace) }
        }
    }
}

/** Editar una piedra que ya existe: corregir sus líneas, añadir más y poner o cambiar fotos. Se entra por el repaso, salvo con fotos nuevas. */
@Composable
internal fun EditStonePage(edit: WallEditState, block: Block, sending: Sending, onSend: () -> Unit, onKeep: () -> Unit, onLeave: () -> Unit) {
    val editor = remember(block.id) { EditedStoneFaces(edit) }
    val focus = remember(block.id) {
        val face = edit.faces.indexOfFirst { f -> f.bloques.any { it.existingLineId == edit.openLineId } }.coerceAtLeast(0).let { byLine -> edit.photo?.takeIf { it in edit.faces.indices } ?: byLine }
        val start = edit.takeNewPhoto()?.let { StoneTour.start(edit.faces.size, it) } ?: StoneTour(photo = face)
        EditorFocus(start) { edit.photo = it.photo }.also { it.askFirst(editor) }
    }
    val name = stringResource(R.string.pr_edit_stone, stoneName(block.name))
    val keep = onKeep.takeIf { edit.changed && !sending.busy }
    EditorWindows(editor, focus, stoneName(block.name), keep, onLeave) {
        EditorPage(if (edit.changed) stringResource(R.string.pr_review_edit) else name, onLeave, keep, footer = { EditorFooter(editor, focus, sending, edit.changed, onSend) }) {
            MoreCard(stringResource(R.string.pp_more_edit), listOf(kindLabel(editor), shapeLabel(editor)), mustOpen = editor.problem() == StoneProblem.WALL_NOT_TRACED) {
                StoneKindCard(editor)
                ShapeCard(editor, traced = edit.tracedPath != null, onTrace = edit::startTracing)
            }
            FacesCard(editor, focus)
            LinesCard(editor, focus)
        }
    }
}

/** Página del editor, dentro de la escuela: la barra de pestañas sigue a la vista. [onKeep] la deja a medias; null = no hay nada que guardar. */
@Composable
internal fun EditorPage(title: String, onLeave: () -> Unit, onKeep: (() -> Unit)?, footer: @Composable () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val bars = LocalSheetInsets.current
    BackHandler(onBack = onLeave)
    // El toque que no es de nadie no puede llegar al mapa de debajo.
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).pointerInput(Unit) {}.padding(top = bars.top, bottom = bars.bottom)) {
        FloatingPage(title, onLeave, actions = { onKeep?.let { KeepButton(it) } }, footer = footer, content = content)
    }
}

/** Suave, para no confundirlo con «Enviar». */
@Composable
private fun KeepButton(onClick: () -> Unit) = Text(
    stringResource(R.string.pr_keep),
    Modifier.padding(end = 6.dp).clip(CircleShape).background(softTerraColor()).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp, vertical = 11.dp),
    color = onSoftTerraColor(), style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
)

/** Lo que toca: las líneas de una foto, dibujarlas encima o el repaso. */
@Composable
private fun EditorWindows(editor: StoneFacesEditor, focus: EditorFocus, title: String, onKeep: (() -> Unit)?, onLeave: () -> Unit, review: @Composable () -> Unit) {
    val keyboard = LocalFocusManager.current
    // Al pasar de escribir a dibujar (o a otra foto) el teclado se quedaba puesto y la foto salía diminuta.
    LaunchedEffect(focus.stage, focus.face) { keyboard.clearFocus() }
    if (focus.stage == StoneStage.REVIEW) return review()
    val shown = if (editor.faces.size > 1) stringResource(R.string.pr_photo_of, focus.face + 1, editor.faces.size) else title
    // Cada foto empieza por arriba.
    key(focus.face) { PhotoLinesPage(editor, focus, shown, onKeep) { if (!focus.back(editor)) onLeave() } }
    if (focus.stage == StoneStage.DRAW) LinesPage(editor, focus, shown)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditorFooter(editor: StoneFacesEditor, focus: EditorFocus, sending: Sending, changed: Boolean, onSend: () -> Unit) {
    val problem = editor.problem()
    // Escribiendo, el teclado deja media pantalla: ahí la guía estorba.
    if (WindowInsets.isImeVisible) return
    SendFooter(sending, enabled = changed && problem == null, onSend = onSend) {
        val face = editor.faces.getOrNull(focus.face)
        if (!changed) SheetNote(stringResource(R.string.pr_no_changes)) else if (problem != null) SheetNote(stringResource(
            when (problem) {
                StoneProblem.NO_LINES -> R.string.pr_problem_no_lines
                StoneProblem.PHOTO_WITHOUT_LINES -> R.string.pr_problem_photo
                StoneProblem.WALL_NOT_TRACED -> R.string.pr_problem_wall
            }
        // Con todo puesto, al repasar solo hace falta «Enviar»: la guía se comía media pantalla.
        )) else {
            // Se puede enviar sin dibujar, pero sabiéndolo.
            val undrawn = undrawnNote(editor)
            if (undrawn != null && editor.faces.size > 1) SheetNote(undrawn) else guideStep(face).takeIf { it != GuideStep.SEND }?.let { Guide(it) }
        }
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

/** Lo que no son fotos ni líneas, recogido en una fila que dice cómo está. Se abre sola si ahí falta algo para poder enviar. */
@Composable
private fun MoreCard(title: String, facts: List<String>, mustOpen: Boolean, content: @Composable () -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    val shown = open || mustOpen
    Row(
        Modifier.fillMaxWidth().floatingCard().clickable(role = Role.Button) { open = !open }.padding(14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, color = MaterialTheme.colorScheme.onBackground, style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 19.sp))
            Text(facts.joinToString(" · "), color = MaterialTheme.colorScheme.onSurfaceVariant, style = TextStyle(fontFamily = Sans, fontSize = 13.sp, lineHeight = 17.sp))
        }
        Icon(if (shown) CumbreIcons.ChevronUp else CumbreIcons.ChevronDown, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (shown) content()
}

@Composable
private fun kindLabel(editor: StoneFacesEditor) = stringResource(if (editor.discipline == "ROUTE") R.string.pr_style_route else R.string.pr_style_boulder)

@Composable
private fun shapeLabel(editor: StoneFacesEditor) = stringResource(if (editor.isWall) R.string.pr_shape_wall else R.string.pr_shape_stone)

/** Salir con cosas sin enviar: guardarlas en el móvil para seguir otro día, o tirarlas. [onBack] = volver a las fotos, si la piedra es nueva. */
@Composable
internal fun KeepDraftSheet(onKeep: () -> Unit, onDiscard: () -> Unit, onDismiss: () -> Unit, onBack: (() -> Unit)? = null) = TwoWaySheet(
    stringResource(if (onBack != null) R.string.pr_back_title else R.string.pr_keep_title), stringResource(if (onBack != null) R.string.pr_back_note else R.string.pr_keep_note),
    stringResource(R.string.pr_keep), stringResource(R.string.pr_discard), onKeep, onDiscard, onDismiss, onBack
)

/** Al volver a una piedra que se dejó a medias. */
@Composable
internal fun ResumeDraftSheet(onResume: () -> Unit, onDiscard: () -> Unit, onDismiss: () -> Unit) = TwoWaySheet(
    stringResource(R.string.pr_unsent_title), stringResource(R.string.pr_unsent_note), stringResource(R.string.pr_unsent_continue), stringResource(R.string.pr_discard), onResume, onDiscard, onDismiss
)

@Composable
private fun TwoWaySheet(title: String, note: String, yes: String, no: String, onYes: () -> Unit, onNo: () -> Unit, onDismiss: () -> Unit, onBack: (() -> Unit)? = null) =
    FloatingSheet(title, onDismiss, footer = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            onBack?.let { WideButton(stringResource(R.string.pr_back_to_photos), it, Modifier.fillMaxWidth(), icon = CumbreIcons.ChevronLeft) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                WideButton(no, onNo, Modifier.weight(1f), WideButtonLook.Danger)
                WideButton(yes, onYes, Modifier.weight(1.4f), if (onBack != null) WideButtonLook.Soft else WideButtonLook.Primary)
            }
        }
    }) { SheetNote(note) }
