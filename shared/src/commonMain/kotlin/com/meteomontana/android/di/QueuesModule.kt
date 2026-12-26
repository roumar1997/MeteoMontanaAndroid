package com.meteomontana.android.di

import com.meteomontana.android.data.outbox.ContributionQueue
import com.meteomontana.android.data.outbox.OutboxRepository
import com.meteomontana.android.data.outbox.QueuedDrafts
import com.meteomontana.android.data.outbox.QueuedPhotos
import com.meteomontana.android.data.api.KtorPhotoApi
import com.meteomontana.android.data.saved.ProposalPlaces
import com.meteomontana.android.domain.port.NetworkMonitor
import com.meteomontana.android.domain.usecase.contributions.SubmitContributionUseCase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch

/** Lo que espera conexión en iOS: la cola de propuestas y el aviso de que ha vuelto la red. */
class QueuesModule internal constructor(
    private val outbox: OutboxRepository?,
    private val networkMonitor: NetworkMonitor?,
    private val submitContribution: SubmitContributionUseCase,
    private val photoApi: KtorPhotoApi,
    /** De qué escuela y de qué piedra es cada cosa guardada. */
    val places: ProposalPlaces,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    init {
        // Lo que guardó una versión anterior es de quien tiene la sesión abierta ahora.
        scope.launch { runCatching { outbox?.adopt() } }
    }

    /** Una sola para toda la app: es lo que impide mandar dos veces lo mismo. */
    fun contributions(photos: QueuedPhotos, drafts: QueuedDrafts) = ContributionQueue(
        outbox = outbox, photos = photos,
        online = { networkMonitor?.isOnlineNow() ?: true },
        submit = { schoolId, request -> submitContribution(schoolId, request) },
        upload = { bytes, schoolId -> photoApi.upload(category = "boulder", bytes = bytes, schoolId = schoolId) },
        drafts = drafts
    )

    /** Avisa ahora si hay conexión, y cada vez que vuelva mientras la app siga abierta. */
    fun whenOnline(action: () -> Unit) {
        val monitor = networkMonitor ?: return action()
        scope.launch { monitor.isOnline.filter { it }.collect { action() } }
    }
}
