package com.meteomontana.android.domain.usecase.notifications

import com.meteomontana.android.domain.repository.NotificationsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch

/**
 * Lo que se cambia en la bandeja de avisos. Se manda justo al salir de ella, así que va en un ámbito de la app: con el de la
 * pantalla la petición se cortaba y los avisos seguían sin leer en el servidor.
 */
class InboxActions(
    private val repo: NotificationsRepository,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
) {
    private val done = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** Cada vez que el servidor ya tiene un cambio: es el momento de volver a pedir el número de la campana. */
    fun changes(): Flow<Unit> = done

    fun read(ids: List<String>) = quietly { ids.forEach { repo.markNotificationRead(it) } }

    fun readAll() = quietly { repo.markAllNotificationsRead() }

    @Throws(Exception::class)
    suspend fun delete(ids: List<String>) = finish { ids.forEach { repo.deleteNotification(it) } }

    @Throws(Exception::class)
    suspend fun deleteAll() = finish { repo.deleteAllNotifications() }

    /** Si no llega, se marcará la próxima vez que se abra la bandeja. */
    private fun quietly(work: suspend () -> Unit) {
        scope.launch {
            try { work() } catch (e: CancellationException) { throw e } catch (_: Exception) { return@launch }
            done.emit(Unit)
        }
    }

    private suspend fun finish(work: suspend () -> Unit) = scope.async { work(); done.emit(Unit) }.await()
}
