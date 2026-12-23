package com.meteomontana.android.ui.screens.schools.map

import android.net.Uri
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.School
import com.meteomontana.android.domain.util.Geo
import com.meteomontana.android.domain.util.PhotoPlacement
import com.meteomontana.android.ui.components.PhotoLocation
import com.meteomontana.android.ui.components.readPhotoLocation
import com.meteomontana.android.ui.components.rememberSelectorDeFoto
import com.meteomontana.android.ui.screens.detail.BoulderDraftStore
import com.meteomontana.android.ui.screens.detail.CorrectionGhost
import com.meteomontana.android.ui.screens.detail.PhotoSeed
import com.meteomontana.android.ui.screens.detail.ProposeContributionFlow
import com.meteomontana.android.ui.screens.detail.SchoolDetailViewModel
import com.meteomontana.android.ui.screens.schools.PhotoSourceSheet
import com.meteomontana.android.ui.screens.schools.rememberLocatedCamera

/** La foto con la que se propone una piedra: la que llega desde «Aportar» o la que se elige aquí. */
@Stable
private class ProposalPhoto(initial: PhotoSeed?) {
    var seed by mutableStateOf(initial)
    var choosing by mutableStateOf(false)
    /** Por qué no vale la foto elegida. Va en un aviso que para: explica por qué no se ha creado nada. */
    var problem by mutableStateOf<String?>(null)
}

/** «Proponer»: el flujo entero, con su foto y su borrador. El mapa y él se hablan por [ProposalMapBridge]. */
@Composable
internal fun ProposalFlow(bridge: ProposalMapBridge, school: School, viewModel: SchoolDetailViewModel, onMyProposals: () -> Unit) {
    val context = LocalContext.current
    val photo = remember(school.id) {
        ProposalPhoto(viewModel.takePhotoSeed()?.let { PhotoSeed(photoUri = Uri.parse(it.photoUri), lat = it.lat, lon = it.lon, aspect = it.aspect) })
    }
    val drafts = remember(context) { BoulderDraftStore(context) }
    var draft by remember(school.id) { mutableStateOf(drafts.load(school.id)) }
    PhotoPicker(photo, school)
    // Con foto, el flujo se abre solo: al elegirla ya se dijo lo que se quería.
    LaunchedEffect(photo.seed) { if (photo.seed != null) bridge.proposeOpen = true }
    if (!bridge.proposeOpen) return
    ProposeContributionFlow(
        schoolName      = school.name,
        schoolStyle     = school.style,
        schoolId        = school.id,
        photoSeed       = photo.seed,
        onPickBoulderFromPhoto = { photo.choosing = true },
        onPhotoSeedConsumed = { photo.seed = null },
        borrador = draft,
        onGuardarBorrador = { d -> d.copy(schoolId = school.id).let { drafts.save(it); draft = it } },
        onBorrarBorrador = { drafts.clear(school.id); draft = null },
        onPhotoConfirmChange = { punto, aceptar, mover ->
            bridge.photoConfirm = punto
            bridge.photoAccept = aceptar
            bridge.photoMove = mover
            // El marcador fantasma es lo que hace visible DÓNDE cae.
            bridge.correctionGhost = punto?.let {
                CorrectionGhost(
                    originalId = "__FOTO__", newLat = it.first, newLon = it.second)
            }
        },
        schoolLat       = school.lat,
        schoolLon       = school.lon,
        waitingForTap   = bridge.waitingMapTap,
        onStartWaitingTap = { bridge.waitingMapTap = true },
        onMapTap        = { cb -> bridge.mapTapCallback = cb },
        onMarkerTapForCorrection = { cb -> bridge.markerTapForCorrection = cb },
        onCorrectionModeChange = { bridge.correctionMode = it },
        onGhostMarkerChange = { bridge.correctionGhost = it },
        onCorrectionTargetChange = { bridge.correctionTargetName = it },
        onAcceptCorrection = { cb -> bridge.acceptCorrectionCallback = cb },
        onWallTracingChange = { bridge.wallTracing = it },
        onWallPreviewChange = { bridge.wallPreview = it },
        onWallUndo = { cb -> bridge.wallUndoCallback = cb },
        onWallDone = { cb -> bridge.wallDoneCallback = cb },
        onDismiss       = { bridge.reset() },
        onMyProposals   = onMyProposals,
        viewModel       = viewModel
    )
}

@Composable
private fun PhotoPicker(photo: ProposalPhoto, school: School) {
    val context = LocalContext.current
    fun use(uri: Uri, where: PhotoLocation?) {
        val km = where?.let { Geo.haversineKm(it.lat, it.lon, school.lat, school.lon) }
        when {
            where == null || km == null -> photo.problem = context.getString(R.string.photo_no_coords)
            // La piedra se coloca donde se hizo la foto: una de otro sitio acabaría a kilómetros de aquí.
            km > PhotoPlacement.RADIO_ESCUELA_KM -> photo.problem = context.getString(R.string.blocks_section_photo_far, km.toInt(), school.name)
            else -> photo.seed = PhotoSeed(photoUri = uri, lat = where.lat, lon = where.lon, aspect = where.cameraDegrees?.let { PhotoPlacement.aspectFromCameraDirection(it) })
        }
    }
    val pick = rememberSelectorDeFoto { uri -> if (uri != null) use(uri, readPhotoLocation(context, uri)) }
    // Sin GPS al hacerla aquí, se parte del centro de la escuela y el punto se ajusta en el mapa.
    val shoot = rememberLocatedCamera(onPhoto = { uri, where -> use(uri, where ?: PhotoLocation(school.lat, school.lon, null)) })
    if (photo.choosing) {
        PhotoSourceSheet(
            onDismiss = { photo.choosing = false },
            onCamera = { photo.choosing = false; shoot() },
            onGallery = { photo.choosing = false; pick() }
        )
    }
    photo.problem?.let { text ->
        AlertDialog(
            onDismissRequest = { photo.problem = null },
            title = { Text(stringResource(R.string.blocks_section_v2_no_se_puede_usar_esa)) },
            text = { Text(text) },
            confirmButton = { TextButton(onClick = { photo.problem = null }) { Text(stringResource(R.string.blocks_section_v2_entendido)) } }
        )
    }
}
