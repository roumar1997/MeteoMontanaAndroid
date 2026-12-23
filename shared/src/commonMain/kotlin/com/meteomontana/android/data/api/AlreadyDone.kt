package com.meteomontana.android.data.api

import io.ktor.client.plugins.ResponseException
import io.ktor.http.HttpStatusCode

/** Para lo que da igual hacer dos veces: un 409 («ya estaba») cuenta como hecho; cualquier otro fallo sigue adelante. */
internal suspend fun alreadyDoneIsFine(call: suspend () -> Unit) {
    try {
        call()
    } catch (e: ResponseException) {
        if (e.response.status != HttpStatusCode.Conflict) throw e
    }
}
