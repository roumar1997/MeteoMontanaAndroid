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
                if (!JournalEntries.isRepeated(journal, key, request.date, request.status)) create(request)
                JournalEntries.projectsLeftBehind(journal, key, request.status).forEach { delete(it.id) }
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
        /** Las filas de la cola que lleva. */
        val TYPES = setOf(OutboxType.JOURNAL, OutboxType.JOURNAL_DELETE, OutboxType.JOURNAL_DELETE_ID)
    }
}
