package com.meteomontana.android.ui.screens.schools.map

import com.meteomontana.android.ui.screens.propose.StonePhotoSheet
import com.meteomontana.android.ui.screens.propose.StonePhotosSheet
import com.meteomontana.android.ui.screens.propose.SameStoneSheet
import com.meteomontana.android.ui.screens.propose.MoveTarget
import com.meteomontana.android.ui.screens.propose.FixSheet
import com.meteomontana.android.ui.screens.propose.FixSchoolSheet
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.viewModelScope
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.Block
import com.meteomontana.android.domain.model.School
import com.meteomontana.android.domain.usecase.contributions.ContributionOutcome
import com.meteomontana.android.domain.util.PhotoPlacement
import com.meteomontana.android.ui.components.PhotoLocation
import com.meteomontana.android.ui.components.floating.FloatingSheet
import com.meteomontana.android.ui.components.floating.SheetNote
import com.meteomontana.android.ui.components.readPhotoLocation
import com.meteomontana.android.ui.components.rememberSelectorDeFoto
import com.meteomontana.android.ui.screens.detail.BoulderDraft
import com.meteomontana.android.ui.screens.detail.StoneDraftStore
import com.meteomontana.android.ui.screens.detail.SchoolDetailViewModel
import com.meteomontana.android.ui.screens.detail.tieneContenido
import com.meteomontana.android.ui.screens.propose.KeepDraftSheet
import com.meteomontana.android.ui.screens.propose.NewStonePage
import com.meteomontana.android.ui.screens.propose.PhotoSeed
import com.meteomontana.android.ui.screens.propose.PlaceDetailsSheet
import com.meteomontana.android.ui.screens.propose.PlaceKind
import com.meteomontana.android.ui.screens.propose.ProposalSender
import com.meteomontana.android.ui.screens.propose.ProposalState
import com.meteomontana.android.ui.screens.propose.ProposeChoices
import com.meteomontana.android.ui.screens.propose.ProposeChooseSheet
import com.meteomontana.android.ui.screens.propose.ProposeStep
import com.meteomontana.android.ui.screens.propose.NameSheet
import com.meteomontana.android.ui.screens.propose.SchoolStyleSheet
import com.meteomontana.android.ui.screens.propose.Sending
import com.meteomontana.android.ui.screens.propose.SentSheet
import com.meteomontana.android.ui.screens.propose.SendResult
import com.meteomontana.android.ui.screens.propose.contribution
import com.meteomontana.android.ui.screens.propose.tellSaved
import com.meteomontana.android.ui.screens.schools.rememberLocatedCamera
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

/** «Proponer», entero: cada paso con su hoja o su página. Lo que se hace sobre el mapa lo pinta la barra de colocar. */
@Composable
internal fun ProposalFlow(state: ProposalState, school: School, blocks: List<Block>, viewModel: SchoolDetailViewModel, onEdit: (Block, List<Uri>) -> Unit, onMyProposals: () -> Unit) {
    val context = LocalContext.current
    val sending = remember(viewModel) { Sending(viewModel.viewModelScope) }
    val sender = remember(viewModel) { ProposalSender(viewModel) }
    val drafts = remember(context) { StoneDraftStore(context) }
    var leaving by remember { mutableStateOf(false) }
    // Con foto desde «Aportar» o siguiendo una a medias, se empieza solo: al elegirla ya se dijo lo que se quería.
    LaunchedEffect(school.id) {
        if (state.reopen(drafts::load)) return@LaunchedEffect
        viewModel.takePhotoSeed()?.let { state.startFromPhoto(PhotoSeed(Uri.parse(it.photoUri), it.lat, it.lon, it.aspect).seenFrom(school)) }
        viewModel.draftToOpen?.takeUnless { it.edit }?.let { ref -> viewModel.draftOpened(); drafts.load(ref.id)?.let(state::resume) }
    }
    LaunchedEffect((state.step as? ProposeStep.Sent)?.queued) { if ((state.step as? ProposeStep.Sent)?.queued == false) viewModel.showIfPublished() }
    // El fallo de un paso no puede salir en el siguiente.
    LaunchedEffect(state.step) { sending.error = null }
    val photo = rememberStonePhoto(school, onCancel = { if (state.photos.isNotEmpty()) state.cancelPhoto() }, onPhoto = state::addPhoto)

    val draft = { at: ProposeStep.Stone -> state.stone.toDraft(state.draftId, school, at, state.keptPath) }
    val autosave = { state.unfinished?.let(draft)?.takeIf { it.tieneContenido() }?.let(drafts::save); Unit }
    // Si el móvil cierra la app en segundo plano (una llamada, la cámara), lo hecho sigue ahí. También cambiando el sitio o trazando el muro.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { autosave() }
    // Ni cambiar de pestaña con la barra de abajo: si la escuela se cierra así, no llega a preguntar.
    DisposableEffect(Unit) { onDispose { autosave() } }

    when (val step = state.step) {
        ProposeStep.Choose -> ProposeChooseSheet(
            ProposeChoices(
                onAdd = state::add, drafts = remember(state.step) { drafts.all().filter { it.schoolId == school.id } }, onResume = state::resume, onCorrect = state::correct,
                onMine = { state.close(); onMyProposals() }
            ), state::close
        )
        ProposeStep.Photo -> StonePhotoSheet(photo.camera, photo.gallery, (state::withoutPhoto).takeIf { state.photos.isEmpty() }, state::cancelPhoto)
        ProposeStep.Photos -> StonePhotosSheet(state.photos.map { it.photoUri }, state.photosInUse, state::removePhoto, state::anotherPhoto, { state.withPhotos(blocks) }, state::closePhotos)
        is ProposeStep.Same -> SameStoneSheet(step, onThis = { block ->
            val taken = state.photos.map { it.photoUri }
            state.close()
            onEdit(block, taken)
        }, onAnother = state::itIsAnother, onDismiss = state::changePlace)
        is ProposeStep.Fix -> FixSheet(
            step.block, onMove = { step.block.let { b -> state.move(MoveTarget(b.id, b.name, b.lat, b.lon, b.type.uppercase())) } },
            onLines = { state.close(); onEdit(step.block, emptyList()) }, onName = { state.correctPlaceName(step.block) }, onDismiss = state::correct
        )
        ProposeStep.SchoolFix -> FixSchoolSheet(
            school.name, onMove = { state.move(MoveTarget(null, school.name, school.lat, school.lon, "SCHOOL")) }, onName = state::correctName, onStyle = state::correctStyle,
            onDismiss = state::correct
        )
        is ProposeStep.PlaceName -> NameSheet(stringResource(R.string.pr_fix_place_name), step.block.name, sending, { name ->
            sending.run(state::sent) { sender.send(contribution("BLOCK_NAME_CORRECTION", step.block.lat, step.block.lon, name = name, targetId = step.block.id)) }
        }, state::close)
        is ProposeStep.PlaceDetails -> {
            val request = {
                contribution(if (step.kind == PlaceKind.PARKING) "PARKING" else "SECTOR", step.lat, step.lon, name = state.placeName, notes = state.placeNotes)
            }
            PlaceDetailsSheet(state, step, sending, onSend = { sending.run(state::sent) { sender.send(request()) } })
        }
        is ProposeStep.Stone -> {
            val keep = {
                val d = draft(step)
                tellSaved(context, drafts.save(d), d.faces.any { it.photoUri != null }, onSaved = state::close)
            }
            NewStonePage(
                state, step, remember(blocks) { blocks.filter { it.type == "ZONE" } }, sending,
                onSend = {
                    val id = state.draftId
                    val stone = state.stone
                    sending.run(state::sent) {
                        // Aunque se salga de la escuela mientras se envía: lo enviado no puede quedarse también a medias.
                        withContext(NonCancellable) { sender.sendStone(id, stone, step.lat, step.lon).also { if (it !is SendResult.Failed) drafts.clear(id) } }
                    }
                },
                onKeep = keep,
                onLeave = { if (draft(step).tieneContenido()) leaving = true else state.close() }
            )
            // Al apartarse para ir al mapa: lo guardado no puede ser más viejo que lo que se tenía delante.
            DisposableEffect(Unit) { onDispose { autosave() } }
            if (leaving) KeepDraftSheet(
                onKeep = { leaving = false; keep() },
                onDiscard = { drafts.clear(state.draftId); leaving = false; state.close() }, onDismiss = { leaving = false },
                // Se guarda antes: si el móvil cierra la app con la cámara abierta, lo hecho sigue ahí.
                onBack = { drafts.save(draft(step)); leaving = false; state.backToPhotos() }
            )
        }
        ProposeStep.SchoolName -> NameSheet(stringResource(R.string.pr_fix_name), school.name, sending, { name ->
            sending.run(state::sent) { sender.send(contribution("SCHOOL_NAME_CORRECTION", school.lat, school.lon, name = name)) }
        }, state::close)
        ProposeStep.SchoolStyle -> SchoolStyleSheet(school.style, sending, { style ->
            sending.run(state::sent) { sender.send(contribution("SCHOOL_STYLE_CORRECTION", school.lat, school.lon, discipline = style)) }
        }, state::close)
        is ProposeStep.Sent -> SentSheet(step.queued, ContributionOutcome.publishedDirectly, state::close, (state::another).takeIf { step.stone }) { state.close(); onMyProposals() }
        else -> Unit
    }
}

/** Lo que hace el botón de la barra al mover algo de sitio. */
@Composable
internal fun rememberMoveSender(state: ProposalState, viewModel: SchoolDetailViewModel): Pair<Sending, () -> Unit> {
    val sending = remember(viewModel) { Sending(viewModel.viewModelScope) }
    val sender = remember(viewModel) { ProposalSender(viewModel) }
    LaunchedEffect((state.step as? ProposeStep.Move)?.target) { sending.error = null }
    return sending to {
        (state.step as? ProposeStep.Move)?.let { s ->
            sending.run(state::sent) {
                sender.send(contribution("POSITION_CORRECTION", s.target.lat, s.target.lon, name = s.target.name, newLat = s.lat, newLon = s.lon, targetId = s.target.id))
            }
        }
    }
}

private class StonePhoto(val camera: () -> Unit, val gallery: () -> Unit)

/** Una foto hecha en esta escuela. Si no dice dónde se hizo, o fue lejos, vale igual: el punto se pone a mano. */
@Composable
private fun rememberStonePhoto(school: School, onCancel: () -> Unit, onPhoto: (PhotoSeed) -> Unit): StonePhoto {
    val context = LocalContext.current
    var problem by remember { mutableStateOf<String?>(null) }
    fun use(uri: Uri, where: PhotoLocation?) {
        onPhoto(PhotoSeed(uri, where?.lat, where?.lon, PhotoPlacement.aspectFromCameraDirection(where?.cameraDegrees)).seenFrom(school))
    }
    val pick = rememberSelectorDeFoto(onError = { problem = context.getString(R.string.pr_photo_unreadable) }) { uri -> if (uri != null) use(uri, readPhotoLocation(context, uri)) }
    val shoot = rememberLocatedCamera(onPhoto = ::use, onCancel = onCancel, onFailed = {})
    problem?.let { text -> FloatingSheet(stringResource(R.string.pr_photo_bad), { problem = null }) { SheetNote(text) } }
    return StonePhoto(shoot, pick)
}

private fun BoulderDraft.toDraft(id: String, school: School, at: ProposeStep.Stone, path: List<Pair<Double, Double>>) = StoneDraftStore.Draft(
    id = id, schoolId = school.id, schoolName = school.name, lat = at.lat, lon = at.lon, name = name, discipline = discipline, geometry = geometry,
    direction = direction, sectorBlockId = sectorBlockId, orientation = orientation, path = path, faces = faces, savedAt = System.currentTimeMillis(), photo = tour.resumeAt
)
