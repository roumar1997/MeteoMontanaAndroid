package com.meteomontana.android.domain.chat

import com.meteomontana.android.domain.port.ChatService
import com.meteomontana.android.domain.repository.ChatPushRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async

/**
 * Manda un mensaje y su aviso. Va en un ámbito de la app y no de la pantalla: si se sale del chat nada más enviar, el aviso
 * también tiene que salir. Quien llama puede esperar el resultado; si deja de esperar, el envío sigue.
 */
class ChatSender(
    private val chat: ChatService,
    private val push: ChatPushRepository,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
) {
    /** [exists]: ya hay conversación y se escribe directo (sin red, sale al volver). Una nueva la tiene que crear el servidor. */
    @Throws(Exception::class)
    suspend fun toPerson(uid: String, text: String, reply: ChatService.ChatMessage?, exists: Boolean) = finish {
        if (!exists) push.startConversation(uid)
        chat.sendMessage(uid, text, reply?.id, reply?.text, reply?.fromUid)
        notify { push.notifyMessage(uid, ChatLinks.preview(text)) }
    }

    @Throws(Exception::class)
    suspend fun toGroup(convId: String, text: String, reply: ChatService.ChatMessage?) = finish {
        chat.sendGroupMessage(convId, text, reply?.id, reply?.text, reply?.fromUid)
        notify { push.notifyGroup(convId, ChatLinks.preview(text)) }
    }

    private suspend fun finish(work: suspend () -> Unit) = scope.async { work() }.await()

    /** Si el aviso falla, el mensaje ya ha llegado. */
    private suspend fun notify(send: suspend () -> Unit) {
        try { send() } catch (e: CancellationException) { throw e } catch (_: Exception) { }
    }
}
