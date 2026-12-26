package com.meteomontana.android.offline

import android.app.Application
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import com.meteomontana.android.data.api.dto.CreateJournalRequest
import com.meteomontana.android.data.local.JournalDoneStore
import com.meteomontana.android.data.local.JournalProjectStore
import com.meteomontana.android.data.local.SharedPrefsKeyValueStore
import com.meteomontana.android.data.outbox.JournalOutbox
import com.meteomontana.android.data.outbox.OutboxRepository
import com.meteomontana.android.data.outbox.OutboxType
import com.meteomontana.android.domain.model.Block
import com.meteomontana.android.domain.model.BlockLine
import com.meteomontana.android.domain.model.JournalSession
import com.meteomontana.android.domain.model.LineSearchHit
import com.meteomontana.android.domain.port.NetworkMonitor
import com.meteomontana.android.domain.usecase.assistant.AssistantActions
import com.meteomontana.android.domain.usecase.journal.AchievementsCalculator
import com.meteomontana.android.domain.usecase.journal.DeleteJournalEntryUseCase
import com.meteomontana.android.domain.usecase.journal.GetMyJournalUseCase
import com.meteomontana.android.domain.usecase.journal.RockFilter
import com.meteomontana.android.domain.usecase.journal.RockLog
import com.meteomontana.android.ui.assistant.PendingAction
import com.meteomontana.android.ui.assistant.AssistantActionRunner
import com.meteomontana.android.ui.screens.detail.JournalTickController
import com.meteomontana.db.MeteoMontanaDb
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.IOException

/**
 * De proyecto a hecha por el camino de verdad: el proyecto se borra del servidor, y aun así Estadísticas y los logros saben que lo era.
 * Con conexión, sin ella y desde el asistente.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class ProjectDoneTest {
    private val app: Application get() = RuntimeEnvironment.getApplication()
    private val driver = AndroidSqliteDriver(MeteoMontanaDb.Schema, app, name = null)
    private lateinit var outbox: OutboxRepository
    private lateinit var journal: JournalOutbox
    private lateinit var ticks: JournalTickController
    private lateinit var done: JournalDoneStore
    private lateinit var projects: JournalProjectStore

    private val server = mutableListOf<JournalSession>()
    /** La última copia del diario en el móvil: es lo que se lee sin conexión. */
    private var copy = emptyList<JournalSession>()
    private val online = MutableStateFlow(true)
    private val line = BlockLine(id = "l1", name = "Techo", grade = "6a", startType = null, linePath = null, sortOrder = 0, photoPath = null)
    private val block = Block(
        id = "b", schoolId = "s", type = "BLOCK", name = "1", lat = 0.0, lon = 0.0, photoPath = null, description = null, createdByUid = "", createdAt = "",
        lines = listOf(line)
    )

    private fun entry(id: String, date: String, status: String, since: String? = null) =
        JournalSession(id, "s", "Escuela", null, "Techo", "6a", null, date, "", "BOULDER", "l1", status, projectSince = since)

    private fun read(): List<JournalSession> { if (!online.value) throw IOException("sin red"); return server.toList() }
    private fun known(): List<JournalSession> { if (online.value) copy = server.toList(); return copy }
    private fun erase(id: String) { if (!online.value) throw IOException("sin red"); server.removeAll { it.id == id } }

    private val getMine = mockk<GetMyJournalUseCase> { coEvery { this@mockk.invoke() } answers { known() } }

    @Before fun setUp() {
        outbox = OutboxRepository(MeteoMontanaDb(driver), { "ana" })
        journal = JournalOutbox(outbox, ::read, { r ->
            if (!online.value) throw IOException("sin red")
            server += entry("new${server.size}", r.date, r.status ?: "DONE", r.projectSince)
        }, ::erase, { online.value })
        done = JournalDoneStore(SharedPrefsKeyValueStore(app, "done"))
        projects = JournalProjectStore(SharedPrefsKeyValueStore(app, "projects"))
        ticks = controller()
    }

    private fun controller() = JournalTickController(
        getMine, journal, mockk<DeleteJournalEntryUseCase> { coEvery { this@mockk.invoke(any()) } answers { erase(firstArg()) } }, mockk(relaxed = true),
        done, projects, outbox, mockk<NetworkMonitor> { every { isOnline } returns online }
    )

    @After fun tearDown() { driver.close() }

    private suspend fun markDone(day: String) =
        ticks.toggleLine(block, line, 0, "Escuela", null, markDone = true, ticks.doneViaKeys().first(), ticks.projectViaKeys().first(), sessionDate = day).getOrThrow()

    private fun assertFell(since: String, day: String) {
        assertEquals("solo queda la hecha", listOf(Triple("DONE", day, since)), server.map { Triple(it.status, it.date, it.projectSince) })
        assertEquals(1, RockLog(server).summary(RockFilter(), "2026-12-20").projectsFallen)
        assertEquals(day, AchievementsCalculator.compute(server, emptyMap(), "2026-12-20").first { it.id == "projects_1" }.unlockedOn)
        assertTrue(projects.current().isEmpty())
    }

    @Test fun `con conexion`() = runTest {
        server += entry("p", "2026-11-01", "PROJECT")
        ticks.refresh()
        markDone("2026-12-05")
        assertFell("2026-11-01", "2026-12-05")
    }

    @Test fun `sin conexion y con la app recien abierta`() = runTest {
        server += entry("p", "2026-11-01", "PROJECT")
        ticks.refresh()
        online.value = false
        ticks = controller()   // el diario aún no se ha cargado en esta sesión
        markDone("2026-12-05")
        online.value = true
        journal.flush()
        assertFell("2026-11-01", "2026-12-05")
        assertTrue(outbox.all().isEmpty())
    }

    @Test fun `el proyecto y el encadene, los dos sin conexion`() = runTest {
        online.value = false
        ticks.toggleProject(block, line, 0, "Escuela", null, markProject = true, emptySet(), emptySet()).getOrThrow()
        val today = java.time.LocalDate.now().toString()
        markDone(today)
        online.value = true
        journal.flush()
        assertFell(today, today)
    }

    @Test fun `lo que encolo una version anterior tambien lo dice`() = runTest {
        server += entry("p", "2026-11-01", "PROJECT")
        outbox.enqueue(OutboxType.JOURNAL, "s", """{"schoolId":"s","blockName":"Techo","date":"2026-12-05","lineId":"l1","status":"DONE"}""")
        journal.flush()
        assertFell("2026-11-01", "2026-12-05")
    }

    @Test fun `una linea que no era proyecto no dice nada`() = runTest {
        ticks.refresh()
        markDone("2026-12-05")
        assertNull(server.single().projectSince)
        assertTrue(journal.recordAscent(CreateJournalRequest(schoolId = "s", blockName = "Otra", date = "2026-12-06", lineId = "l2", status = "DONE"), server.toList()))
        assertNull(server.last().projectSince)
    }

    private fun assistant() = AssistantActionRunner(journal, getMine, done, projects, mockk(), mockk(), mockk(), mockk())

    private val action = PendingAction(
        id = 1, kind = "LOG_DONE", schoolId = "s", schoolName = "Escuela", date = "2026-12-05",
        hit = LineSearchHit(
            schoolId = "s", schoolName = "Escuela", blockId = "b", blockName = "1", lineId = "l1", lineName = "Techo", grade = "6a",
            sectorName = null, photoPath = null, linePath = null, startType = null, discipline = "BOULDER"
        )
    )

    @Test fun `desde el asistente con conexion`() = runTest {
        server += entry("p", "2026-11-01", "PROJECT")
        ticks.refresh()
        assistant().log(action, mockk(relaxed = true))
        assertFell("2026-11-01", "2026-12-05")
        assertTrue(AssistantActions.doneKey(action.hit!!) in done.current())
    }

    @Test fun `desde el asistente sin conexion`() = runTest {
        server += entry("p", "2026-11-01", "PROJECT")
        ticks.refresh()
        online.value = false
        assistant().log(action, mockk(relaxed = true))
        online.value = true
        journal.flush()
        assertFell("2026-11-01", "2026-12-05")
    }
}
