package com.meteomontana.android.ui.screens.chat

import com.meteomontana.android.domain.model.presence.PresencePlace
import java.text.Normalizer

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
    val pending: Boolean get() = unread > 0 && !muted
}

enum class ChatFilter { ALL, UNREAD, GROUPS, PLACES }

/** Qué filas se ven con ese filtro y esa búsqueda, lo más reciente arriba. */
fun visibleChats(rows: List<ChatRow>, filter: ChatFilter, query: String): List<ChatRow> {
    val q = query.plain()
    return rows.filter { r ->
        when (filter) {
            ChatFilter.ALL -> true
            ChatFilter.UNREAD -> r.pending
            ChatFilter.GROUPS -> r.kind == ChatRowKind.GROUP || r.kind == ChatRowKind.MEETUP || r.kind == ChatRowKind.GYM_MEETUP
            ChatFilter.PLACES -> r.kind == ChatRowKind.SCHOOL || r.kind == ChatRowKind.GYM
        } && (q.isEmpty() || "${r.title} ${r.last}".plain().contains(q))
    }.sortedByDescending { it.atMillis ?: 0 }
}

private fun String.plain() = Normalizer.normalize(trim().lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{Mn}"), "")
