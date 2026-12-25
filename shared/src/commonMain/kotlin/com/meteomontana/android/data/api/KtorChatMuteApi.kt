package com.meteomontana.android.data.api

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import kotlinx.serialization.Serializable

/** Mis chats silenciados. Quién soy lo dice el token, nunca el cuerpo. */
class KtorChatMuteApi(private val client: HttpClient) {

    @Serializable
    data class ChatMutesDto(val convIds: List<String> = emptyList())

    @Serializable
    data class ChangeRequest(val mute: List<String>, val unmute: List<String>)

    @Throws(Exception::class)
    suspend fun mine(): ChatMutesDto = client.get("me/chat-mutes").body()

    @Throws(Exception::class)
    suspend fun change(req: ChangeRequest): ChatMutesDto = client.put("me/chat-mutes") { setBody(req) }.body()
}
