package com.meteomontana.android.domain.chat

import com.meteomontana.android.domain.model.PublicProfile
import com.meteomontana.android.domain.repository.ProfileCache
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.update

/**
 * Nombre y foto de quien escribe en los chats. Cada persona se pide al servidor una vez; si falla, se reintenta con el
 * siguiente mensaje. Nadie espera a los nombres para pintar: pedirlos uno a uno dejaba la lista vacía con muchos chats.
 */
class ChatDirectory(private val cache: ProfileCache? = null, private val profileOf: suspend (String) -> PublicProfile) {
    private val known = MutableStateFlow<Map<String, ChatPerson>>(emptyMap())
    private val upToDate = MutableStateFlow<Set<String>>(emptySet())

    /** Al momento, lo que ya se sabe (también lo guardado en el móvil), y otra vez con cada tanda que llega. */
    fun watch(uids: List<String>): Flow<Map<String, ChatPerson>> = flow {
        val wanted = uids.filter { it.isNotBlank() }.distinct()
        val saved = wanted.filter { it !in known.value }.mapNotNull { uid -> attempt { cache?.load(uid) }?.let { uid to person(it) } }
        known.update { saved.toMap() + it }
        emit(known.value)
        wanted.filter { it !in upToDate.value }.chunked(AT_ONCE).forEach { some ->
            val found = coroutineScope { some.map { uid -> async { attempt { profileOf(uid) }?.let { uid to person(it) } } }.awaitAll() }.filterNotNull()
            if (found.isEmpty()) return@forEach
            known.update { it + found }
            upToDate.update { it + found.map { (uid, _) -> uid } }
            emit(known.value)
        }
    }

    private suspend fun <T> attempt(load: suspend () -> T?): T? =
        try { load() } catch (e: CancellationException) { throw e } catch (_: Exception) { null }

    companion object {
        private const val AT_ONCE = 8

        fun nameOf(p: PublicProfile): String =
            p.username?.takeIf { it.isNotBlank() }?.let { "@$it" } ?: p.displayName?.takeIf { it.isNotBlank() } ?: p.uid.take(6)

        private fun person(p: PublicProfile) = ChatPerson(nameOf(p), p.photoUrl)
    }
}
