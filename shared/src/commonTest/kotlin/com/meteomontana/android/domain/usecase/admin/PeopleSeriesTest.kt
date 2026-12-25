package com.meteomontana.android.domain.usecase.admin

import com.meteomontana.android.data.api.KtorModerationApi
import com.meteomontana.android.data.api.buildApiHttpClient
import com.meteomontana.android.data.repository.KtorModerationRepository
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.Clock
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails

/** «Gente en la app»: el servidor solo cuenta día a día, así que los periodos se montan aquí. */
class PeopleSeriesTest {
    private val asked = mutableListOf<String>()

    private fun user(uid: String, seen: String) = """{"uid":"$uid","lastSeen":"$seen","openCount":2}"""
    private fun day(vararg users: String) = """{"totalOpens":${users.size * 2},"users":[${users.joinToString(",")}]}"""

    private fun useCase(status: HttpStatusCode = HttpStatusCode.OK, days: Map<String, String>): GetPeopleSeriesUseCase {
        val engine = MockEngine { req ->
            val date = req.url.parameters["date"]!!
            asked += date
            respond(days[date] ?: day(), status, headersOf(HttpHeaders.ContentType, "application/json"))
        }
        val repo = KtorModerationRepository(KtorModerationApi(buildApiHttpClient("https://x/", engine) { "tok" }))
        val now = object : Clock { override fun now() = Instant.parse("2026-12-25T10:30:00Z") }
        return GetPeopleSeriesUseCase(repo, now, TimeZone.of("Europe/Madrid"))
    }

    private val days = mapOf(
        "2026-12-25" to day(user("a", "2026-12-25T09:10:00"), user("b", "2026-12-25T09:50:00"), user("c", "2026-12-25T07:00:00")),
        "2026-12-24" to day(user("a", "2026-12-25T09:10:00"), user("d", "2026-12-24T20:00:00"))
    )

    @Test fun `hoy se reparte por la hora local de la ultima entrada`() = runTest {
        val s = useCase(days = days)(1)
        assertEquals(12, s.points.size)          // de las 0 a las 11 de Madrid
        assertEquals(2, s.points[10].people)
        assertEquals(1, s.points[8].people)
        assertEquals(10, s.peak)
        assertEquals(3, s.people)
        assertEquals(2, s.previous)
    }

    @Test fun `en 7 dias cada persona cuenta una vez aunque entre varios dias`() = runTest {
        val s = useCase(days = days)(7)
        assertEquals(7, s.points.size)
        assertEquals("2026-12-19", s.points.first().from)
        assertEquals(listOf(2, 3), s.points.takeLast(2).map { it.people })
        assertEquals(4, s.people)
    }

    @Test fun `3 meses va por semanas y los dias cerrados no se vuelven a pedir`() = runTest {
        val series = useCase(days = days)
        val s = series(90)
        assertEquals(13, s.points.size)
        assertEquals("2026-12-19", s.points.last().from)
        assertEquals("2026-12-25", s.points.last().to)
        assertEquals(4, s.points.last().people)
        assertEquals(6L + 4L, s.points.last().opens)
        asked.clear()
        series(30)
        assertEquals(listOf("2026-12-25"), asked)
    }

    @Test fun `si el servidor falla, falla, no salen ceros`() = runTest {
        assertFails { useCase(HttpStatusCode.InternalServerError, days)(7) }
    }
}
