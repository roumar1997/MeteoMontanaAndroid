package com.meteomontana.android.ui.screens.schools.map

import com.meteomontana.android.ui.screens.detail.ascent.rememberAscentSlot
import com.meteomontana.android.domain.usecase.journal.StoneDiary
import androidx.compose.ui.res.stringResource
import com.meteomontana.android.domain.usecase.contributions.ContributionOutcome
import com.meteomontana.android.ui.components.floating.FloatingSheet
import com.meteomontana.android.ui.components.floating.SheetNote
import com.meteomontana.android.ui.screens.propose.EditStonePage
import com.meteomontana.android.ui.screens.propose.KeepDraftSheet
import com.meteomontana.android.ui.screens.propose.ProposalSender
import com.meteomontana.android.ui.screens.propose.ResumeDraftSheet
import com.meteomontana.android.ui.screens.propose.SendResult
import com.meteomontana.android.ui.screens.propose.Sending
import com.meteomontana.android.ui.screens.propose.SentSheet
import com.meteomontana.android.ui.screens.propose.contribution
import com.meteomontana.android.ui.screens.propose.tellSaved
import com.meteomontana.android.ui.screens.detail.ascent.AscentHost
import com.meteomontana.android.ui.screens.detail.ascent.PendingAscent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.Block
import com.meteomontana.android.domain.model.BlockLine
import com.meteomontana.android.domain.model.School
import com.meteomontana.android.domain.util.isStone
import com.meteomontana.android.ui.screens.share.ShareSender
import com.meteomontana.android.ui.screens.share.StoneSharePage
import com.meteomontana.android.ui.screens.detail.stone.StoneHost
import com.meteomontana.android.ui.screens.detail.stone.StoneJournal
import com.meteomontana.android.ui.screens.detail.stone.StonePage
import com.meteomontana.android.ui.screens.detail.stone.StonePlace
import com.meteomontana.android.domain.util.StoneFilter
import com.meteomontana.android.ui.screens.detail.EditBlockDraftStore
import com.meteomontana.android.ui.screens.detail.SchoolDetailViewModel
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
    val context = LocalContext.current
    OpenRequestedStone(state, blocks, viewModel)
    OpenEditDraft(state, blocks, viewModel)
    RestoreOpened(state, blocks)
    val ascent = rememberAscentSlot()
    var sent by remember { mutableStateOf<Boolean?>(null) }
    var failed by remember { mutableStateOf(false) }
    // Cambios que se quedaron a medias la última vez que se cerró el editor sin enviar.
    var draft by remember { mutableStateOf<EditBlockDraftStore.Draft?>(null) }

    state.stone?.let { opened ->
        // Al editarla o cambiarla de sector la escuela se recarga: la ficha abierta enseña lo nuevo.
        val block = blocks.firstOrNull { it.id == opened.id } ?: opened
        OpenStone(
            state, block, blocks, school, todayScore, filter, viewModel, onTick = ascent::open, onDraft = { draft = it },
            onSector = { result -> if (result is SendResult.Failed) failed = true else sent = result is SendResult.Queued }
        )
    }
    ascent.current(blocks)?.let { AscentHost(it, viewModel, ascent::close) }

    // El editor y el aviso del borrador son dos ventanas: a la vez, una taparía a la otra.
    val pending = draft
    if (pending != null) ResumeDraftSheet(
        onResume = { state.edit.resume(pending); draft = null }, onDiscard = { EditBlockDraftStore.clear(context, pending.blockId); draft = null },
        onDismiss = { draft = null; state.closeEdit() }
    ) else if (!state.edit.tracing) state.edit.target?.let { block -> StoneEditor(state, block, school, viewModel) { sent = it } }
    LaunchedEffect(sent) { if (sent == false) viewModel.showIfPublished() }
    sent?.let { queued -> SentSheet(queued, ContributionOutcome.publishedDirectly, { sent = null }) { sent = null; onMyProposals() } }
    if (failed) FloatingSheet(stringResource(R.string.pr_not_sent), { failed = false }) { SheetNote(stringResource(R.string.pr_send_error)) }
}

/** Si Android cerró la app (la cámara, otra app), vuelve a abrir la piedra o el editor que había en cuanto llegan las piedras. */
@Composable
private fun RestoreOpened(state: SchoolMapState, blocks: List<Block>) {
    val context = LocalContext.current
    LaunchedEffect(blocks) { state.reopen(blocks) { EditBlockDraftStore.load(context, it) } }
}

/** Los cambios de una piedra que se dejaron a medias y se quieren seguir, desde «Mis propuestas». */
@Composable
private fun OpenEditDraft(state: SchoolMapState, blocks: List<Block>, viewModel: SchoolDetailViewModel) {
    val context = LocalContext.current
    val settled by viewModel.settled.collectAsStateWithLifecycle()
    LaunchedEffect(blocks, settled) {
        val id = viewModel.draftToOpen?.takeIf { it.edit }?.id ?: return@LaunchedEffect
        val block = blocks.firstOrNull { it.id == id }
        if (block == null && !settled) return@LaunchedEffect
        viewModel.draftOpened()
        if (block == null) viewModel.requestedNotFound() else state.editStone(block, emptyList(), EditBlockDraftStore.load(context, id))
    }
}

/** Piedras pedidas desde fuera (feed, diario, buscador, enlaces): por piedra o por vía. El id manda; el nombre es el respaldo. */
@Composable
private fun OpenRequestedStone(state: SchoolMapState, blocks: List<Block>, viewModel: SchoolDetailViewModel) {
    val blockId by viewModel.autoOpenBlockId.collectAsStateWithLifecycle()
    val settled by viewModel.settled.collectAsStateWithLifecycle()
    LaunchedEffect(blocks, blockId, settled) {
        val id = blockId?.takeIf { it.isNotBlank() } ?: return@LaunchedEffect
        val target = blocks.firstOrNull { it.id == id } ?: return@LaunchedEffect if (settled) viewModel.requestedNotFound() else Unit
        // Un parking o un sector no tienen ficha entera: se va a ellos en el mapa.
        if (target.isStone) state.stone = target else viewModel.focusBlock(target.id)
        viewModel.consumeAutoOpenBlock()
    }
    val lineName by viewModel.autoOpenVia.collectAsStateWithLifecycle()
    val lineId by viewModel.autoOpenViaId.collectAsStateWithLifecycle()
    LaunchedEffect(blocks, lineName, lineId, settled) {
        val id = lineId?.takeIf { it.isNotBlank() }
        val name = lineName?.takeIf { it.isNotBlank() }
        val byId = id?.let { blocks.firstOrNull { b -> b.lines.any { it.id == id } } }
        val target = byId
            ?: name?.let { n -> blocks.firstOrNull { b -> b.lines.any { it.name.equals(n, ignoreCase = true) } } }
            ?: name?.let { n -> blocks.firstOrNull { it.name.equals(n, ignoreCase = true) } }
            ?: return@LaunchedEffect if (settled && (id != null || name != null)) viewModel.requestedNotFound() else Unit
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
    onSector: (SendResult) -> Unit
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
        StoneJournal(StoneDiary.matchedLineIds(block, doneKeys), StoneDiary.matchedLineIds(block, projectKeys), StoneDiary.lastAscents(block, entries))
    }
    val matching = remember(block, filter) { if (filter.picksLines) block.lines.filter { filter.matches(block, it) }.map { it.id }.toSet() else null }
    var sharing by remember { mutableStateOf<StoneToShare?>(null) }
    val close = { state.stone = null; state.stoneLine = null }
    val host = StoneHost(
        onClose = close,
        onSchool = close,
        onShowOnMap = { close(); viewModel.focusBlock(block.id) },
        onTick = { line, index ->
            val done = line.id in journal.done
            onTick(PendingAscent(block, line, index, school.name, sector, wasProject = line.id in journal.projects, entry = journal.ascents[line.id].takeIf { done }, done = done))
        },
        onProject = { line, index, on -> scope.launch { viewModel.toggleProject(block, line, index, school.name, sector, markProject = on) } },
        onRate = { lineId, stars -> (if (stars > 0) viewModel.rateLine(block.id, lineId, stars) else viewModel.unrateLine(block.id, lineId)).getOrNull() },
        onShare = { line -> sharing = StoneToShare(line) },
        onEdit = { line ->
            // El editor sustituye a la ficha; si quedó algo a medias la última vez, se pregunta.
            state.edit.openFor(block, line?.id)
            close()
            EditBlockDraftStore.load(context, block.id)?.let(onDraft)
        },
        onAssignSector = if (sectors.isEmpty()) null else { sectorId ->
            close()
            scope.launch {
                onSector(ProposalSender(viewModel).send(contribution("ASSIGN_SECTOR", block.lat, block.lon, name = block.name, targetId = block.id).copy(sectorBlockId = sectorId)))
            }
        }
    )
    StonePage(block, StonePlace(school.name, sector, school.rockType?.takeIf { it.isNotBlank() }), journal, sectors, state.stoneLine, matching, host)
    sharing?.let { StoneSharePage(block, it.line, school.name, sector, todayScore, ShareSender.Me(journal.done)) { sharing = null } }
}

/** Qué se comparte: una línea o, con null, la piedra entera. */
private class StoneToShare(val line: BlockLine?)

/** Editar la piedra. Se esconde mientras se traza el muro en el mapa: lo editado vive en [SchoolMapState.edit]. */
@Composable
private fun StoneEditor(state: SchoolMapState, block: Block, school: School, viewModel: SchoolDetailViewModel, onSent: (queued: Boolean) -> Unit) {
    val context = LocalContext.current
    val edit = state.edit
    val sending = remember(block.id) { Sending(viewModel.viewModelScope) }
    val sender = remember(viewModel) { ProposalSender(viewModel) }
    var leaving by remember { mutableStateOf(false) }
    val save = {
        EditBlockDraftStore.save(
            context,
            EditBlockDraftStore.Draft(
                block.id, edit.faces, System.currentTimeMillis(), edit.geometry, edit.direction, edit.tracedPath, edit.discipline, school.id, school.name, block.name,
                edit.base, edit.clientKey
            )
        )
    }
    val keep = { tellSaved(context, save(), edit.faces.any { it.newPhotoUri != null }) { state.closeEdit() } }
    EditStonePage(
        edit, block, sending, onLeave = { if (edit.changed) leaving = true else state.closeEdit() },
        onSend = {
            sending.run({ queued -> state.closeEdit(); onSent(queued) }) {
                // Aunque se salga de la escuela mientras se envía: lo enviado no puede quedarse también a medias.
                withContext(NonCancellable) { sender.sendEdit(block, edit).also { if (it !is SendResult.Failed) EditBlockDraftStore.clear(context, block.id) } }
            }
        },
        onKeep = keep
    )
    // Si el móvil cierra la app en segundo plano, o se sale con la barra de abajo sin pasar por la flecha, lo hecho sigue ahí.
    val current by rememberUpdatedState(save)
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { if (edit.changed) current() }
    DisposableEffect(block.id) { onDispose { if (edit.target?.id == block.id && edit.changed) current() } }
    if (leaving) KeepDraftSheet(
        onKeep = { leaving = false; keep() },
        onDiscard = { EditBlockDraftStore.clear(context, block.id); leaving = false; state.closeEdit() }, onDismiss = { leaving = false }
    )
}
