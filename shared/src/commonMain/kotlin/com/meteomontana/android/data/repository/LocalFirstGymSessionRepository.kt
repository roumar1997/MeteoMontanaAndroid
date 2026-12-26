package com.meteomontana.android.data.repository

import com.meteomontana.android.data.api.KtorGymSessionApi
import com.meteomontana.android.data.api.dto.GymAscentStatsDto
import com.meteomontana.android.data.api.dto.GymAscentsRequestDto
import com.meteomontana.android.data.api.dto.GymSummaryDto
import com.meteomontana.android.data.api.dto.toDomainOrNull
import com.meteomontana.android.data.api.dto.toDomain
import com.meteomontana.android.data.api.dto.toDto
import com.meteomontana.android.domain.model.gym.BoardProblem
import com.meteomontana.android.domain.model.gym.BoardProblems
import com.meteomontana.android.domain.model.gym.GymAscent
import com.meteomontana.android.domain.model.gym.GymAscentStats
import com.meteomontana.android.domain.model.gym.GymDay
import com.meteomontana.android.domain.model.gym.GymPull
import com.meteomontana.android.domain.model.gym.GymSession
import com.meteomontana.android.domain.model.gym.GymTraining
import com.meteomontana.android.domain.model.gym.GymTrainingPeriod
import com.meteomontana.android.domain.model.gym.GymSessionSource
import com.meteomontana.android.domain.port.KeyValueStore
import com.meteomontana.android.domain.repository.GymSessionRepository
import io.ktor.client.plugins.ResponseException
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.Clock
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.todayIn
import kotlinx.serialization.json.Json

/**
 * Entrenos primero en el movil: apuntar o quitar funciona siempre (sin red y mientras el servidor no tenga las
 * rutas) y el servidor se avisa en segundo plano. [pull] une lo del servidor con lo local sin duplicar.
 * Nunca lanza por culpa de la red: la tarjeta del perfil tiene que verse aunque no haya servidor.
 *
 * [store] guarda lo de cada cuenta aparte; si mientras se espera al servidor entra otra persona, la respuesta se tira.
 */
class LocalFirstGymSessionRepository(
    private val api: KtorGymSessionApi,
    private val store: KeyValueStore,
    private val clock: () -> LocalDate = { Clock.System.todayIn(TimeZone.currentSystemDefault()) },
    private val currentUid: () -> String? = { null }
) : GymSessionRepository {
    private val saved = GymSessionStore(store)

    /** Subir lo pendiente, de uno en uno: volver la conexión y abrir el perfil coinciden. */
    private val syncing = Mutex()

    override fun today(): LocalDate = clock()

    override fun sessions(): List<GymSession> = saved.sessions()

    override fun pendingDays(): Set<GymDay> = saved.pending().keys

    override fun historyLoaded(gymId: Long): Boolean = saved.historyLoaded(boards = gymId == GymSession.NO_GYM)

    override suspend fun checkInToday(gymId: Long, source: GymSessionSource): GymSession {
        val day = GymDay(gymId, today())
        val existing = saved.find(day)
        val session = existing ?: GymSession(gymId, day.date, source, id = deletedId(day))
        if (existing == null) {
            saved.put(session)
            saved.mark(day, PendingChange.Upsert)
        }
        if (session.id == 0L || existing == null) return attempt { push(session, sendNames = true) } ?: session
        // Ya estaba: solo se avisa. Si se había quitado en otro móvil, el servidor da una nueva.
        val id = attempt { api.checkInToday(gymId).id } ?: 0L
        if (id != 0L && id != session.id) saved.find(day)?.let { saved.put(it.copy(id = id)) }
        return session
    }

    override suspend fun undoToday(gymId: Long) = delete(GymDay(gymId, today()))

    override suspend fun refresh(): List<GymSession> {
        pull()
        return sessions()
    }

    override suspend fun pull(): GymPull {
        syncPending()
        val before = saved.sessions()
        val (gyms, boards) = coroutineScope {
            val gyms = async { attempt { history() } }
            val boards = async { attempt { api.boardDays().mapNotNull { it.toDomainOrNull() } } }
            gyms.await() to boards.await()
        }
        val rescued = merge(gyms, before, boards = false) + merge(boards, before, boards = true)
        if (rescued.isNotEmpty()) syncPending()
        return GymPull(gyms = gyms != null, boards = boards != null)
    }

    /** Todo el historial (el perfil enseña totales de siempre). El servidor no da más de 800 días de una vez: o llegan todos los tramos, o ninguno. */
    private suspend fun history(): List<GymSession> = coroutineScope {
        // Hasta mañana: el «hoy» del servidor es el de Madrid.
        val end = today().plus(1, DateTimeUnit.DAY)
        generateSequence(FIRST_DAY) { it.plus(CHUNK_DAYS, DateTimeUnit.DAY) }.takeWhile { it <= end }.toList()
            .map { from -> async { api.mine(from.toString(), minOf(from.plus(CHUNK_DAYS - 1, DateTimeUnit.DAY), end).toString()) } }
            .awaitAll().flatten().mapNotNull { it.toDomainOrNull() }.distinctBy { it.day }
    }

    /** [remote] null = no ha llegado: lo del móvil se queda como está. Devuelve lo que hay que subir. */
    private fun merge(remote: List<GymSession>?, before: List<GymSession>, boards: Boolean): Set<GymDay> {
        if (remote == null) return emptySet()
        val (mine, rest) = saved.sessions().partition { it.hasGym != boards }
        val merged = GymHistoryMerge.merge(remote, mine, before.filter { it.hasGym != boards }, saved.pending(), firstTime = !saved.historyLoaded(boards))
        merged.rescued.forEach { saved.mark(it, PendingChange.Upsert) }
        saved.save(rest + merged.sessions)
        saved.markHistoryLoaded(boards)
        return merged.rescued
    }

    override suspend fun saveAscents(gymId: Long, date: LocalDate, ascents: List<GymAscent>, boardProblems: List<BoardProblem>?): GymSession {
        val day = GymDay(gymId, date)
        val clean = ascents.filter { it.count > 0 }
        val existing = saved.find(day) ?: GymSession(gymId, date, id = deletedId(day))
        // Editar un entreno hasta dejarlo a cero BORRA la sesion (en el movil y en el servidor).
        if (clean.isEmpty() && existing.ascents.isNotEmpty()) {
            delete(day)
            return GymSession(gymId, date)
        }
        if (clean.isEmpty() && !existing.hasGym) return existing
        val updated = existing.copy(ascents = clean, boardProblems = BoardProblems.prune(boardProblems ?: existing.boardProblems, clean))
        saved.put(updated)
        // Pendiente de subir hasta que el servidor lo confirme: sin red se reintenta al abrir la app o al volver la conexion.
        saved.mark(day, PendingChange.Upsert)
        return attempt { push(saved.find(day) ?: updated, sendNames = boardProblems != null) } ?: updated
    }

    private suspend fun delete(day: GymDay) {
        val change = PendingChange.Delete(saved.find(day)?.id ?: deletedId(day))
        saved.remove(day)
        saved.mark(day, change)
        attempt { push(day, change) }
    }

    /** Sube lo que se apunto sin red (altas, cambios y borrados). Lo que falla sigue pendiente para la proxima vez. */
    override suspend fun syncPending() = syncing.withLock {
        val uid = currentUid()
        for ((day, change) in saved.pending()) {
            if (currentUid() != uid) return@withLock
            when (change) {
                is PendingChange.Delete -> attempt { push(day, change) }
                PendingChange.Upsert -> {
                    val s = saved.find(day)
                    if (s == null) saved.clear(day) else attempt { push(s, sendNames = true) }
                }
            }
        }
    }

    /** Da de alta la sesion en el servidor si hace falta (hoy con /today; otro dia con la fecha explicita) y sube lo hecho. */
    private suspend fun push(s: GymSession, sendNames: Boolean): GymSession? {
        val uid = currentUid()
        if (!s.hasGym) { // «Solo board»: sin sesion en el servidor, el dia entero se sustituye (idempotente)
            api.putBoardDay(s.date.toString(), GymAscentsRequestDto(s.ascents.map { it.toDto() }, s.boardProblems.map { it.toDto() }))
            return confirm(uid, s, s)
        }
        var id = s.id
        if (id == 0L) {
            val made = if (s.date == today()) api.checkInToday(s.gymId) else api.checkInOn(s.gymId, s.date.toString())
            id = made.id
            if (id == 0L) return null
            // Solo se marca el día: si allí ya había algo apuntado, se queda.
            if (s.ascents.isEmpty()) return confirm(uid, s, (made.toDomainOrNull() ?: s).copy(id = id, gymId = s.gymId, date = s.date, source = s.source))
        }
        val body = GymAscentsRequestDto(s.ascents.map { it.toDto() }, if (sendNames) s.boardProblems.map { it.toDto() } else null)
        val remote = api.putAscents(id, body).toDomainOrNull()
        return confirm(uid, s, s.copy(id = id, ascents = remote?.ascents ?: s.ascents, boardProblems = remote?.boardProblems ?: s.boardProblems))
    }

    /** [sent] ya está en el servidor como [stored]. Si mientras tanto se ha vuelto a tocar ese día, sigue pendiente con lo último. */
    private fun confirm(uid: String?, sent: GymSession, stored: GymSession): GymSession? {
        if (currentUid() != uid) return null
        val now = saved.find(sent.day)
        when {
            now == sent -> { saved.put(stored); saved.clear(sent.day); return stored }
            now != null -> saved.put(now.copy(id = stored.id))
            saved.pending()[sent.day] is PendingChange.Delete -> saved.mark(sent.day, PendingChange.Delete(stored.id))
        }
        return now
    }

    private suspend fun push(day: GymDay, change: PendingChange.Delete) {
        val uid = currentUid()
        when {
            day.gymId == GymSession.NO_GYM -> api.putBoardDay(day.date.toString(), GymAscentsRequestDto(emptyList(), emptyList()))
            change.id != 0L -> deleteSession(change.id)
            day.date == today() -> api.undoToday(day.gymId)
            else -> api.mine(day.date.toString(), day.date.toString()).firstOrNull { it.gymId == day.gymId }?.let { deleteSession(it.id) }
        }
        if (currentUid() == uid && saved.pending()[day] == change) saved.clear(day)
    }

    /** Si ya no existe (se borró en otro móvil), está hecho. */
    private suspend fun deleteSession(id: Long) = try {
        api.deleteSession(id)
    } catch (e: ResponseException) {
        if (e.response.status != HttpStatusCode.NotFound) throw e else Unit
    }

    /** Un día borrado que aún no se ha quitado del servidor: si se vuelve a apuntar, es esa misma sesión. */
    private fun deletedId(day: GymDay): Long = (saved.pending()[day] as? PendingChange.Delete)?.id ?: 0L

    /** null si falla (sin red o sin ruta) o si al contestar ya ha entrado otra persona. */
    private suspend fun <T> attempt(call: suspend () -> T?): T? {
        val uid = currentUid()
        return try {
            call().takeIf { currentUid() == uid }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    override suspend fun summary(uidOrUsername: String): com.meteomontana.android.domain.model.gym.GymSummary? =
        try {
            val dto = api.summary(uidOrUsername)
            // La última copia buena queda guardada: sin conexión el perfil enseña lo último que se vio, no ceros.
            runCatching { store.putString(summaryKey(uidOrUsername), JSON.encodeToString(GymSummaryDto.serializer(), dto)) }
            dto.toDomain()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }

    override fun cachedSummary(uidOrUsername: String): com.meteomontana.android.domain.model.gym.GymSummary? =
        runCatching { store.getString(summaryKey(uidOrUsername)) }.getOrNull()
            ?.let { raw -> runCatching { JSON.decodeFromString(GymSummaryDto.serializer(), raw).toDomain() }.getOrNull() }

    override fun myCachedSummary(): com.meteomontana.android.domain.model.gym.GymSummary? = currentUid()?.let(::cachedSummary)

    private fun summaryKey(uidOrUsername: String) = "gym_summary_v1:$uidOrUsername"

    override suspend fun myHomeGym(): com.meteomontana.android.domain.model.gym.HomeGym? =
        api.homeGym().homeGym?.toDomain()

    override suspend fun setHomeGym(gymId: Long?): com.meteomontana.android.domain.model.gym.HomeGym? =
        api.putHomeGym(gymId).homeGym?.toDomain()

    override suspend fun myAscentOrder(): String? = api.ascentOrder().order?.takeIf { it.isNotBlank() }

    override suspend fun setAscentOrder(order: String): String? = api.putAscentOrder(order).order?.takeIf { it.isNotBlank() }

    override suspend fun myGymOrder(): String? = api.gymOrder().order?.takeIf { it.isNotBlank() }

    override suspend fun setGymOrder(order: String): String? = api.putGymOrder(order).order?.takeIf { it.isNotBlank() }

    override suspend fun ascentStats(uid: String, period: GymTrainingPeriod, date: LocalDate, gymId: Long?): GymAscentStats =
        try {
            api.ascentStats(uid, period.name, date.toString(), gymId).toDomainOrNull()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        } ?: GymTraining.stats(sessions(), period, date, gymId)

    companion object {
        /** Antes no había app. */
        private val FIRST_DAY = LocalDate(2020, 1, 1)
        private const val CHUNK_DAYS = 700
        private val JSON = Json { ignoreUnknownKeys = true; coerceInputValues = true }

        /** Las claves que son de cada cuenta. */
        val KEYS: Set<String> = GymSessionStore.KEYS
    }
}
