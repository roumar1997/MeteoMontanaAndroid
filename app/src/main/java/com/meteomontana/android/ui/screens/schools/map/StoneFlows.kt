package com.meteomontana.android.ui.screens.schools.map

import com.meteomontana.android.ui.screens.detail.ascent.AscentHost
import com.meteomontana.android.ui.screens.detail.ascent.PendingAscent
import com.meteomontana.android.ui.screens.detail.ascent.ascentsByLine
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.Block
import com.meteomontana.android.domain.model.BlockLine
import com.meteomontana.android.domain.model.School
import com.meteomontana.android.domain.util.isStone
import com.meteomontana.android.ui.screens.share.StoneSharePage
import com.meteomontana.android.ui.screens.detail.stone.StoneHost
import com.meteomontana.android.ui.screens.detail.stone.StoneJournal
import com.meteomontana.android.ui.screens.detail.stone.StonePage
import com.meteomontana.android.ui.screens.detail.stone.StonePlace
import com.meteomontana.android.domain.util.StoneFilter
import com.meteomontana.android.ui.screens.detail.CumbreSuccessDialog
import com.meteomontana.android.ui.screens.detail.AddLinesFlow
import com.meteomontana.android.ui.screens.detail.EditBlockDraftStore
import com.meteomontana.android.ui.screens.detail.EditLineFlow
import com.meteomontana.android.ui.screens.detail.SchoolDetailViewModel
import com.meteomontana.android.ui.screens.detail.initialEditFaces
import com.meteomontana.android.ui.screens.detail.matchedLineIds
import com.meteomontana.android.util.AppText
import kotlinx.coroutines.launch

/**
 * Todo lo que se abre a partir de una PIEDRA: su ficha, «Hecho», añadir o corregir vías y el aviso de propuesta enviada.
 * No depende del mapa: la guía, el buscador y los enlaces de fuera abren la ficha igual, en cuanto hay piedras.
 */
@Composable
internal fun StoneFlows(
    state: SchoolMapState,
    blocks: List<Block>,
    school: School,
    todayScore: Int?,
    filter: StoneFilter,
    viewModel: SchoolDetailViewModel,
    onMyProposals: () -> Unit
) {
    OpenRequestedStone(state, blocks, viewModel)
    var pendingTick by remember { mutableStateOf<PendingAscent?>(null) }
    var successMessage by remember { mutableStateOf<String?>(null) }
    // Cambios que se quedaron a medias la última vez que se cerró el editor sin enviar.
    var draft by remember { mutableStateOf<EditBlockDraftStore.Draft?>(null) }

    state.stone?.let { block ->
        OpenStone(state, block, blocks, school, todayScore, filter, viewModel, onTick = { pendingTick = it }, onDraft = { draft = it }, onMessage = { successMessage = it })
    }
    pendingTick?.let { pt -> AscentHost(pt, viewModel) { pendingTick = null } }

    draft?.let { DraftDialog(state.edit, it) { draft = null } }
    // El editor y el aviso del borrador son dos ventanas: a la vez, una taparía a la otra.
    if (draft == null && !state.edit.tracing) {
        state.edit.target?.let { block -> StoneEditor(state, block, viewModel) { successMessage = submitSuccessText() } }
    }
    state.edit.editingLine?.let { (block, line) ->
        val close = { state.edit.editingLine = null; state.stone = null }
        EditLineFlow(block = block, line = line, viewModel = viewModel, onDismiss = close, onSuccess = { close(); successMessage = submitSuccessText() })
    }
    if (successMessage != null) {
        CumbreSuccessDialog(onClose = { successMessage = null }, onMyProposals = { successMessage = null; onMyProposals() })
    }
}

/** Piedras pedidas desde fuera (feed, diario, buscador, enlaces): por piedra o por vía. El id manda; el nombre es el respaldo. */
@Composable
private fun OpenRequestedStone(state: SchoolMapState, blocks: List<Block>, viewModel: SchoolDetailViewModel) {
    val blockId by viewModel.autoOpenBlockId.collectAsStateWithLifecycle()
    LaunchedEffect(blocks, blockId) {
        val target = blockId?.takeIf { it.isNotBlank() }?.let { id -> blocks.firstOrNull { it.id == id } } ?: return@LaunchedEffect
        // Un parking o un sector no tienen ficha entera: se va a ellos en el mapa.
        if (target.isStone) state.stone = target else viewModel.focusBlock(target.id)
        viewModel.consumeAutoOpenBlock()
    }
    val lineName by viewModel.autoOpenVia.collectAsStateWithLifecycle()
    val lineId by viewModel.autoOpenViaId.collectAsStateWithLifecycle()
    LaunchedEffect(blocks, lineName, lineId) {
        val id = lineId?.takeIf { it.isNotBlank() }
        val name = lineName?.takeIf { it.isNotBlank() }
        val byId = id?.let { blocks.firstOrNull { b -> b.lines.any { it.id == id } } }
        val target = byId
            ?: name?.let { n -> blocks.firstOrNull { b -> b.lines.any { it.name.equals(n, ignoreCase = true) } } }
            ?: name?.let { n -> blocks.firstOrNull { it.name.equals(n, ignoreCase = true) } }
            ?: return@LaunchedEffect
        state.stoneLine = target.lines.firstOrNull { it.id == id }?.id ?: target.lines.firstOrNull { it.name.equals(name, ignoreCase = true) }?.id
        state.stone = target
        viewModel.consumeAutoOpenVia()
    }
}

@Composable
private fun OpenStone(
    state: SchoolMapState,
    block: Block,
    blocks: List<Block>,
    school: School,
    todayScore: Int?,
    filter: StoneFilter,
    viewModel: SchoolDetailViewModel,
    onTick: (PendingAscent) -> Unit,
    onDraft: (EditBlockDraftStore.Draft) -> Unit,
    onMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = viewModel.viewModelScope
    val sectors = remember(blocks) { blocks.filter { it.type == "ZONE" } }
    val sector = sectors.firstOrNull { it.id == block.sectorBlockId }?.name?.trim()
    // Lo hecho y lo que está en proyecto, según el diario (y lo que espera a tener conexión).
    val doneKeys by viewModel.doneViaKeys.collectAsStateWithLifecycle()
    val projectKeys by viewModel.projectViaKeys.collectAsStateWithLifecycle()
    val entries by viewModel.myJournal.collectAsStateWithLifecycle()
    val journal = remember(block, doneKeys, projectKeys, entries) {
        StoneJournal(matchedLineIds(block, doneKeys), matchedLineIds(block, projectKeys), ascentsByLine(block, entries))
    }
    val matching = remember(block, filter) { if (filter.picksLines) block.lines.filter { filter.matches(block, it) }.map { it.id }.toSet() else null }
    var sharing by remember { mutableStateOf<StoneToShare?>(null) }
    val close = { state.stone = null; state.stoneLine = null }
    val host = StoneHost(
        onClose = close,
        onSchool = close,
        onShowOnMap = { close(); viewModel.focusBlock(block.id) },
        onTick = { line, index, done ->
            // Marcar abre siempre la página «Hecho», y tocar una hecha, la misma para corregirla; quitar va directo, que ya se ha preguntado.
            if (done) onTick(PendingAscent(
                block, line, index, school.name, sector, wasProject = line.id in journal.projects, entry = journal.ascents[line.id].takeIf { line.id in journal.done }
            ))
            else scope.launch { viewModel.toggleLine(block, line, index, school.name, sector, markDone = false) }
        },
        onProject = { line, index, on -> scope.launch { viewModel.toggleProject(block, line, index, school.name, sector, markProject = on) } },
        onRate = { lineId, stars -> (if (stars > 0) viewModel.rateLine(block.id, lineId, stars) else viewModel.unrateLine(block.id, lineId)).getOrNull() },
        onShare = { line -> sharing = StoneToShare(line) },
        onEdit = {
            // El editor sustituye a la ficha; si quedó algo a medias la última vez, se pregunta.
            state.edit.openFor(block)
            close()
            EditBlockDraftStore.load(context, block.id)?.let(onDraft)
        },
        onAssignSector = if (sectors.isEmpty()) null else { sectorId ->
            close()
            scope.launch {
                val r = viewModel.submitAssignSectorContribution(block.id, block.lat, block.lon, sectorId)
                onMessage(if (r.isSuccess) submitSuccessText() else AppText.get(R.string.school_map_v3_no_se_pudo_enviar_la, r.exceptionOrNull()?.message ?: "error"))
            }
        }
    )
    StonePage(block, StonePlace(school.name, sector, school.rockType?.takeIf { it.isNotBlank() }), journal, sectors, state.stoneLine, matching, host)
    sharing?.let { StoneSharePage(block, it.line, school.name, sector, todayScore, journal.done) { sharing = null } }
}

/** Qué se comparte: una línea o, con null, la piedra entera. */
private class StoneToShare(val line: BlockLine?)

/** «Tienes cambios sin enviar»: seguir con ellos o tirarlos. */
@Composable
private fun DraftDialog(edit: WallEditState, draft: EditBlockDraftStore.Draft, onClose: () -> Unit) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.school_map_v2_tienes_cambios_sin_enviar)) },
        text = { Text(stringResource(R.string.school_map_dejaste_esta_piedra_a)) },
        confirmButton = {
            TextButton(onClick = {
                // Del borrador solo salen las vías y las fotos del móvil. La foto ya subida se coge siempre de la piedra
                // de ahora: la guardada es una dirección firmada que caduca en una hora y saldría en negro.
                val current = edit.target?.let(::initialEditFaces).orEmpty()
                edit.faces = draft.faces.mapIndexed { i, face -> face.copy(existingPhotoPath = current.getOrNull(i)?.existingPhotoPath) }
                onClose()
            }) { Text(stringResource(R.string.school_map_v2_continuar_editando)) }
        },
        dismissButton = {
            TextButton(onClick = { EditBlockDraftStore.clear(context, draft.blockId); onClose() }) { Text(stringResource(R.string.school_map_v2_descartar_2)) }
        }
    )
}

/** Añadir vías o editar la piedra. Se esconde mientras se traza el muro en el mapa: lo editado vive en [SchoolMapState.edit]. */
@Composable
private fun StoneEditor(state: SchoolMapState, block: Block, viewModel: SchoolDetailViewModel, onSent: () -> Unit) {
    val context = LocalContext.current
    val edit = state.edit
    var askToSave by remember { mutableStateOf(false) }
    val close = { edit.target = null; state.stone = null }
    AddLinesFlow(
        block = block,
        viewModel = viewModel,
        faces = edit.faces,
        onFacesChange = { edit.faces = it },
        selectedFace = edit.selectedFace,
        onSelectedFaceChange = { edit.selectedFace = it },
        geometry = edit.geometry,
        onGeometryChange = { edit.geometry = it },
        direction = edit.direction,
        onDirectionChange = { edit.direction = it },
        tracedPath = edit.tracedPath,
        onTraceWall = { edit.startTracing(); state.stone = null },
        onDismiss = { if (EditBlockDraftStore.tieneContenido(edit.faces)) askToSave = true else close() },
        onSuccess = { EditBlockDraftStore.clear(context, block.id); close(); onSent() }
    )
    if (!askToSave) return
    AlertDialog(
        onDismissRequest = { askToSave = false },
        title = { Text(stringResource(R.string.school_map_guardar_para_terminar_luego)) },
        text = { Text(stringResource(R.string.school_map_se_queda_guardado_en)) },
        confirmButton = {
            TextButton(onClick = { EditBlockDraftStore.save(context, block.id, edit.faces); askToSave = false; close() }) {
                Text(stringResource(R.string.school_map_v2_guardar))
            }
        },
        dismissButton = {
            TextButton(onClick = { EditBlockDraftStore.clear(context, block.id); askToSave = false; close() }) {
                Text(stringResource(R.string.school_map_v2_descartar))
            }
        }
    )
}

/** Texto tras enviar: las personas de confianza publican directo; el resto espera revisión. */
internal fun submitSuccessText(): String = AppText.get(
    if (com.meteomontana.android.domain.usecase.contributions.ContributionOutcome.publishedDirectly) R.string.school_map_v3_publicado_de_confianza
    else R.string.school_map_v3_propuesta_enviada_un_admin_la
)
