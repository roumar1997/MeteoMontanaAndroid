package com.meteomontana.android.ui.screens.propose

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meteomontana.android.R
import com.meteomontana.android.data.api.dto.ContributionRequest
import com.meteomontana.android.data.outbox.QueuedEditFace
import com.meteomontana.android.data.outbox.QueuedFace
import com.meteomontana.android.data.outbox.copyPhotoToOutbox
import com.meteomontana.android.data.outbox.toQueued
import com.meteomontana.android.domain.model.Block
import com.meteomontana.android.domain.model.FileRef
import com.meteomontana.android.ui.components.floating.WideButton
import com.meteomontana.android.ui.components.floating.WideButtonLook
import com.meteomontana.android.ui.screens.detail.BoulderDraft
import com.meteomontana.android.ui.screens.detail.EditFace
import com.meteomontana.android.ui.screens.detail.SchoolDetailViewModel
import com.meteomontana.android.ui.screens.detail.buildOrientationsJson
import com.meteomontana.android.ui.screens.detail.toPathJson
import com.meteomontana.android.ui.screens.schools.map.WallEditState
import com.meteomontana.android.ui.theme.Sans
import com.meteomontana.android.util.AppText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Cómo ha acabado un envío. */
internal sealed interface SendResult {
    data object Sent : SendResult
    /** Guardado en el móvil: saldrá solo cuando haya cobertura. */
    data object Queued : SendResult
    data class Failed(val message: String = AppText.get(R.string.pr_send_error)) : SendResult
}

/** Un envío en marcha: mientras dura no se repite, y si falla se dice y no se pierde nada de lo escrito. */
@Stable
internal class Sending(private val scope: CoroutineScope) {
    var busy by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)

    fun run(onDone: (queued: Boolean) -> Unit, send: suspend () -> SendResult) {
        if (busy) return
        busy = true; error = null
        scope.launch {
            val result = runCatching { send() }.getOrElse { SendResult.Failed() }
            busy = false
            when (result) {
                SendResult.Sent -> onDone(false)
                SendResult.Queued -> onDone(true)
                is SendResult.Failed -> error = result.message
            }
        }
    }
}

/** Enviar y, si ha fallado, por qué; con [onSaveOffline], la salida de guardarlo para cuando haya cobertura. */
@Composable
internal fun SendFooter(sending: Sending, enabled: Boolean, onSend: () -> Unit, onSaveOffline: (() -> Unit)? = null, above: (@Composable () -> Unit)? = null) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        above?.invoke()
        sending.error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontFamily = Sans, fontSize = 13.5.sp, lineHeight = 18.sp) }
        if (sending.error != null && onSaveOffline != null) WideButton(
            stringResource(R.string.pr_save_offline), onSaveOffline, Modifier.fillMaxWidth(), WideButtonLook.Soft, enabled = !sending.busy
        )
        WideButton(
            stringResource(if (sending.busy) R.string.pr_sending else if (sending.error != null) R.string.pr_retry else R.string.pr_send),
            onSend, Modifier.fillMaxWidth(), enabled = enabled && !sending.busy
        )
    }
}

/** Manda propuestas de la escuela abierta, o las guarda si no hay cobertura. */
internal class ProposalSender(private val viewModel: SchoolDetailViewModel, private val context: Context) {

    suspend fun send(request: ContributionRequest): SendResult {
        // Sin cobertura, el envío lo guarda él solo: hay que decirlo, no dar por enviada una propuesta que sigue en el móvil.
        val online = viewModel.isOnline()
        return viewModel.submitContribution(request).fold({ if (online) SendResult.Sent else SendResult.Queued }, { SendResult.Failed() })
    }

    suspend fun saveForLater(request: ContributionRequest): SendResult { viewModel.queueContributionOffline(request); return SendResult.Queued }

    suspend fun sendStone(stone: BoulderDraft, lat: Double, lon: Double): SendResult {
        if (!viewModel.isOnline()) return saveStoneForLater(stone, lat, lon)
        val faces = stone.facesToSend()
        return viewModel.submitBoulderFacesContribution(
            lat = lat, lon = lon, name = stone.name, faces = faces, sectorBlockId = stone.sectorBlockId, discipline = stone.discipline,
            geometry = stone.geometry, path = stone.wallJson(), direction = stone.direction, blockOrientation = stone.orientation
        ).fold({ SendResult.Sent }, { SendResult.Failed() })
    }

    /** Si una foto no se puede preparar no se guarda nada a medias: se perdería sin saberlo. */
    suspend fun saveStoneForLater(stone: BoulderDraft, lat: Double, lon: Double): SendResult {
        val faces = stone.facesToSend()
        val ready = faces.map { it to it.photoUri?.let { uri -> copyPhotoToOutbox(context, uri) } }
        if (ready.any { (face, path) -> face.photoUri != null && path == null }) return SendResult.Failed(AppText.get(R.string.pr_photo_lost))
        viewModel.queueBoulderOffline(
            lat = lat, lon = lon, name = stone.name, sectorBlockId = stone.sectorBlockId, discipline = stone.discipline,
            geometry = stone.geometry, pathJson = stone.wallJson(), direction = stone.direction,
            faces = ready.map { (face, path) -> QueuedFace(path, face.bloques.map { it.toQueued() }) },
            orientationsJson = buildOrientationsJson(stone.orientation, faces)
        )
        return SendResult.Queued
    }

    /** Manda la piedra ENTERA, con todas sus líneas en orden: lo que falte, el servidor lo borra. */
    suspend fun sendEdit(block: Block, edit: WallEditState): SendResult {
        val faces = edit.faces.map { it.copy(bloques = it.bloques.filterNot { line -> line.isBlank }) }
        if (!viewModel.isOnline()) return saveEditForLater(block, edit, faces)
        val photos = faces.mapIndexed { i, face ->
            val uri = face.newPhotoUri ?: return@mapIndexed face.existingPhotoPath
            // Sin su foto, las líneas acabarían dibujadas sobre otra: mejor no mandar nada.
            viewModel.uploadBoulderPhoto(FileRef(uri.toString())).getOrNull() ?: return SendResult.Failed(AppText.get(R.string.pr_photo_not_uploaded, i + 1))
        }
        return viewModel.submitBoulderCorrections(
            targetBlockId = block.id, targetLat = block.lat, targetLon = block.lon, geometry = edit.geometry, path = edit.pathJson, direction = edit.direction, discipline = edit.discipline,
            bloques = faces.flatMapIndexed { i, face -> face.bloques.map { it.copy(facePhoto = photos[i]) } }
        ).fold({ SendResult.Sent }, { SendResult.Failed() })
    }

    private suspend fun saveEditForLater(block: Block, edit: WallEditState, faces: List<EditFace>): SendResult {
        val copies = faces.map { it.newPhotoUri?.let { uri -> copyPhotoToOutbox(context, uri) } }
        if (faces.indices.any { faces[it].newPhotoUri != null && copies[it] == null }) return SendResult.Failed(AppText.get(R.string.pr_photo_lost))
        viewModel.queueBlockEditOffline(
            targetBlockId = block.id, lat = block.lat, lon = block.lon, geometry = edit.geometry, pathJson = edit.pathJson, direction = edit.direction, discipline = edit.discipline,
            faces = faces.mapIndexed { i, face -> QueuedEditFace(copies[i], face.existingPhotoPath, face.bloques.map { it.toQueued() }) }
        )
        return SendResult.Queued
    }

    /** Las líneas que se añadieron y se dejaron en blanco no van, salvo que sea la única de su foto: sin ella se perdería la foto. */
    private fun BoulderDraft.facesToSend() = faces.map { f -> f.copy(bloques = f.bloques.filterNot { it.isBlank }.ifEmpty { f.bloques.take(1) }) }

    private fun BoulderDraft.wallJson() = path.takeIf { geometry == "LINE" && it.isNotEmpty() }?.toPathJson()
}

/** Propuesta sin fotos: solo lo que cambia respecto a una vacía. */
internal fun contribution(
    type: String, lat: Double, lon: Double, name: String? = null, notes: String? = null, discipline: String? = null,
    newLat: Double? = null, newLon: Double? = null, targetId: String? = null
) = ContributionRequest(
    type = type, name = name?.trim()?.takeIf { it.isNotEmpty() }, lat = lat, lon = lon, notes = notes?.trim()?.takeIf { it.isNotEmpty() },
    description = null, proposedLat = newLat, proposedLon = newLon, correctionReason = null, targetBlockId = targetId,
    photoUrl = null, bloquesJson = null, topoLinesJson = null, discipline = discipline
)
