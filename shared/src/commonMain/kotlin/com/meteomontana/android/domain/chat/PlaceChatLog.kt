package com.meteomontana.android.domain.chat

import com.meteomontana.android.domain.model.presence.PresencePlace
import com.meteomontana.android.domain.port.KeyValueStore

/** Un chat de escuela o rocódromo en el que has participado, y hasta cuándo lo has leído. */
data class PlaceChat(val place: PresencePlace, val name: String, val readAtMillis: Long)

/**
 * Los chats de sitios que salen en tu lista: esos chats son abiertos y no tienen miembros, así que cuáles son tuyos se apunta
 * en el móvil al escribir o marcar «Aquí». Borrarlo de la lista solo lo quita de aquí.
 */
class PlaceChatLog(private val store: KeyValueStore) {
    fun all(): List<PlaceChat> = store.getString(KEY).orEmpty().split('\n').mapNotNull { row ->
        val (chatId, read, name) = row.split('\t', limit = 3).takeIf { it.size == 3 } ?: return@mapNotNull null
        read.toLongOrNull()?.let { PlaceChat(PresencePlace.ofChatId(chatId), name, it) }
    }

    /** Lo mete en la lista (o lo sube arriba) y lo da por leído. */
    fun join(place: PresencePlace, name: String, now: Long) {
        val clean = name.replace('\n', ' ').replace('\t', ' ')
        save(listOf(PlaceChat(place, clean, now)) + all().filter { it.place != place })
    }

    /** Leído hasta [now]; si no está en la lista, no lo mete. */
    fun read(place: PresencePlace, now: Long) = save(all().map { if (it.place == place) it.copy(readAtMillis = now) else it })

    fun leave(place: PresencePlace) = save(all().filter { it.place != place })

    private fun save(chats: List<PlaceChat>) =
        store.putString(KEY, chats.take(MAX).joinToString("\n") { "${it.place.chatId}\t${it.readAtMillis}\t${it.name}" })

    private companion object {
        const val KEY = "place_chats"
        const val MAX = 30
    }
}
