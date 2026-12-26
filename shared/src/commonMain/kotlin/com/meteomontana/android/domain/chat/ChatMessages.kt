package com.meteomontana.android.domain.chat

import com.meteomontana.android.domain.port.ChatService

/** Posición de un mensaje dentro de su racha (mensajes seguidos de la misma persona, sin cruzar de día). */
data class ChatRunPos(val first: Boolean, val last: Boolean)

/** Lo que se ve en una conversación a partir de lo que hay en el servidor y lo que se acaba de escribir. */
object ChatMessages {
    /** Lo que dura un mensaje en el chat de una escuela o un rocódromo: allí se habla de hoy y de mañana (Álvaro, 2026-12-26). */
    const val PLACE_MEMORY_MS: Long = 48L * 60 * 60 * 1000

    /** Los de un sitio que aún no han caducado; uno recién enviado puede no tener hora todavía. */
    fun recent(messages: List<ChatService.ChatMessage>, nowMillis: Long): List<ChatService.ChatMessage> =
        messages.filter { (it.createdAtMillis ?: Long.MAX_VALUE) > nowMillis - PLACE_MEMORY_MS }

    /** Quita lo anterior a «borrar para mí». */
    fun after(messages: List<ChatService.ChatMessage>, clearedAt: Long?): List<ChatService.ChatMessage> =
        if (clearedAt == null) messages else messages.filter { (it.createdAtMillis ?: Long.MAX_VALUE) > clearedAt }

    /** Lo escrito que el servidor aún no ha devuelto. */
    fun stillPending(server: List<ChatService.ChatMessage>, pending: List<ChatService.ChatMessage>): List<ChatService.ChatMessage> =
        pending.filterNot { p -> server.any { it.fromUid == p.fromUid && it.text == p.text && it.replyToId == p.replyToId } }

    /** Lo del servidor y lo pendiente, en orden. */
    fun merged(server: List<ChatService.ChatMessage>, pending: List<ChatService.ChatMessage>): List<ChatService.ChatMessage> =
        (server + pending).sortedBy { it.createdAtMillis ?: Long.MAX_VALUE }

    /** Qué queda en la caja si [failed] no ha salido: vuelve lo escrito, salvo que ya se esté escribiendo otra cosa o fuera una tarjeta. */
    fun draftAfterFailure(current: String, failed: String): String =
        if (current.isBlank() && ChatLinks.parse(failed).link == null) failed else current

    /** El mensaje al que se responde, listo para citarlo: de una tarjeta se cita su pie y no su enlace. */
    fun quoted(message: ChatService.ChatMessage): ChatService.ChatMessage = message.copy(text = ChatLinks.preview(message.text))

    /**
     * [uids] va en orden cronológico (antiguo a nuevo). El nombre se enseña en el primero de la racha y la foto en el último.
     * [dayStarts] son los mensajes que abren un día nuevo: el separador corta la racha.
     */
    fun runs(uids: List<String>, dayStarts: Set<Int>): List<ChatRunPos> = uids.indices.map { i ->
        ChatRunPos(
            first = i == 0 || uids[i - 1] != uids[i] || i in dayStarts,
            last = i == uids.lastIndex || uids[i + 1] != uids[i] || (i + 1) in dayStarts
        )
    }
}
