package com.meteomontana.android.domain.port

import kotlinx.coroutines.flow.Flow

/**
 * Chat ABIERTO de una escuela: sin lista de participantes, cualquiera puede
 * leer y escribir — la contrapartida de mensajería de "Estoy aquí"
 * ([com.meteomontana.android.domain.model.SchoolPresence]). Distinto del
 * [ChatService] (1-a-1 / grupos cerrados de Quedadas): ese exige ser
 * miembro, este no.
 */
interface SchoolChatService {
    /**
     * En vivo, los últimos [limit] mensajes que no han caducado (`ChatMessages.recent`), del más antiguo al más nuevo. [schoolId] es el `chatId` del sitio (los rocódromos
     * van como `gym-7`). El nombre y la foto de quien escribe no vienen en el mensaje: se piden por su uid.
     */
    fun observeMessages(schoolId: String, limit: Int): Flow<List<ChatService.ChatMessage>>

    @Throws(Exception::class)
    suspend fun sendMessage(schoolId: String, text: String, replyTo: ChatService.ChatMessage?)

    companion object {
        /** Tope de letras de las reglas de Firestore para estos chats. */
        const val MAX_TEXT: Int = 500
    }
}
