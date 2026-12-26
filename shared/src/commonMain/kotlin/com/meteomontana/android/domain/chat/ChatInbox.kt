package com.meteomontana.android.domain.chat

import com.meteomontana.android.domain.port.ChatService
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/** Mis conversaciones para la lista de chats y el globo de sin leer, ya sin el ruido de quien tengo bloqueado. */
class ChatInbox(private val chat: ChatService, private val blocked: BlockedPeople) {
    /** En vivo. De paso se pregunta al servidor a quién tengo bloqueado, por si lo hice en otro móvil. */
    fun conversations(): Flow<List<ChatService.Conversation>> = channelFlow {
        launch { blocked.refresh() }
        combine(chat.observeMyConversations(), blocked.observe()) { convs, list -> convs.map(list::quiet) }.collect { send(it) }
    }
}
