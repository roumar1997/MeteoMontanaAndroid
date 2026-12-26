package com.meteomontana.android.offline

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.meteomontana.android.data.api.dto.ContributionRequest
import com.meteomontana.android.data.outbox.ContributionQueue
import com.meteomontana.android.data.outbox.OutboxRepository
import com.meteomontana.android.data.outbox.OutboxType
import com.meteomontana.android.data.outbox.QueueFailure
import com.meteomontana.android.data.outbox.QueuedDrafts
import com.meteomontana.android.data.outbox.QueuedFace
import com.meteomontana.android.data.outbox.QueuedLine
import com.meteomontana.android.data.outbox.QueuedPhotos
import com.meteomontana.android.data.outbox.QueuedStone
import com.meteomontana.android.data.outbox.SendState
import com.meteomontana.db.MeteoMontanaDb
import io.ktor.client.plugins.ResponseException
import io.ktor.http.HttpStatusCode
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException

/** Lo propuesto sin conexión sale una sola vez, y lo que no puede salir se dice. */
class ContributionQueueTest {
    private lateinit var driver: JdbcSqliteDriver
    private lateinit var outbox: OutboxRepository
    private lateinit var queue: ContributionQueue

    private var online = true
    private val files = mutableMapOf("a.jpg" to byteArrayOf(1), "b.jpg" to byteArrayOf(2))
    private val sent = mutableListOf<ContributionRequest>()
    private val uploads = mutableListOf<Byte>()
    private val cleared = mutableListOf<String>()
    private var onSubmit: suspend () -> Unit = {}
    private var onUpload: suspend () -> Unit = {}

    @Before fun setUp() {
        driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        MeteoMontanaDb.Schema.create(driver)
        outbox = OutboxRepository(MeteoMontanaDb(driver), { "ana" })
        queue = ContributionQueue(
            outbox,
            object : QueuedPhotos {
                override fun read(path: String) = files[path]
                override fun delete(path: String) { files.remove(path) }
            },
            { online }, { _, request -> onSubmit(); sent += request }, { bytes, _ -> onUpload(); uploads += bytes[0]; "https://p/${bytes[0]}.jpg" },
            object : QueuedDrafts { override fun clear(clientKey: String) { cleared += clientKey } }
        )
    }

    @After fun tearDown() { driver.close() }

    private fun stone(key: String? = "k1") = QueuedStone(
        schoolId = "s", lat = 1.0, lon = 2.0, clientKey = key, schoolName = "Pedriza",
        faces = listOf(QueuedFace("a.jpg", vias = listOf(QueuedLine("Techo"))), QueuedFace("b.jpg", vias = listOf(QueuedLine("Canto"))))
    )

    private fun parking() = ContributionRequest(type = "PARKING", name = "Río", lat = 1.0, lon = 2.0)

    /** El fallo que da de verdad el cliente cuando el servidor contesta [status]. */
    private fun answer(status: HttpStatusCode): Nothing = throw mockk<ResponseException>(relaxed = true) { every { response.status } returns status }

    private suspend fun waiting() = queue.observe().first()

    @Test fun `sin conexion se guarda y al volver sale una vez y borra sus fotos`() = runTest {
        online = false
        assertEquals(SendState.QUEUED, queue.sendStone(stone()).state)
        assertEquals("Techo", waiting().single().name)
        assertEquals("Pedriza", waiting().single().schoolName)
        queue.flush()
        assertTrue(sent.isEmpty())
        online = true
        queue.flush(); queue.flush()
        assertEquals("k1", sent.single().clientKey)
        assertTrue(waiting().isEmpty())
        assertTrue(files.isEmpty())
    }

    @Test fun `dos vaciados a la vez no la mandan dos veces`() = runTest {
        online = false; queue.sendStone(stone()); queue.send("s", "Pedriza", parking()); online = true
        onSubmit = { delay(30) }
        List(3) { async { queue.flush() } }.awaitAll()
        assertEquals(2, sent.size)
    }

    @Test fun `si se corta al enviar se queda en la cola y no vuelve a subir las fotos`() = runTest {
        onSubmit = { throw IOException("sin red") }
        assertEquals(SendState.QUEUED, queue.sendStone(stone()).state)
        assertEquals(2, uploads.size)
        onSubmit = {}
        queue.flush()
        assertEquals(2, uploads.size)
        assertTrue(sent.single().bloquesJson!!.contains("https://p/2.jpg"))
    }

    @Test fun `si se corta entre dos fotos sigue por la que faltaba`() = runTest {
        onUpload = { if (uploads.size == 1) throw IOException("sin red") }
        assertEquals(SendState.QUEUED, queue.sendStone(stone()).state)
        onUpload = {}
        queue.flush()
        assertEquals(listOf<Byte>(1, 2), uploads)
        assertEquals(1, sent.size)
    }

    @Test fun `lo que el servidor rechaza mirando la pantalla se dice y no se queda en la cola`() = runTest {
        onSubmit = { answer(HttpStatusCode.UnprocessableEntity) }
        val outcome = queue.sendStone(stone())
        assertEquals(SendState.FAILED, outcome.state)
        assertEquals(QueueFailure.REJECTED, outcome.failure)
        assertTrue(waiting().isEmpty())
    }

    @Test fun `lo que rechaza despues se queda dicho sin repetirse hasta que se reintenta`() = runTest {
        online = false; queue.send("s", "Pedriza", parking()); online = true
        var tries = 0
        onSubmit = { tries++; answer(HttpStatusCode.BadRequest) }
        queue.flush(); queue.flush()
        assertEquals(1, tries)
        assertEquals(QueueFailure.REJECTED, waiting().single().failure)
        onSubmit = {}
        queue.retry(waiting().single().id)
        assertEquals(1, sent.size)
        assertTrue(waiting().isEmpty())
    }

    @Test fun `una rechazada no para a las demas`() = runTest {
        online = false; queue.send("s", null, parking()); queue.sendStone(stone()); online = true
        var first = true
        onSubmit = { if (first) { first = false; answer(HttpStatusCode.BadRequest) } }
        queue.flush()
        assertEquals("k1", sent.single().clientKey)
    }

    @Test fun `el servidor caido o la sesion caducada se reintentan`() = runTest {
        for (status in listOf(HttpStatusCode.ServiceUnavailable, HttpStatusCode.Unauthorized, HttpStatusCode.TooManyRequests)) {
            onSubmit = { answer(status) }
            assertEquals(SendState.QUEUED, queue.send("s", null, parking()).state)
        }
        assertTrue(waiting().all { it.failure == null })
        onSubmit = {}
        queue.flush()
        assertEquals(3, sent.size)
    }

    @Test fun `sin su foto no se manda porque las lineas acabarian en otra`() = runTest {
        online = false; queue.sendStone(stone()); online = true
        files.remove("b.jpg")
        queue.flush()
        assertTrue(sent.isEmpty())
        assertEquals(QueueFailure.PHOTO_LOST, waiting().single().failure)
    }

    @Test fun `enviar otra vez la misma sustituye a la que esperaba`() = runTest {
        online = false
        queue.sendStone(stone()); queue.sendStone(stone().copy(name = "Nueva"))
        online = true
        queue.flush()
        assertEquals("Nueva", sent.single().name)
    }

    @Test fun `lo que guardo una version anterior tambien sale y con la misma identidad si se repite`() = runTest {
        outbox.add(OutboxType.CONTRIBUTION, "s", """{"type":"PARKING","name":"Río","lat":1.0,"lon":2.0}""")
        val keys = mutableListOf<String?>()
        onSubmit = { keys += queue.observe().first().single().clientKey; if (keys.size == 1) throw IOException("sin red") }
        queue.flush(); queue.flush()
        assertEquals(1, sent.size)
        assertEquals(keys[0], keys[1])
        assertEquals(keys[0], sent.single().clientKey)
    }

    @Test fun `borrarla quita tambien sus fotos`() = runTest {
        online = false; queue.sendStone(stone())
        queue.delete(waiting().single().id)
        assertTrue(files.isEmpty())
        assertTrue(waiting().isEmpty())
    }

    private fun edit(key: String, added: String) = QueuedStone(
        schoolId = "s", lat = 1.0, lon = 2.0, targetBlockId = "b", clientKey = key, baseLines = listOf(QueuedLine("Vieja", targetLineId = "l1")),
        faces = listOf(QueuedFace(vias = listOf(QueuedLine("Vieja", targetLineId = "l1"), QueuedLine(added))))
    )

    /** Dos cambios sin conexión sobre la misma copia de la piedra: el segundo se llevaba la línea del primero. */
    @Test fun `el segundo cambio en cola no borra la linea que anadio el primero`() = runTest {
        online = false; queue.sendStone(edit("k1", "A")); queue.sendStone(edit("k2", "B")); online = true
        val stone = mutableListOf("l1" to "Vieja")
        queue.flush()
        // Lo que hace el servidor con cada una.
        sent.forEach { request ->
            val lines = Json.parseToJsonElement(request.bloquesJson!!).jsonArray.map { it.jsonObject }
            val kept = lines.mapNotNull { it["targetLineId"]?.jsonPrimitive?.contentOrNull }
            stone.removeAll { (id, _) -> id in request.baseLineIds!! && id !in kept }
            lines.filter { it["targetLineId"]?.jsonPrimitive?.contentOrNull == null }.forEach { stone += "new${stone.size}" to it["name"]!!.jsonPrimitive.content }
        }
        assertEquals(listOf(listOf("l1"), listOf("l1")), sent.map { it.baseLineIds })
        assertEquals(listOf("Vieja", "A", "B"), stone.map { it.second })
    }

    @Test fun `una piedra nueva y un cambio guardado por una version anterior no dicen que lineas habia`() = runTest {
        queue.sendStone(stone())
        outbox.add(OutboxType.CONTRIBUTION_EDIT_BLOCK, "s", """{"lat":1.0,"lon":2.0,"targetBlockId":"b","faces":[{"vias":[{"name":"A","targetLineId":"l1"}]}]}""")
        queue.flush()
        assertEquals(listOf(null, null), sent.map { it.baseLineIds })
    }

    /** Si la app se cierra a mitad de enviar, quien borra lo que quedó a medias es la cola. */
    @Test fun `lo que va de camino sale de lo que esta a medias y lo rechazado no`() = runTest {
        online = false; queue.sendStone(edit("k1", "A"))
        assertEquals(listOf("k1"), cleared)
        outbox.add(OutboxType.CONTRIBUTION_EDIT_BLOCK, "s", """{"lat":1.0,"lon":2.0,"targetBlockId":"b","clientKey":"k2"}""")
        online = true; queue.flush()
        assertEquals(setOf("k1", "k2"), cleared.toSet())
        cleared.clear()
        onSubmit = { answer(HttpStatusCode.BadRequest) }
        queue.sendStone(edit("k3", "C"))
        assertTrue(cleared.isEmpty())
    }

    @Test fun `la que se cambia se llama como su piedra`() = runTest {
        online = false; queue.sendStone(stone().copy(targetBlockId = "b9", placeName = "12"))
        assertEquals("12", waiting().single().name)
        assertNull(waiting().single().failure)
    }
}
