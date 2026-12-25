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
import com.meteomontana.android.domain.util.Geo
import com.meteomontana.android.domain.util.PhotoPlacement
import com.meteomontana.android.ui.components.PhotoLocation
import com.meteomontana.android.ui.components.floating.FloatingSheet
import com.meteomontana.android.ui.components.floating.SheetNote
import com.meteomontana.android.ui.components.readPhotoLocation
import com.meteomontana.android.ui.components.rememberSelectorDeFoto
import com.meteomontana.android.ui.screens.detail.BoulderDraftStore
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
import com.meteomontana.android.ui.screens.propose.contribution
import com.meteomontana.android.ui.screens.schools.rememberLocatedCamera

/** «Proponer», entero: cada paso con su hoja o su página. Lo que se hace sobre el mapa lo pinta la barra de colocar. */
@Composable
internal fun ProposalFlow(state: ProposalState, school: School, blocks: List<Block>, viewModel: SchoolDetailViewModel, onEdit: (Block, List<Uri>) -> Unit, onMyProposals: () -> Unit) {
    val context = LocalContext.current
    val sending = remember(viewModel) { Sending(viewModel.viewModelScope) }
    val sender = remember(viewModel, context) { ProposalSender(viewModel, context) }
    val drafts = remember(context) { BoulderDraftStore(context) }
    var draft by remember(school.id) { mutableStateOf(drafts.load(school.id)) }
    var leaving by remember { mutableStateOf(false) }
    // Con foto desde «Aportar», se empieza solo: al elegirla ya se dijo lo que se quería.
    LaunchedEffect(school.id) { viewModel.takePhotoSeed()?.let { state.startFromPhoto(PhotoSeed(Uri.parse(it.photoUri), it.lat, it.lon, it.aspect)) } }
    LaunchedEffect((state.step as? ProposeStep.Sent)?.queued) { if ((state.step as? ProposeStep.Sent)?.queued == false) viewModel.showIfPublished() }
    // El fallo de un paso no puede salir en el siguiente.
    LaunchedEffect(state.step) { sending.error = null }
    val photo = rememberStonePhoto(school, state::addPhoto)

    when (val step = state.step) {
        ProposeStep.Choose -> ProposeChooseSheet(
            ProposeChoices(
                onAdd = state::add, onResume = draft?.let { d -> { state.resume(d) } }, onCorrect = state::correct
            ), state::close
        )
        ProposeStep.Photo -> StonePhotoSheet(photo.camera, photo.gallery, (state::withoutPhoto).takeIf { state.photos.isEmpty() }, state::cancelPhoto)
        ProposeStep.Photos -> StonePhotosSheet(state.photos.map { it.photoUri }, state::removePhoto, state::anotherPhoto, state::withPhotos, state::closePhotos)
        is ProposeStep.Same -> SameStoneSheet(step, onThis = { block ->
            val taken = state.stone.faces.mapNotNull { it.photoUri }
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
            PlaceDetailsSheet(
                state, step, sending, onSend = { sending.run(state::sent) { sender.send(request()) } },
                onSaveOffline = { sending.run(state::sent) { sender.saveForLater(request()) } }
            )
        }
        is ProposeStep.Stone -> {
            val done = { queued: Boolean -> drafts.clear(school.id); draft = null; state.sent(queued) }
            NewStonePage(
                state, step, remember(blocks) { blocks.filter { it.type == "ZONE" } }, sending,
                onSend = { sending.run(done) { sender.sendStone(state.stone, step.lat, step.lon) } },
                onSaveOffline = { sending.run(done) { sender.saveStoneForLater(state.stone, step.lat, step.lon) } },
                onLeave = { if (state.stone.toDraft(school.id, step).tieneContenido()) leaving = true else state.close() }
            )
            // Si el móvil cierra la app en segundo plano (una llamada, la cámara), lo hecho sigue ahí.
            LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
                state.stone.toDraft(school.id, step).takeIf { it.tieneContenido() }?.let { drafts.save(it); draft = it }
            }
            // Ni cambiar de pestaña con la barra de abajo: si la escuela se cierra así, no llega a preguntar.
            DisposableEffect(Unit) { onDispose {
                (state.step as? ProposeStep.Stone)?.let { at -> state.stone.toDraft(school.id, at).takeIf { it.tieneContenido() }?.let(drafts::save) }
            } }
            if (leaving) KeepDraftSheet(
                onKeep = { state.stone.toDraft(school.id, step).let { drafts.save(it); draft = it }; leaving = false; state.close() },
                onDiscard = { drafts.clear(school.id); draft = null; leaving = false; state.close() }, onDismiss = { leaving = false }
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
    val context = LocalContext.current
    val sending = remember(viewModel) { Sending(viewModel.viewModelScope) }
    val sender = remember(viewModel, context) { ProposalSender(viewModel, context) }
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

/** Una foto hecha en esta escuela. Si no dice dónde se hizo, vale igual: el punto se pone a mano. */
@Composable
private fun rememberStonePhoto(school: School, onPhoto: (PhotoSeed) -> Unit): StonePhoto {
    val context = LocalContext.current
    var problem by remember { mutableStateOf<String?>(null) }
    fun use(uri: Uri, where: PhotoLocation?) {
        val km = where?.let { Geo.haversineKm(it.lat, it.lon, school.lat, school.lon) }
        // La piedra se coloca donde se hizo la foto: una de otro sitio acabaría a kilómetros de aquí.
        if (km != null && km > PhotoPlacement.RADIO_ESCUELA_KM) problem = context.getString(R.string.blocks_section_photo_far, km.toInt().toString(), school.name)
        else onPhoto(PhotoSeed(uri, where?.lat, where?.lon, PhotoPlacement.aspectFromCameraDirection(where?.cameraDegrees)))
    }
    val pick = rememberSelectorDeFoto(onError = { problem = context.getString(R.string.pr_photo_unreadable) }) { uri -> if (uri != null) use(uri, readPhotoLocation(context, uri)) }
    val shoot = rememberLocatedCamera(onPhoto = ::use)
    problem?.let { text -> FloatingSheet(stringResource(R.string.pr_photo_bad), { problem = null }) { SheetNote(text) } }
    return StonePhoto(shoot, pick)
}

private fun com.meteomontana.android.ui.screens.detail.BoulderDraft.toDraft(schoolId: String, at: ProposeStep.Stone) = BoulderDraftStore.Draft(
    schoolId = schoolId, lat = at.lat, lon = at.lon, name = name, discipline = discipline, geometry = geometry, direction = direction,
    sectorBlockId = sectorBlockId, orientation = orientation, path = path, faces = faces, savedAt = System.currentTimeMillis(), photo = tour.resumeAt
)
