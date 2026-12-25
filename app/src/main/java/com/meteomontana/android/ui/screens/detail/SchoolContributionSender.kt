package com.meteomontana.android.ui.screens.detail

import android.net.Uri
import com.meteomontana.android.data.api.dto.ContributionRequest
import com.meteomontana.android.data.outbox.ContributionQueue
import com.meteomontana.android.data.outbox.OutboxPhotos
import com.meteomontana.android.data.outbox.QueueFailure
import com.meteomontana.android.data.outbox.QueuedFace
import com.meteomontana.android.data.outbox.QueuedLine
import com.meteomontana.android.data.outbox.QueuedStone
import com.meteomontana.android.data.outbox.SendOutcome
import com.meteomontana.android.data.outbox.SendState
import javax.inject.Inject

/** Una foto por mandar: la nueva, la que ya tenía la piedra, o ninguna. */
data class FaceToSend(val newPhoto: Uri?, val existingPhoto: String?, val lines: List<BoulderBloqueForm>)

/** Manda las propuestas del detalle de una escuela. Guardarlas, reintentarlas y no repetirlas es cosa de [ContributionQueue]. */
class SchoolContributionSender @Inject constructor(private val queue: ContributionQueue, private val photos: OutboxPhotos) {

    suspend fun submit(schoolId: String, schoolName: String?, request: ContributionRequest): SendOutcome = queue.send(schoolId, schoolName, request)

    /** [stone] lleva todo menos las fotos y sus líneas. */
    suspend fun submitStone(stone: QueuedStone, faces: List<FaceToSend>): SendOutcome {
        val copies = mutableListOf<String>()
        val ready = faces.mapIndexed { i, face ->
            val copy = face.newPhoto?.let { uri ->
                photos.keep(uri)?.also(copies::add) ?: run {
                    copies.forEach(photos::delete)
                    return SendOutcome(SendState.FAILED, QueueFailure.PHOTO_LOST, i + 1)
                }
            }
            QueuedFace(copy, face.existingPhoto, face.lines.map { it.toQueued() })
        }
        return queue.sendStone(stone.copy(faces = ready))
    }
}

private fun BoulderBloqueForm.toQueued() = QueuedLine(
    name = name, grade = grade, startType = startType, points = linePath.map { listOf(it.x.toDouble(), it.y.toDouble()) },
    targetLineId = existingLineId, description = description, variant = variant
)
