package com.meteomontana.android.domain.chat

import com.meteomontana.android.domain.port.ChatService

/** A quién tengo bloqueado y desde cuándo lo sabe este móvil ([since]: uid → millis), y qué se deja de ver por ello en los chats. */
data class BlockList(val since: Map<String, Long> = emptyMap()) {
    val uids: Set<String> get() = since.keys

    fun has(uid: String?): Boolean = uid != null && uid in since

    /** En un chat con más gente, lo que escribe alguien bloqueado no se enseña, ni suelto ni citado por otra persona. */
    fun visible(messages: List<ChatService.ChatMessage>): List<ChatService.ChatMessage> =
        messages.filterNot { has(it.fromUid) }.map { if (has(it.replyFromUid)) it.copy(replyToId = null, replyText = null, replyFromUid = null) else it }

    /** Entre dos: lo que la otra persona, bloqueada, ha escrito desde entonces no se enseña. Lo de antes, y lo mío, sí. */
    fun visibleWith(other: String, messages: List<ChatService.ChatMessage>): List<ChatService.ChatMessage> {
        val blockedAt = since[other] ?: return messages
        return messages.filterNot { m -> m.fromUid == other && (m.createdAtMillis ?: Long.MAX_VALUE) > blockedAt }
    }

    /**
     * La conversación tal como sale en la lista. Entre dos, lo que escribe alguien bloqueado no cuenta como sin leer ni sube el
     * chat: se queda donde estaba al bloquear (o escondida, si se había borrado). En un grupo no se enseña su último mensaje.
     */
    fun quiet(c: ChatService.Conversation): ChatService.Conversation {
        val byBlocked = has(c.lastFromUid)
        if (c.isGroup) return if (byBlocked) c.copy(lastMessage = null, lastFromUid = null) else c
        val blockedAt = c.participants.firstNotNullOfOrNull { since[it] } ?: return c
        val last = c.lastAtMillis
        if (!byBlocked || last == null || last <= blockedAt) return c.copy(unreadCount = 0)
        return c.copy(unreadCount = 0, lastMessage = null, lastFromUid = null, lastAtMillis = minOf(blockedAt, c.clearedAtMillis ?: blockedAt))
    }
}
