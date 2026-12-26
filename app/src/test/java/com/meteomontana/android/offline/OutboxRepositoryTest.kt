package com.meteomontana.android.offline

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.meteomontana.android.data.outbox.OutboxRepository
import com.meteomontana.android.data.outbox.OutboxType
import com.meteomontana.db.MeteoMontanaDb
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * OutboxRepository (cola de sincronización offline) sobre una BD SQLDelight EN
 * MEMORIA — la lógica más frágil según el estudio de arquitectura, hasta ahora
 * sin ningún test. Protege sobre todo la CANCELACIÓN de acciones opuestas
 * (marcar y desmarcar favorita sin red = nada que sincronizar) y la
 * idempotencia (no duplicar la misma acción).
 */
class OutboxRepositoryTest {

    private lateinit var driver: JdbcSqliteDriver
    private lateinit var repo: OutboxRepository
    private var uid: String? = "ana"

    @Before fun setUp() {
        driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        MeteoMontanaDb.Schema.create(driver)
        repo = OutboxRepository(MeteoMontanaDb(driver), { uid })
    }

    @After fun tearDown() { driver.close() }

    @Test fun `encolar y borrar una peticion`() = runTest {
        repo.enqueue(OutboxType.NOTE, "esc", "{\"text\":\"hola\"}")
        assertEquals(1, repo.all().size)
        repo.delete(repo.all().first().id)
        assertTrue(repo.all().isEmpty())
    }

    @Test fun `lo de una cuenta no lo ve la siguiente`() = runTest {
        repo.enqueueFavorite("esc-1", favorite = true)
        val id = repo.all().first().id
        uid = "luis"
        assertTrue(repo.all().isEmpty())
        assertEquals(null, repo.byId(id))
        // Desmarcar no puede anular lo de la otra persona.
        repo.enqueueFavorite("esc-1", favorite = false)
        uid = "ana"
        assertEquals(setOf("esc-1"), repo.pendingFavoriteIds())
    }

    @Test fun `una app ya instalada conserva la cola y se la queda la cuenta abierta`() = runTest {
        val old = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        old.execute(null, "CREATE TABLE Outbox (id INTEGER NOT NULL PRIMARY KEY AUTOINCREMENT, type TEXT NOT NULL, schoolId TEXT NOT NULL, " +
            "payloadJson TEXT NOT NULL, createdAt INTEGER NOT NULL, retries INTEGER NOT NULL DEFAULT 0, lastError TEXT)", 0)
        old.execute(null, "INSERT INTO Outbox(type, schoolId, payloadJson, createdAt) VALUES ('FAVORITE', 'esc-1', '', 1)", 0)
        MeteoMontanaDb.Schema.migrate(old, 2, MeteoMontanaDb.Schema.version)
        val migrated = OutboxRepository(MeteoMontanaDb(old), { uid })
        migrated.adopt()
        uid = "luis"
        assertTrue(migrated.all().isEmpty())
        uid = "ana"
        assertEquals(setOf("esc-1"), migrated.pendingFavoriteIds())
        old.close()
    }

    @Test fun `marcar y desmarcar favorita sin red se cancelan y no queda nada`() = runTest {
        // El caso clave: sin cancelación, se sincronizarían dos acciones opuestas
        // (marca + desmarca) contra el servidor. Deben anularse.
        repo.enqueueFavorite("esc-1", favorite = true)
        assertEquals(setOf("esc-1"), repo.pendingFavoriteIds())
        repo.enqueueFavorite("esc-1", favorite = false)
        assertTrue("marcar+desmarcar debe dejar la cola vacía", repo.all().isEmpty())
    }

    @Test fun `marcar favorita dos veces es idempotente`() = runTest {
        repo.enqueueFavorite("esc-1", favorite = true)
        repo.enqueueFavorite("esc-1", favorite = true)
        assertEquals(1, repo.all().size)  // no duplica
    }

    @Test fun `desmarcar sobre una marca pendiente la cancela, no crea DELETE`() = runTest {
        repo.enqueueFavorite("esc-1", favorite = true)
        repo.enqueueFavorite("esc-1", favorite = false)
        assertTrue(repo.pendingFavoriteIds().isEmpty())
        assertTrue(repo.pendingFavoriteDeleteIds().isEmpty())
    }

    @Test fun `favoritas de escuelas distintas no se interfieren`() = runTest {
        repo.enqueueFavorite("esc-1", favorite = true)
        repo.enqueueFavorite("esc-2", favorite = false)
        assertEquals(setOf("esc-1"), repo.pendingFavoriteIds())
        assertEquals(setOf("esc-2"), repo.pendingFavoriteDeleteIds())
    }

    @Test fun `markRetry incrementa sin borrar la fila`() = runTest {
        repo.enqueue(OutboxType.JOURNAL, "esc", "{}")
        val id = repo.all().first().id
        repo.markRetry(id, "timeout")
        assertEquals("la fila sigue en la cola para reintentar", 1, repo.all().size)
    }
}
