package com.meteomontana.android.offline

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.meteomontana.android.data.api.KtorMeetupApi
import com.meteomontana.android.data.api.dto.MeetupDto
import com.meteomontana.android.data.repository.KtorMeetupRepository
import com.meteomontana.android.data.saved.MeetupCacheRepository
import com.meteomontana.android.domain.model.OfflineException
import com.meteomontana.android.domain.port.NetworkMonitor
import com.meteomontana.db.MeteoMontanaDb
import io.ktor.client.plugins.ResponseException
import io.ktor.http.HttpStatusCode
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException
import java.time.LocalDate

/** La copia de las quedadas es para cuando no hay red: ni tapa una respuesta vacía ni resucita una borrada (2026-12-26). */
class MeetupRepositoryTest {
    private lateinit var api: KtorMeetupApi
    private lateinit var cache: MeetupCacheRepository
    private lateinit var repo: KtorMeetupRepository

    private fun dto(id: String): MeetupDto {
        val day = LocalDate.now().plusDays(3).toString()
        return MeetupDto(
            id = id, schoolId = "esc", name = "Quedada $id", discipline = "BOULDER", privacy = "OPEN", memberCount = 1, creatorUid = "u",
            conversationId = "c$id", days = listOf(day), lastDay = day, expiresAt = "${day}T00:00:00", createdAt = "${day}T00:00:00"
        )
    }

    private fun http(status: HttpStatusCode): ResponseException = mockk(relaxed = true) { every { response.status } returns status }

    @Before fun setUp() = runTest {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        MeteoMontanaDb.Schema.create(driver)
        cache = MeetupCacheRepository(MeteoMontanaDb(driver))
        api = mockk()
        repo = KtorMeetupRepository(api, cache)
        cache.saveAll(listOf(dto("m1")))
    }

    private suspend fun failureOf(work: suspend () -> Unit): Throwable? = try { work(); null } catch (e: Throwable) { e }

    @Test fun `si nadie a quien sigo tiene quedadas, no salen las de todos`() = runTest {
        coEvery { api.getMeetups(null, null, "following") } returns emptyList()
        assertTrue(repo.getMeetups(null, null, "following").isEmpty())
    }

    @Test fun `sin red el filtro de seguidos falla y la lista completa sale de la copia`() = runTest {
        coEvery { api.getMeetups(any(), any(), any()) } throws IOException("sin red")
        assertTrue(failureOf { repo.getMeetups(null, null, "following") } is IOException)
        assertEquals(listOf("m1"), repo.getMeetups(null, null, null).map { it.id })
        val offline = KtorMeetupRepository(api, cache, mockk<NetworkMonitor> { every { isOnlineNow() } returns false })
        assertTrue(failureOf { offline.getMeetups(null, null, "following") } is OfflineException)
        assertEquals(1, offline.getMeetups(null, null, null).size)
    }

    /** Las fechas salían unos 25 años antes: toda la copia se daba por caducada nada más guardarla. */
    @Test fun `la copia guarda las que vienen y tira las pasadas`() = runTest {
        val next = dto("m2")
        val past = LocalDate.now().minusDays(9).toString()
        cache.saveAll(listOf(next, dto("vieja").copy(lastDay = past, expiresAt = "${past}T00:00:00")))
        assertEquals(setOf("m1", "m2"), cache.getAll().map { it.id }.toSet())
        assertEquals(LocalDate.parse(next.lastDay).toEpochDay() * 86_400_000L, cache.getById("m2")?.expiresAt)
    }

    @Test fun `una quedada borrada falla y sale de la copia`() = runTest {
        coEvery { api.getMeetup("m1") } throws http(HttpStatusCode.NotFound)
        assertTrue(failureOf { repo.getMeetup("m1") } is ResponseException)
        assertNull(cache.getById("m1"))
    }

    @Test fun `sin red o con el servidor caido se ve la copia, y sin copia falla`() = runTest {
        coEvery { api.getMeetup(any()) } throws IOException("sin red")
        assertEquals("m1", repo.getMeetup("m1")?.id)
        assertTrue(failureOf { repo.getMeetup("otra") } is IOException)
        coEvery { api.getMeetup("m1") } throws http(HttpStatusCode.BadGateway)
        assertEquals("m1", repo.getMeetup("m1")?.id)
    }

    @Test fun `cancelar no es un fallo de red`() = runTest {
        coEvery { api.getMeetup("m1") } throws CancellationException()
        assertTrue(failureOf { repo.getMeetup("m1") } is CancellationException)
    }
}
