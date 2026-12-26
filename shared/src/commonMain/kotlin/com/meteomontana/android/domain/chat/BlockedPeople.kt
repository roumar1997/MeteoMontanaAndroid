package com.meteomontana.android.domain.chat

import com.meteomontana.android.domain.port.KeyValueStore
import com.meteomontana.android.domain.repository.BlockedPeopleRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.Clock

/**
 * A quién tengo bloqueado. Lo manda el servidor y se guarda en el móvil, porque los chats se filtran aquí y también sin conexión:
 * que no se pueda preguntar no borra lo que ya se sabía.
 */
class BlockedPeople(
    private val store: KeyValueStore,
    private val repo: BlockedPeopleRepository,
    private val now: () -> Long = { Clock.System.now().toEpochMilliseconds() },
    private val currentUid: () -> String?
) {
    private data class Saved(val owner: String?, val list: BlockList)

    private val state = MutableStateFlow(load())
    private val busy = Mutex()

    val current: BlockList get() = state.value.seenBy(currentUid())

    /** La lista, cada vez que cambia. */
    fun observe(): Flow<BlockList> = state.map { it.seenBy(currentUid()) }.distinctUntilChanged()

    /** Se queda con lo que diga el servidor. Si no contesta, sigue lo guardado. */
    @Throws(Exception::class)
    suspend fun refresh() = busy.withLock {
        val me = currentUid() ?: return@withLock
        try {
            val known = state.value.seenBy(me).since
            save(me, repo.mine().associateWith { known[it] ?: now() })
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Sin conexión: vale lo guardado.
        }
    }

    /** Lanza si no llega al servidor: entonces no queda bloqueado. */
    @Throws(Exception::class)
    suspend fun block(uid: String) = busy.withLock {
        val me = currentUid()
        repo.block(uid)
        if (me != null) save(me, state.value.seenBy(me).since.let { if (uid in it) it else it + (uid to now()) })
    }

    @Throws(Exception::class)
    suspend fun unblock(uid: String) = busy.withLock {
        val me = currentUid()
        repo.unblock(uid)
        if (me != null) save(me, state.value.seenBy(me).since - uid)
    }

    /** Lo de otra cuenta no se hereda. */
    private fun Saved.seenBy(uid: String?): BlockList = if (uid != null && uid == owner) list else BlockList()

    private fun save(owner: String, since: Map<String, Long>) {
        state.value = Saved(owner, BlockList(since))
        store.putString(KEY, (listOf(owner) + since.map { (uid, at) -> "$uid\t$at" }).joinToString("\n"))
    }

    /** Primera línea, de qué cuenta es; después, una persona por línea. */
    private fun load(): Saved {
        val lines = store.getString(KEY)?.split('\n') ?: return Saved(null, BlockList())
        val since = lines.drop(1).mapNotNull { row ->
            val parts = row.split('\t')
            parts.getOrNull(1)?.toLongOrNull()?.let { parts[0] to it }
        }
        return Saved(lines.first(), BlockList(since.toMap()))
    }

    private companion object {
        const val KEY = "blocked_people"
    }
}
