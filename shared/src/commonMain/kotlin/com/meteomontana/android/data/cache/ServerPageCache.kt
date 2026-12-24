package com.meteomontana.android.data.cache

import com.meteomontana.db.MeteoMontanaDb
import kotlinx.coroutines.CancellationException
import kotlinx.datetime.Clock
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json

/**
 * Lo último bueno que mandó el servidor para una clave, para cuando no hay conexión. Usa la tabla clave → JSON del
 * feed (una tabla nueva borraría lo guardado sin conexión), que se vacía al cerrar sesión con [com.meteomontana.android.data.local.LocalCacheCleaner].
 */
class ServerPageCache(private val db: MeteoMontanaDb?) {
    private val json = Json { ignoreUnknownKeys = true }

    /** Pide con [fetch] y guarda; si falla, devuelve lo guardado y, si no hay nada, el fallo. */
    suspend fun <T> load(key: String, serializer: KSerializer<T>, fetch: suspend () -> T): T = try {
        fetch().also { put(key, serializer, it) }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        get(key, serializer) ?: throw e
    }

    fun <T> get(key: String, serializer: KSerializer<T>): T? = runCatching {
        db?.schemaQueries?.selectFeedPage(key)?.executeAsOneOrNull()?.let { json.decodeFromString(serializer, it.json) }
    }.getOrNull()

    fun <T> put(key: String, serializer: KSerializer<T>, value: T) {
        runCatching { db?.schemaQueries?.upsertFeedPage(key, json.encodeToString(serializer, value), Clock.System.now().toEpochMilliseconds()) }
    }
}
