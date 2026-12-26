package com.meteomontana.android.ui.screens.submissions

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.meteomontana.android.data.outbox.ContributionQueue
import com.meteomontana.android.data.outbox.QueuedContribution
import com.meteomontana.android.data.saved.ProposalPlaces
import com.meteomontana.android.ui.screens.detail.DraftRef
import com.meteomontana.android.ui.screens.detail.EditBlockDraftStore
import com.meteomontana.android.ui.screens.detail.StoneDraftStore
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/** Una piedra a medias, nueva o ya publicada, lista para enseñarla. [stone] = la que se cambia; null si es nueva. */
internal data class HalfDone(
    val ref: DraftRef, val stone: String?, val firstLine: String?, val photos: Int, val photo: Any?, val schoolId: String?, val schoolName: String?, val savedAt: Long,
    /** Con qué se envía; null en cambios guardados por versiones anteriores. */
    val clientKey: String?
)

/** Lo que está en este móvil sin enviar. No depende del servidor: se ve también sin conexión. */
@HiltViewModel
internal class UnsentViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val queue: ContributionQueue,
    private val places: ProposalPlaces
) : ViewModel() {
    private val drafts = StoneDraftStore(context)
    private val saved = MutableStateFlow<List<HalfDone>>(emptyList())

    val waiting: StateFlow<List<QueuedContribution>> = queue.observe().map { rows -> rows.sortedByDescending { it.createdAt } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Si la app se cerró justo al enviarla, está en los dos sitios: manda la que ya va de camino. */
    val halfDone: StateFlow<List<HalfDone>> = combine(saved, waiting) { all, queued ->
        val onTheirWay = queued.mapNotNull { it.clientKey }.toSet()
        all.filterNot { it.clientKey in onTheirWay }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun refresh() { viewModelScope.launch { saved.value = withContext(Dispatchers.IO) { read() } } }

    private suspend fun read(): List<HalfDone> {
        val new = drafts.all().map { d ->
            HalfDone(
                DraftRef(d.id, edit = false), null, d.faces.flatMap { it.bloques }.firstOrNull { it.name.isNotBlank() }?.name?.trim(),
                d.faces.count { it.photoUri != null }, d.faces.firstNotNullOfOrNull { it.photoUri }, d.schoolId, d.schoolName ?: places.find(d.schoolId, null).schoolName, d.savedAt, d.id
            )
        }
        val edits = EditBlockDraftStore.all(context).map { d ->
            val place = places.find(d.schoolId, d.blockId)
            HalfDone(
                DraftRef(d.blockId, edit = true), d.blockName ?: place.blockName.orEmpty(), null, d.faces.count { it.newPhotoUri != null },
                d.faces.firstNotNullOfOrNull { it.newPhotoUri } ?: place.photo, place.schoolId, d.schoolName ?: place.schoolName, d.savedAt, d.clientKey
            )
        }
        return (new + edits).sortedByDescending { it.savedAt }
    }

    fun discard(draft: HalfDone) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { if (draft.ref.edit) EditBlockDraftStore.clear(context, draft.ref.id) else drafts.clear(draft.ref.id) }
            refresh()
        }
    }

    fun retry(row: QueuedContribution) { viewModelScope.launch { queue.retry(row.id) } }
    fun delete(row: QueuedContribution) { viewModelScope.launch { queue.delete(row.id) } }
}
