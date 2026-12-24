package com.meteomontana.android.ui.screens.detail

import com.meteomontana.android.R
import com.meteomontana.android.data.api.dto.CreateNoteRequest
import com.meteomontana.android.data.outbox.OutboxRepository
import com.meteomontana.android.data.outbox.OutboxType
import com.meteomontana.android.domain.port.FileReader
import com.meteomontana.android.domain.model.FileRef
import com.meteomontana.android.domain.port.NetworkMonitor
import com.meteomontana.android.domain.port.PhotoUploader
import com.meteomontana.android.domain.usecase.notes.CreateNoteUseCase
import com.meteomontana.android.util.AppText
import com.meteomontana.android.util.toUserMessage
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import javax.inject.Inject

/** Manda una nota de escuela o, sin conexión, la deja en cola. Dice siempre en qué ha quedado: una nota no se pierde callando. */
class SchoolNoteSender @Inject constructor(
    private val createNote: CreateNoteUseCase,
    private val photoUploader: PhotoUploader,
    private val fileReader: FileReader,
    private val outbox: OutboxRepository,
    private val network: NetworkMonitor
) {
    sealed interface Outcome {
        data object Sent : Outcome
        /** En cola: sale sola al recuperar la conexión. */
        data class Queued(val message: String) : Outcome
        /** Ni enviada ni en cola: lo escrito tiene que seguir en pantalla. */
        data class Failed(val message: String) : Outcome
    }

    suspend fun send(schoolId: String, text: String, photo: FileRef?): Outcome = try {
        when {
            network.isOnline.value -> {
                // La foto va a Storage (comprimida); al servidor solo llega su dirección.
                createNote(schoolId, text, photo?.let { photoUploader.uploadNotePhoto(fileReader.readImageCompressed(it), "image/jpeg", schoolId) })
                Outcome.Sent
            }
            photo != null -> Outcome.Failed(AppText.get(R.string.notes_photo_needs_network))
            else -> {
                outbox.enqueue(OutboxType.NOTE, schoolId, Json.encodeToString(CreateNoteRequest.serializer(), CreateNoteRequest(text = text)))
                Outcome.Queued(AppText.get(R.string.notes_queued))
            }
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Outcome.Failed(e.toUserMessage())
    }
}
