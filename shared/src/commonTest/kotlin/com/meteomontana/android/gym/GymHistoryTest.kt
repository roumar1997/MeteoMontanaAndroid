package com.meteomontana.android.gym

import com.meteomontana.android.data.api.KtorGymSessionApi
import com.meteomontana.android.data.local.AccountKeyValueStore
import com.meteomontana.android.data.repository.LocalFirstGymSessionRepository
import com.meteomontana.android.domain.model.gym.GymAscent
import com.meteomontana.android.domain.model.gym.GymDay
import com.meteomontana.android.domain.model.gym.GymSession
import com.meteomontana.android.domain.port.KeyValueStore
import com.meteomontana.android.domain.usecase.gym.GetGymSummaryUseCase
import com.meteomontana.android.domain.usecase.gym.GymTrainingUseCase
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.respondError
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** El historial del servidor llega al móvil, y lo del móvil no pisa ni se pierde. */
class GymHistoryTest {
    private val today = LocalDate(2026, 12, 26)
    private val old = LocalDate(2021, 3, 4)

    private class MemStore : KeyValueStore {
        val map = HashMap<String, String>()
        override fun getString(key: String) = map[key]
        override fun putString(key: String, value: String) { map[key] = value }
        override fun remove(key: String) { map.remove(key) }
    }

    /** Como el de verdad: 400 si se piden más de 800 días, y cada tramo devuelve lo suyo. */
    private inner class Server {
        var online = true
        var boardsFail = false
        var gymsFailFrom: String? = null
        val sessions = mutableMapOf(old.toString() to "azul")
        var summary = """{"sessions":1,"gyms":1,"ascents":1}"""
        val puts = mutableListOf<String>()

        private fun row(date: String, key: String) = """{"id":${date.filter { it.isDigit() }},"gymId":7,"date":"$date","ascents":[{"key":"$key","count":1}]}"""

        fun api() = KtorGymSessionApi(HttpClient(MockEngine { req ->
            if (!online) error("sin red")
            val json = headersOf(HttpHeaders.ContentType, "application/json")
            val path = req.url.encodedPath
            when {
                req.method == HttpMethod.Put -> { puts += path; respond(row(path.split('/').let { today.toString() }, "verde"), HttpStatusCode.OK, json) }
                req.method == HttpMethod.Post -> respond("""{"id":99,"gymId":7,"date":"$today"}""", HttpStatusCode.OK, json)
                path.endsWith("board-sessions") -> if (boardsFail) respondError(HttpStatusCode.InternalServerError) else respond("[]", HttpStatusCode.OK, json)
                path.contains("summary") -> respond(summary, HttpStatusCode.OK, json)
                else -> {
                    val from = req.url.parameters["from"]!!
                    val to = req.url.parameters["to"]!!
                    if (LocalDate.parse(from).daysUntil(LocalDate.parse(to)) > 800 || from == gymsFailFrom) respondError(HttpStatusCode.BadRequest)
                    else respond(sessions.filterKeys { it in from..to }.map { (d, k) -> row(d, k) }.joinToString(",", "[", "]"), HttpStatusCode.OK, json)
                }
            }
        }) {
            expectSuccess = true
            install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
            install(io.ktor.client.plugins.DefaultRequest) { headers.append(HttpHeaders.ContentType, "application/json") }
        })
    }

    private val store = MemStore()
    private val server = Server()
    private var uid: String? = "ana"

    private fun repo() = LocalFirstGymSessionRepository(
        server.api(), AccountKeyValueStore(store, LocalFirstGymSessionRepository.KEYS) { uid }, { today }, { uid }
    )

    @Test
    fun `llega lo de hace años aunque el servidor no de mas de 800 dias`() = runTest {
        val r = repo()
        assertTrue(r.pull().gyms)
        assertEquals(listOf(old), r.sessions().map { it.date })
        assertTrue(r.historyLoaded(7))
    }

    @Test
    fun `si falla un tramo no se toca nada del movil`() = runTest {
        val r = repo()
        server.online = false
        r.saveAscents(7, today, listOf(GymAscent("verde", 2)))
        server.online = true
        server.gymsFailFrom = "2020-01-01"
        assertFalse(r.pull().gyms)
        assertEquals(listOf(today), r.sessions().map { it.date })
        assertFalse(r.historyLoaded(7))
    }

    @Test
    fun `la primera vez se sube lo que el servidor no conoce y despues manda el`() = runTest {
        // Guardado por una versión anterior: sin id y sin marca de pendiente.
        store.map["gym_sessions_v1"] = """[{"id":0,"gymId":7,"date":"2026-12-20","ascents":[{"key":"rojo","count":3}]}]"""
        val r = repo()
        r.pull()
        assertEquals(setOf(old, LocalDate(2026, 12, 20)), r.sessions().map { it.date }.toSet())
        assertEquals(1, server.puts.size)
        // Subido, pero luego borrado en otro móvil: se va también de aquí.
        r.pull()
        assertEquals(listOf(old), r.sessions().map { it.date })
    }

    @Test
    fun `si fallan los dias de board no se borran`() = runTest {
        val r = repo()
        server.online = false
        r.saveAscents(GymSession.NO_GYM, today, listOf(GymAscent("board:kilter:6c:40", 1)))
        server.online = true
        server.boardsFail = true
        assertFalse(r.pull().boards)
        assertTrue(r.sessions().any { it.gymId == GymSession.NO_GYM })
    }

    @Test
    fun `lo de una cuenta no lo ve ni lo sube la siguiente`() = runTest {
        server.online = false
        repo().saveAscents(7, today, listOf(GymAscent("verde", 2)))
        uid = "luis"
        server.online = true
        server.sessions.clear()
        val r = repo()
        assertTrue(r.sessions().isEmpty())
        r.syncPending()
        assertTrue(server.puts.isEmpty())
        uid = "ana"
        assertEquals(setOf(GymDay(7, today)), repo().pendingDays())
    }

    @Test
    fun `un dia que esta en el servidor y no aqui no se puede pisar sin red`() = runTest {
        server.summary = """{"sessions":2,"gyms":1,"ascents":2,"byGym":[{"gymId":7,"sessions":2,"ascents":2,"days":[{"date":"2026-12-20"},{"date":"2021-03-04"}]}]}"""
        GetGymSummaryUseCase(repo()).remote("ana")
        server.online = false
        val training = GymTrainingUseCase(repo())
        assertFalse(training.loadDay(7, LocalDate(2026, 12, 20)))
        assertTrue(training.loadDay(7, today))
        server.online = true
        assertTrue(training.loadDay(7, old))
        assertEquals(1, training.session(7, old)?.ascents?.size)
    }

    @Test
    fun `lo apuntado y lo borrado sin red se ve en el resumen`() = runTest {
        server.summary = """{"sessions":40,"gyms":1,"ascents":90,"maxGrade":null,"items":[{"key":"azul","count":90}],
            "byGym":[{"gymId":7,"name":"Sala","sessions":40,"ascents":90,"items":[{"key":"azul","count":90}],
            "days":[{"date":"2026-12-20","items":[{"key":"azul","count":4}]}]}]}"""
        val r = repo()
        val summary = GetGymSummaryUseCase(r)
        summary.remote("ana")
        server.online = false
        r.saveAscents(7, today, listOf(GymAscent("verde", 2)))
        var s = summary.offline("ana")
        assertEquals(41 to 92, s.sessions to s.ascents)
        assertEquals("Sala", s.byGym.single().name)
        assertEquals(listOf("2026-12-26", "2026-12-20"), s.byGym.single().days.map { it.date })
        r.undoToday(7)
        s = summary.offline("ana")
        assertEquals(40 to 90, s.sessions to s.ascents)
        // Cambiar un día que ya contaba: se quitan sus 4 y entra 1.
        r.saveAscents(7, LocalDate(2026, 12, 20), listOf(GymAscent("verde", 1)))
        s = summary.offline("ana")
        assertEquals(40 to 87, s.sessions to s.ascents)
        assertEquals(mapOf("azul" to 86, "verde" to 1), s.items.associate { it.key to it.count })
    }

    @Test
    fun `con el historial entero lo borrado sin red desaparece`() = runTest {
        val r = repo()
        r.pull()
        val summary = GetGymSummaryUseCase(r)
        summary.remote("ana")
        server.online = false
        r.saveAscents(7, old, emptyList())
        assertEquals(0, summary.offline("ana").sessions)
    }
}
