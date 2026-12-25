package com.meteomontana.android.data.repository

import com.meteomontana.android.data.api.KtorChatMuteApi
import com.meteomontana.android.domain.repository.ChatMuteRepository

class KtorChatMuteRepository(private val api: KtorChatMuteApi) : ChatMuteRepository {
    override suspend fun mine(): Set<String> = api.mine().convIds.toSet()

    override suspend fun change(mute: Set<String>, unmute: Set<String>): Set<String> =
        api.change(KtorChatMuteApi.ChangeRequest(mute.toList(), unmute.toList())).convIds.toSet()
}
