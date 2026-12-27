package com.meteomontana.android.domain.chat

import com.meteomontana.android.domain.model.Meetup
import com.meteomontana.android.domain.model.presence.PresencePlace
import com.meteomontana.android.domain.port.ChatService
import com.meteomontana.android.domain.util.SearchText

/** Quien escribe, para pintar su nombre y su foto. */
data class ChatPerson(val name: String, val photoUrl: String? = null)

/** Adónde lleva una fila de la lista. */
sealed interface ChatTarget {
    data class Person(val uid: String, val convId: String) : ChatTarget
    data class Group(val convId: String) : ChatTarget
    data class Place(val place: PresencePlace, val name: String) : ChatTarget
}

enum class ChatRowKind { PERSON, GROUP, MEETUP, GYM_MEETUP, SCHOOL, GYM }

/** Una conversación en la lista, sea del tipo que sea. */
data class ChatRow(
    val key: String,
    val kind: ChatRowKind,
    val title: String,
    /** Lo último que se dijo, ya sin enlaces. */
    val last: String,
    /** Quién lo dijo; vacío entre dos. */
    val from: String = "",
    val atMillis: Long? = null,
    val unread: Long = 0,
    val muted: Boolean = false,
    val photoUrl: String? = null,
    val lat: Double? = null,
    val lon: Double? = null,
    val target: ChatTarget
) {
    /** Tiene algo sin leer y no está silenciado. */
    val pending: Boolean get() = unread > 0 && !muted
}

enum class ChatFilter { ALL, UNREAD, GROUPS, PLACES }

/** Las palabras que pone la app en una fila, en el idioma de la persona. */
data class ChatWords(val group: String, val you: String, val groupCreated: String)

/** Las filas de la lista de chats: cómo se arma cada una y cuáles se ven. */
object ChatRows {
    /** Mensajes que se miran de cada sitio: bastan para el último y para contar los nuevos. */
    const val PLACE_WINDOW = 20

    /** «Borrada para mí» y sin mensajes posteriores: no se enseña ni cuenta como sin leer. */
    fun isHidden(c: ChatService.Conversation): Boolean {
        val cleared = c.clearedAtMillis ?: return false
        val last = c.lastAtMillis ?: return true
        return last <= cleared
    }

    /** De quién hace falta saber el nombre para pintar estas conversaciones. */
    fun peopleIn(convs: List<ChatService.Conversation>, me: String): List<String> =
        convs.flatMap { c -> c.participants.filter { !c.isGroup && it != me } + listOfNotNull(c.lastFromUid.takeIf { c.isGroup }) }.distinct()

    fun conversation(
        c: ChatService.Conversation, meetup: Meetup?, me: String, known: Map<String, ChatPerson>, muted: Boolean, words: ChatWords
    ): ChatRow {
        val other = c.participants.firstOrNull { it != me }.orEmpty()
        val kind = when {
            !c.isGroup -> ChatRowKind.PERSON
            meetup == null -> ChatRowKind.GROUP
            meetup.isGymMeetup -> ChatRowKind.GYM_MEETUP
            else -> ChatRowKind.MEETUP
        }
        return ChatRow(
            key = c.id, kind = kind, title = if (c.isGroup) c.name ?: words.group else known[other]?.name ?: NAME_PENDING,
            last = lastSaid(c, words), from = author(c.lastFromUid, me, known, c.isGroup, words), atMillis = c.lastAtMillis,
            unread = c.unreadCount, muted = muted, photoUrl = known[other]?.photoUrl.takeIf { !c.isGroup },
            lat = meetup?.schoolLat, lon = meetup?.schoolLon, target = if (c.isGroup) ChatTarget.Group(c.id) else ChatTarget.Person(other, c.id)
        )
    }

    /** [title] ya lleva «Chat de…» si es una escuela. [lat] y [lon], los de la escuela. */
    fun place(
        chat: PlaceChat, title: String, messages: List<ChatService.ChatMessage>, me: String, known: Map<String, ChatPerson>, muted: Boolean, words: ChatWords,
        lat: Double?, lon: Double?
    ): ChatRow {
        val last = messages.lastOrNull()
        return ChatRow(
            key = chat.place.chatId, kind = if (chat.place is PresencePlace.Gym) ChatRowKind.GYM else ChatRowKind.SCHOOL, title = title,
            last = ChatLinks.preview(last?.text.orEmpty()), from = author(last?.fromUid, me, known, group = true, words), atMillis = last?.createdAtMillis ?: chat.readAtMillis,
            unread = messages.count { it.fromUid != me && (it.createdAtMillis ?: 0) > chat.readAtMillis }.toLong(),
            muted = muted, lat = lat, lon = lon, target = ChatTarget.Place(chat.place, chat.name)
        )
    }

    /** Qué filas se ven con ese filtro y esa búsqueda, lo más reciente arriba. */
    fun visible(rows: List<ChatRow>, filter: ChatFilter, query: String): List<ChatRow> {
        val q = SearchText.normalize(query.trim())
        return rows.filter { r ->
            when (filter) {
                ChatFilter.ALL -> true
                ChatFilter.UNREAD -> r.pending
                ChatFilter.GROUPS -> r.kind == ChatRowKind.GROUP || r.kind == ChatRowKind.MEETUP || r.kind == ChatRowKind.GYM_MEETUP
                ChatFilter.PLACES -> r.kind == ChatRowKind.SCHOOL || r.kind == ChatRowKind.GYM
            } && (q.isEmpty() || SearchText.normalize("${r.title} ${r.last}").contains(q))
        }.sortedByDescending { it.atMillis ?: 0 }
    }

    /** Al crear un grupo, el servidor deja escrito [GROUP_CREATED] en español para todos: se dice en el idioma de quien lo lee. */
    private fun lastSaid(c: ChatService.Conversation, words: ChatWords): String {
        val text = ChatLinks.preview(c.lastMessage.orEmpty())
        return if (c.isGroup && text == GROUP_CREATED) words.groupCreated else text
    }

    /** Mientras no llega el nombre: un trozo del uid no le dice nada a nadie. */
    private const val NAME_PENDING = "…"
    private const val GROUP_CREATED = "Grupo creado"

    private fun author(uid: String?, me: String, known: Map<String, ChatPerson>, group: Boolean, words: ChatWords): String = when {
        uid == null -> ""
        uid == me -> words.you
        group -> known[uid]?.name.orEmpty()
        else -> ""
    }
}
