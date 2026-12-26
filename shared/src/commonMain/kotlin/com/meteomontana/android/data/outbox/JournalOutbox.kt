package com.meteomontana.android.data.outbox

import com.meteomontana.android.data.api.dto.CreateJournalRequest
import com.meteomontana.android.domain.journal.JournalEntries
import com.meteomontana.android.domain.journal.journalViaKey
import com.meteomontana.android.domain.model.JournalSession
import com.meteomontana.db.Outbox
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json

/**
 * Apuntar en el diario sin perder el orden. Un «quitar» que espera conexión va siempre antes que lo que se apunte después en la misma
 * línea: si se cancelara, la entrada vieja se quedaría en el servidor; si saliera después, borraría la nueva. La usan las dos apps.
 */
class JournalOutbox(
    private val outbox: OutboxRepository?,
    private val getServerJournal: suspend () -> List<JournalSession>,
    private val create: suspend (CreateJournalRequest) -> Unit,
    private val delete: suspend (String) -> Unit,
    private val online: () -> Boolean = { true },
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    /** Un cambio cada vez: apuntar mientras se vacía la cola podría adelantar a un borrado. */
    private val busy = Mutex()

    /** Apunta una línea ahora o, si no se puede, la deja en la cola. true = ya está en el servidor. */
    suspend fun record(request: CreateJournalRequest): Boolean = busy.withLock {
        val sent = online() && deletedFirst(keyOf(request)) && attempt { create(request) }
        if (!sent) outbox?.enqueue(OutboxType.JOURNAL, request.schoolId ?: "", json.encodeToString(CreateJournalRequest.serializer(), request))
        sent
    }

    /** Desde qué día es proyecto una línea, según [journal] y lo que aún espera en la cola. null = no lo es. */
    suspend fun projectSince(journal: List<JournalSession>, schoolId: String, lineId: String?, viaName: String): String? {
        val key = journalViaKey(schoolId, lineId, viaName)
        val queued = queuedProjects(key).mapNotNull { requestOf(it)?.date?.take(DAY) }
        return (queued + listOfNotNull(JournalEntries.projectSince(journal, schoolId, lineId, viaName))).minOrNull()
    }

    /**
     * Apunta una línea sin haber mirado antes si era proyecto (el asistente). Si lo era y sale, el proyecto se quita, como en su ficha,
     * y la entrada dice desde cuándo lo era. [journal]: lo que se sabe del diario.
     */
    suspend fun recordAscent(request: CreateJournalRequest, journal: List<JournalSession>): Boolean {
        if (request.status == PROJECT) return record(request)
        val school = request.schoolId.orEmpty()
        val since = request.projectSince ?: projectSince(journal, school, request.lineId, request.blockName)
        queuedProjects(keyOf(request)).forEach { outbox?.delete(it.id) }
        // En la cola, el proyecto que quede en el servidor se quita al subirla.
        if (!record(request.copy(projectSince = since))) return false
        JournalEntries.ofLine(journal, school, request.lineId, request.blockName, project = true).forEach { old ->
            if (!attempt { delete(old.id) }) outbox?.enqueue(OutboxType.JOURNAL_DELETE_ID, school, old.id)
        }
        return true
    }

    private suspend fun queuedProjects(key: String): List<Outbox> = outbox?.all().orEmpty()
        .filter { it.type == OutboxType.JOURNAL && requestOf(it)?.let { r -> r.status == PROJECT && keyOf(r) == key } == true }

    /** Hace los borrados de esa línea que seguían esperando. false = no se ha podido, y lo nuevo tiene que esperar detrás. */
    private suspend fun deletedFirst(key: String): Boolean {
        val repo = outbox ?: return true
        val waiting = repo.all().filter { it.type == OutboxType.JOURNAL_DELETE && it.payloadJson == key }
        return waiting.isEmpty() || attempt { deliver(waiting.first()); waiting.forEach { repo.delete(it.id) } }
    }

    /** Manda lo que espera, en orden. Lo que falla se queda para la próxima. */
    suspend fun flush() {
        val repo = outbox ?: return
        val undeleted = mutableSetOf<String>()
        repo.all().filter { it.type in TYPES }.forEach { listed ->
            busy.withLock {
                // Mientras tanto puede haberse cancelado o haber salido ya.
                val row = repo.byId(listed.id) ?: return@withLock
                if (row.type == OutboxType.JOURNAL && undeleted.isNotEmpty() && requestOf(row)?.let(::keyOf) in undeleted) return@withLock
                var error: String? = null
                if (attempt({ error = it.message }) { deliver(row) }) repo.delete(row.id)
                else {
                    repo.markRetry(row.id, error)
                    if (row.type == OutboxType.JOURNAL_DELETE) undeleted += row.payloadJson
                }
            }
        }
    }

    private suspend fun deliver(row: Outbox) {
        val journal = getServerJournal()
        when (row.type) {
            OutboxType.JOURNAL -> {
                val request = json.decodeFromString(CreateJournalRequest.serializer(), row.payloadJson)
                val key = keyOf(request)
                val projects = JournalEntries.projectsLeftBehind(journal, key, request.status)
                // Lo que se encoló sin decirlo (versiones anteriores): se sabe por el proyecto que se va a quitar.
                val since = request.projectSince ?: projects.minOfOrNull { it.date.take(DAY) }
                if (!JournalEntries.isRepeated(journal, key, request.date, request.status)) create(request.copy(projectSince = since))
                projects.forEach { delete(it.id) }
            }
            // Si ya no están, también está hecho.
            OutboxType.JOURNAL_DELETE -> JournalEntries.toDelete(journal, row.payloadJson).forEach { delete(it.id) }
            OutboxType.JOURNAL_DELETE_ID -> if (journal.any { it.id == row.payloadJson }) delete(row.payloadJson)
        }
    }

    private fun requestOf(row: Outbox): CreateJournalRequest? =
        runCatching { json.decodeFromString(CreateJournalRequest.serializer(), row.payloadJson) }.getOrNull()

    private fun keyOf(request: CreateJournalRequest) = journalViaKey(request.schoolId, request.lineId, request.blockName)

    private suspend fun attempt(onError: (Exception) -> Unit = {}, work: suspend () -> Unit): Boolean = try {
        work()
        true
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        onError(e)
        false
    }

    companion object {
        private const val PROJECT = "PROJECT"
        private const val DAY = 10

        /** Las filas de la cola que lleva. */
        val TYPES = setOf(OutboxType.JOURNAL, OutboxType.JOURNAL_DELETE, OutboxType.JOURNAL_DELETE_ID)
    }
}
