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
import com.meteomontana.android.domain.port.NetworkMonitor
import com.meteomontana.android.domain.usecase.journal.DeleteJournalEntryUseCase
import com.meteomontana.android.domain.usecase.journal.GetMyJournalUseCase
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.IOException

/** Quitar y volver a apuntar una línea sin conexión: volvía a salir como hecha, porque apuntarla cancelaba el borrado. */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class JournalOutboxTest {
    /** El de Android y en memoria: Robolectric no deja ver el de JDBC. Crea él solo las tablas. */
    private val driver = AndroidSqliteDriver(MeteoMontanaDb.Schema, RuntimeEnvironment.getApplication(), name = null)
    private lateinit var outbox: OutboxRepository
    private lateinit var journal: JournalOutbox
    private lateinit var ticks: JournalTickController

    /** El diario del servidor. */
    private val server = mutableListOf<JournalSession>()
    private val online = MutableStateFlow(true)
    private var deleteFails = false
    private val line = BlockLine(id = "l1", name = "Techo", grade = "6a", startType = null, linePath = null, sortOrder = 0, photoPath = null)
    private val block = Block(
        id = "b", schoolId = "s", type = "BLOCK", name = "1", lat = 0.0, lon = 0.0, photoPath = null, description = null, createdByUid = "", createdAt = "",
        lines = listOf(line)
    )

    private fun entry(id: String, date: String, status: String = "DONE") =
        JournalSession(id, "s", "Escuela", null, "Techo", "6a", null, date, "", "BOULDER", "l1", status)

    private fun read(): List<JournalSession> { if (!online.value) throw IOException("sin red"); return server.toList() }
    private fun erase(id: String) { if (!online.value || deleteFails) throw IOException("no se pudo"); server.removeAll { it.id == id } }
    private fun request(date: String, status: String = "DONE") = CreateJournalRequest(schoolId = "s", blockName = "Techo", date = date, lineId = "l1", status = status)

    @Before fun setUp() {
        outbox = OutboxRepository(MeteoMontanaDb(driver), { "ana" })
        journal = JournalOutbox(outbox, ::read, { r ->
            if (!online.value) throw IOException("sin red")
            server += entry("new${server.size}", r.date, r.status ?: "DONE")
        }, ::erase, { online.value })
        fun file(name: String) = SharedPrefsKeyValueStore(RuntimeEnvironment.getApplication(), name)
        ticks = JournalTickController(
            mockk<GetMyJournalUseCase> { coEvery { this@mockk.invoke() } answers { read() } }, journal,
            mockk<DeleteJournalEntryUseCase> { coEvery { this@mockk.invoke(any()) } answers { erase(firstArg()) } }, mockk(relaxed = true),
            JournalDoneStore(file("done")), JournalProjectStore(file("projects")), outbox, mockk<NetworkMonitor> { every { isOnline } returns online }
        )
    }

    @After fun tearDown() { driver.close() }

    private suspend fun done() = ticks.doneViaKeys().first()
    private suspend fun projects() = ticks.projectViaKeys().first()

    @Test fun `quitar una hecha y ponerla en proyecto sin conexion`() = runTest {
        server += entry("d", "2026-12-01")
        ticks.refresh()
        online.value = false
        ticks.toggleLine(block, line, 0, "Escuela", null, markDone = false, done(), projects()).getOrThrow()
        ticks.toggleProject(block, line, 0, "Escuela", null, markProject = true, done(), projects()).getOrThrow()
        assertTrue("el ✓ no puede volver", done().isEmpty())
        assertEquals(setOf("s|#l1"), projects())
        online.value = true
        // Con conexión, antes de vaciar la cola: tampoco.
        ticks.refresh()
        assertTrue(done().isEmpty())
        journal.flush()
        assertEquals(listOf("PROJECT"), server.map { it.status })
        assertTrue(outbox.all().isEmpty())
    }

    @Test fun `quitarla y apuntarla otro dia deja solo la nueva`() = runTest {
        server += entry("d", "2026-12-01")
        ticks.refresh()
        online.value = false
        ticks.toggleLine(block, line, 0, "Escuela", null, markDone = false, done(), projects()).getOrThrow()
        ticks.toggleLine(block, line, 0, "Escuela", null, markDone = true, done(), projects(), sessionDate = "2026-12-05").getOrThrow()
        assertEquals(setOf("s|#l1"), done())
        online.value = true
        journal.flush()
        assertEquals(listOf("2026-12-05"), server.map { it.date })
    }

    @Test fun `si el borrado falla lo nuevo espera detras y no se borra despues`() = runTest {
        server += entry("d", "2026-12-01")
        outbox.enqueue(OutboxType.JOURNAL_DELETE, "s", "s|#l1")
        deleteFails = true
        assertFalse(journal.record(request("2026-12-05")))
        journal.flush()
        assertEquals(listOf("d"), server.map { it.id })
        deleteFails = false
        journal.flush()
        assertEquals(listOf("2026-12-05"), server.map { it.date })
    }

    @Test fun `con conexion se borra primero lo que esperaba y se apunta en el acto`() = runTest {
        server += entry("d", "2026-12-01")
        outbox.enqueue(OutboxType.JOURNAL_DELETE, "s", "s|#l1")
        assertTrue(journal.record(request("2026-12-05")))
        assertEquals(listOf("2026-12-05"), server.map { it.date })
        assertTrue(outbox.all().isEmpty())
    }
}
