package com.meteomontana.android.domain.repository

/** A quién tengo bloqueado, según el servidor. Todo LANZA si no llega: sin conexión no se sabe, y no es lo mismo que nadie. */
interface BlockedPeopleRepository {
    suspend fun mine(): Set<String>
    suspend fun block(uid: String)
    suspend fun unblock(uid: String)
}
