package com.meteomontana.android.data.repository

import kotlinx.coroutines.CancellationException

/** Pide [ids] por tandas de [size] y junta lo que llegue. Una tanda que falla no tira las demás; si fallan todas, sube el error. */
internal suspend fun <T> inBatches(ids: List<String>, size: Int, request: suspend (List<String>) -> List<T>): List<T> {
    var failure: Exception? = null
    var answered = ids.isEmpty()
    val all = ids.chunked(size).flatMap { batch ->
        try {
            request(batch).also { answered = true }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            failure = e
            emptyList()
        }
    }
    if (!answered) failure?.let { throw it }
    return all
}
