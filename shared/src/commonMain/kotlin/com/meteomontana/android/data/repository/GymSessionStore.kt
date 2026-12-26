package com.meteomontana.android.data.repository

import com.meteomontana.android.data.api.dto.GymSessionDto
import com.meteomontana.android.data.api.dto.toDomainOrNull
import com.meteomontana.android.data.api.dto.toDto
import com.meteomontana.android.domain.model.gym.GymDay
import com.meteomontana.android.domain.model.gym.GymSession
import com.meteomontana.android.domain.port.KeyValueStore
import kotlinx.datetime.LocalDate
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/** Un cambio hecho en el móvil que el servidor aún no ha confirmado. */
internal sealed interface PendingChange {
    /** Alta o cambio: vale la sesión del móvil. */
    data object Upsert : PendingChange
    /** Borrado de la sesión [id] (0 = no se sabe cuál es en el servidor). */
    data class Delete(val id: Long) : PendingChange
}

/** Los entrenos guardados en el móvil, lo que falta por subir y si alguna vez se ha bajado el historial entero. */
internal class GymSessionStore(private val store: KeyValueStore) {

    fun sessions(): List<GymSession> {
        val raw = read(SESSIONS) ?: return emptyList()
        return runCatching { JSON.decodeFromString(LIST, raw) }.getOrNull().orEmpty().mapNotNull { it.toDomainOrNull() }
    }

    fun find(day: GymDay): GymSession? = sessions().firstOrNull { it.day == day }

    fun save(sessions: List<GymSession>) = write(SESSIONS, JSON.encodeToString(LIST, sessions.map { it.toDto() }))

    fun put(session: GymSession) = save(sessions().filterNot { it.day == session.day } + session)

    fun remove(day: GymDay) = save(sessions().filterNot { it.day == day })

    fun pending(): Map<GymDay, PendingChange> {
        val raw = read(PENDING) ?: return emptyMap()
        return runCatching { JSON.decodeFromString(MARKS, raw) }.getOrNull().orEmpty().mapNotNull { (key, op) -> dayOf(key)?.let { it to changeOf(op) } }.toMap()
    }

    fun mark(day: GymDay, change: PendingChange) = savePending(pending() + (day to change))

    fun clear(day: GymDay) = savePending(pending() - day)

    /** false = aquí solo está lo apuntado en este móvil. Los días «Solo board» se bajan aparte. */
    fun historyLoaded(boards: Boolean): Boolean = read(loadedKey(boards)) == LOADED

    fun markHistoryLoaded(boards: Boolean) = write(loadedKey(boards), LOADED)

    private fun loadedKey(boards: Boolean) = if (boards) BOARDS_LOADED else GYMS_LOADED

    private fun savePending(changes: Map<GymDay, PendingChange>) = write(
        PENDING,
        JSON.encodeToString(MARKS, changes.entries.associate { (day, change) ->
            "${day.gymId}|${day.date}" to when (change) {
                PendingChange.Upsert -> UPSERT
                is PendingChange.Delete -> DELETE + change.id
            }
        })
    )

    private fun changeOf(op: String): PendingChange =
        if (op.startsWith(DELETE)) PendingChange.Delete(op.removePrefix(DELETE).toLongOrNull() ?: 0L) else PendingChange.Upsert

    private fun dayOf(key: String): GymDay? =
        runCatching { GymDay(key.substringBefore('|').toLong(), LocalDate.parse(key.substringAfter('|'))) }.getOrNull()

    private fun read(key: String): String? = runCatching { store.getString(key) }.getOrNull()?.takeIf { it.isNotBlank() }

    private fun write(key: String, value: String) { runCatching { store.putString(key, value) } }

    companion object {
        private const val SESSIONS = "gym_sessions_v1"
        /** gymId|fecha -> U (alta o cambio) o D<id> (borrado). */
        private const val PENDING = "gym_sessions_pending_v1"
        private const val GYMS_LOADED = "gym_history_loaded_v1"
        private const val BOARDS_LOADED = "gym_board_history_loaded_v1"
        private const val LOADED = "1"
        private const val UPSERT = "U"
        private const val DELETE = "D"
        private val MARKS = MapSerializer(String.serializer(), String.serializer())
        private val LIST = ListSerializer(GymSessionDto.serializer())
        private val JSON = Json { ignoreUnknownKeys = true; coerceInputValues = true }

        /** Las claves que son de cada cuenta. */
        val KEYS = setOf(SESSIONS, PENDING, GYMS_LOADED, BOARDS_LOADED)
    }
}
