package com.meteomontana.android.data.repository

import com.meteomontana.android.data.api.KtorModerationApi
import com.meteomontana.android.domain.repository.BlockedPeopleRepository

class KtorBlockedPeopleRepository(private val api: KtorModerationApi) : BlockedPeopleRepository {
    override suspend fun mine(): Set<String> = api.getBlocked()
    override suspend fun block(uid: String) = api.blockUser(uid)
    override suspend fun unblock(uid: String) = api.unblockUser(uid)
}
