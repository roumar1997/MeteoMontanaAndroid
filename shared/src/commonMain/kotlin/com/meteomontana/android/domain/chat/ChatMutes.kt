package com.meteomontana.android.domain.chat

import com.meteomontana.android.domain.port.KeyValueStore
import com.meteomontana.android.domain.repository.ChatMuteRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Los chats silenciados (grupos, quedadas, escuelas y rocódromos): no avisan ni cuentan como «sin leer».
 *
 * Se guardan en el móvil, para saberlo al momento y sin conexión, y en el servidor, que es quien no manda el aviso. Lo que no
 * se haya podido subir queda apuntado y se manda en el siguiente [sync].
 */
class ChatMutes(
    private val store: KeyValueStore,
    private val repo: ChatMuteRepository,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
    private val currentUid: () -> String?
) {
    private val state = MutableStateFlow(load())
    private val syncing = Mutex()

    fun isMuted(convId: String): Boolean = convId in state.value.ownedBy(currentUid()).muted

    /** Los silenciados, cada vez que cambian (aquí o en otro móvil). */
    fun observe(): Flow<Set<String>> = state.map { it.ownedBy(currentUid()).muted }.distinctUntilChanged()

    /** Silencia o reactiva: en el móvil al momento, y en el servidor en cuanto se pueda. */
    fun set(convId: String, muted: Boolean) {
        change { it.ownedBy(currentUid()).with(convId, muted) }
        scope.launch { sync() }
    }

    /** Sube lo pendiente y se queda con lo que diga el servidor. Sin conexión no pasa nada: se reintenta la próxima vez. */
    @Throws(Exception::class)
    suspend fun sync() = syncing.withLock {
        val uid = currentUid() ?: return@withLock
        change { it.ownedBy(uid) }
        val sent = state.value.pendingOf(uid)
        try {
            val server = if (sent.isEmpty()) repo.mine() else repo.change(sent.filterValues { it }.keys, sent.filterValues { !it }.keys)
            change { it.confirmed(uid, sent, server) }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Lo pendiente sigue apuntado.
        }
    }

    /** Guarda siempre lo último, aunque dos cambios lleguen a la vez. */
    private fun change(edit: (ChatMuteState) -> ChatMuteState) {
        state.update(edit)
        do {
            val saved = state.value
            store.putString(KEY, saved.encode())
        } while (state.value != saved)
    }

    /** La primera vez parte de los que ya estaban silenciados solo en este móvil. */
    private fun load(): ChatMuteState =
        store.getString(KEY)?.let(ChatMuteState::decode) ?: ChatMuteState(muted = store.getStringSet(LEGACY_KEY))

    private companion object {
        const val KEY = "chat_mutes"
        /** Donde los guardaban las versiones anteriores, igual en Android que en iOS. */
        const val LEGACY_KEY = "muted_conv_ids"
    }
}
