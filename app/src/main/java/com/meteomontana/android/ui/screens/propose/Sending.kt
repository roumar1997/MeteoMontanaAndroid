package com.meteomontana.android.ui.screens.propose

import android.content.Context
import android.widget.Toast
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
import com.meteomontana.android.data.outbox.QueueFailure
import com.meteomontana.android.data.outbox.QueuedStone
import com.meteomontana.android.data.outbox.SendOutcome
import com.meteomontana.android.data.outbox.SendState
import com.meteomontana.android.domain.model.Block
import com.meteomontana.android.ui.components.floating.WideButton
import com.meteomontana.android.ui.screens.detail.BoulderDraft
import com.meteomontana.android.ui.screens.detail.FaceToSend
import com.meteomontana.android.ui.screens.detail.SchoolDetailViewModel
import com.meteomontana.android.ui.screens.detail.buildOrientationsJson
import com.meteomontana.android.ui.screens.detail.toPathJson
import com.meteomontana.android.ui.screens.detail.toQueued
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

/** Enviar y, si ha fallado, por qué. */
@Composable
internal fun SendFooter(sending: Sending, enabled: Boolean, onSend: () -> Unit, above: (@Composable () -> Unit)? = null) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        above?.invoke()
        sending.error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontFamily = Sans, fontSize = 13.5.sp, lineHeight = 18.sp) }
        WideButton(
            stringResource(if (sending.busy) R.string.pr_sending else if (sending.error != null) R.string.pr_retry else R.string.pr_send),
            onSend, Modifier.fillMaxWidth(), enabled = enabled && !sending.busy
        )
    }
}

/** Manda propuestas de la escuela abierta. Sin cobertura, o si se corta a mitad, se quedan guardadas y salen solas. */
internal class ProposalSender(private val viewModel: SchoolDetailViewModel) {

    suspend fun send(request: ContributionRequest): SendResult = viewModel.submitContribution(request).toResult()

    /** [id] la identifica: aunque se envíe dos veces, es una sola propuesta. */
    suspend fun sendStone(id: String, stone: BoulderDraft, lat: Double, lon: Double): SendResult {
        val faces = stone.facesToSend()
        return viewModel.submitStone(
            QueuedStone(
                lat = lat, lon = lon, name = stone.name, sectorBlockId = stone.sectorBlockId, discipline = stone.discipline, geometry = stone.geometry,
                pathJson = stone.wallJson(), direction = stone.direction, orientationsJson = buildOrientationsJson(stone.orientation, faces), clientKey = id
            ),
            faces.map { FaceToSend(it.photoUri, null, it.bloques) }
        ).toResult()
    }

    /** Manda la piedra ENTERA, con todas sus líneas en orden: de las que tenía al empezar, el servidor borra las que falten. */
    suspend fun sendEdit(block: Block, edit: WallEditState): SendResult = viewModel.submitStone(
        QueuedStone(
            lat = block.lat, lon = block.lon, discipline = edit.discipline, geometry = edit.geometry, pathJson = edit.pathJson, direction = edit.direction,
            targetBlockId = block.id, placeName = block.name, clientKey = edit.clientKey, baseLines = edit.base.map { it.toQueued() }
        ),
        edit.faces.map { face -> FaceToSend(face.newPhotoUri, face.existingPhotoPath, face.bloques.filterNot { it.isBlank }) }
    ).toResult()

    /** Las líneas que se añadieron y se dejaron en blanco no van, salvo que sea la única de su foto: sin ella se perdería la foto. */
    private fun BoulderDraft.facesToSend() = faces.map { f -> f.copy(bloques = f.bloques.filterNot { it.isBlank }.ifEmpty { f.bloques.take(1) }) }

    private fun BoulderDraft.wallJson() = path.takeIf { geometry == "LINE" && it.isNotEmpty() }?.toPathJson()
}

private fun SendOutcome.toResult(): SendResult = when (state) {
    SendState.SENT -> SendResult.Sent
    SendState.QUEUED -> SendResult.Queued
    SendState.FAILED -> SendResult.Failed(
        when {
            failure == QueueFailure.PHOTO_LOST -> AppText.get(R.string.pr_photo_lost)
            photo > 0 -> AppText.get(R.string.pr_photo_not_uploaded, photo)
            failure == QueueFailure.REJECTED -> AppText.get(R.string.pp_rejected)
            else -> AppText.get(R.string.pr_send_error)
        }
    )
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

/** Dice si lo que se deja a medias ha quedado guardado. Si no se ha podido, no se cierra nada: lo escrito sigue delante. */
internal fun tellSaved(context: Context, saved: Boolean, hasPhotos: Boolean, onSaved: () -> Unit) {
    val text = if (saved) R.string.pp_saved else if (hasPhotos) R.string.pp_not_saved_photo else R.string.pp_not_saved
    Toast.makeText(context, text, if (saved) Toast.LENGTH_SHORT else Toast.LENGTH_LONG).show()
    if (saved) onSaved()
}
