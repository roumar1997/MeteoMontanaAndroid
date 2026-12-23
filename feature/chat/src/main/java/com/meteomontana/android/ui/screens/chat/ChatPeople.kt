package com.meteomontana.android.ui.screens.chat

import com.meteomontana.android.domain.usecase.social.GetPublicProfileUseCase
import kotlinx.coroutines.CancellationException
import javax.inject.Inject

/** Quien escribe, para pintar su nombre y su foto. */
data class ChatPerson(val name: String, val photoUrl: String? = null)

/** Pone nombre y foto a los uid de un chat. Cada persona se pide una vez; si falla, se reintenta con el siguiente mensaje. */
class ChatPeople @Inject constructor(private val getPublicProfile: GetPublicProfileUseCase) {
    private val known = mutableMapOf<String, ChatPerson>()

    suspend fun resolve(uids: Collection<String>): Map<String, ChatPerson> {
        uids.distinct().filter { it.isNotBlank() && it !in known }.forEach { uid ->
            try {
                val p = getPublicProfile(uid)
                known[uid] = ChatPerson(p.username?.let { "@$it" } ?: p.displayName ?: uid.take(6), p.photoUrl)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) { }
        }
        return known.toMap()
    }
}
