package com.meteomontana.android.data.outbox

import com.meteomontana.android.data.api.dto.CreateJournalRequest
import com.meteomontana.android.domain.model.JournalSession
import kotlinx.serialization.json.Json

/**
 * Cola offline (outbox) — responsabilidad ÚNICA: encolar, consultar y drenar los
 * cambios hechos sin red en el diario y las favoritas (las propuestas van en [ContributionQueue]). Antes vivía dentro
 * de `IosDependencyContainer` (god-object); extraído aquí para cumplir SRP y para
 * que la lógica sea reutilizable y testeable sin arrastrar toda la DI.
 *
 * Comparte la tabla `Outbox` de SQLDelight. Los colaboradores (use cases) se
 * inyectan como lambdas → el servicio depende de operaciones, no del contenedor.
 * Es el espejo conceptual del `OutboxFlusher` de Android.
 *
 * El contenedor iOS mantiene métodos delegadores con la MISMA firma (Swift los
 * llama con `try?`), así que esta extracción NO cambia el lado Swift.
 */
class OutboxSyncService(
    private val outbox: OutboxRepository?,
    /** Del servidor, nunca de la última copia. */
    getServerJournal: suspend () -> List<JournalSession>,
    createJournalEntry: suspend (CreateJournalRequest) -> Unit,
    deleteJournalEntry: suspend (String) -> Unit,
    private val addFavorite: suspend (String) -> Unit,
    private val removeFavorite: suspend (String) -> Unit,
    // Altura elegida sin red: se sube al drenar (tiene su propio almacén pendiente).
    private val flushPendingHeight: suspend () -> Unit = {},
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val journal = JournalOutbox(outbox, getServerJournal, createJournalEntry, deleteJournalEntry)

    // ─── Diario: encolar / desencolar ───────────────────────────────────────

    /** Apunta una vía ahora o, si no se puede, la encola detrás de lo que ya esperara. true = ya está en el servidor. */
    suspend fun recordJournal(req: CreateJournalRequest): Boolean = journal.record(req)

    /** Desde qué día es proyecto una línea (en [journal] o en la cola); null si no lo es. */
    suspend fun projectSince(journal: List<JournalSession>, schoolId: String, lineId: String?, viaName: String): String? =
        this.journal.projectSince(journal, schoolId, lineId, viaName)

    /** Como [recordJournal], pero si era proyecto lo quita y lo deja dicho. */
    suspend fun recordAscent(req: CreateJournalRequest, journal: List<JournalSession>): Boolean = this.journal.recordAscent(req, journal)

    /** Quita de la cola la CREACIÓN pendiente con esa clave "escuela|vía"
     *  (al desmarcar). Devuelve true si había una (marcada offline, sin subir). */
    suspend fun dequeueJournal(key: String): Boolean {
        val repo = outbox ?: return false
        var removed = false
        repo.all().filter { it.type == OutboxType.JOURNAL }
            .forEach { row ->
                val match = runCatching {
                    json.decodeFromString(CreateJournalRequest.serializer(), row.payloadJson)
                }.getOrNull()?.let { req ->
                    // Mismo formato id-aware que pendingJournalKeysByStatus.
                    val lid = req.lineId
                    val rowKey = if (!lid.isNullOrBlank()) "${req.schoolId ?: ""}|#$lid"
                    else "${req.schoolId ?: ""}|${req.blockName.trim().lowercase()}"
                    rowKey == key
                } ?: false
                if (match) { repo.delete(row.id); removed = true }
            }
        return removed
    }

    /** Encola un BORRADO de vía (desmarcada sin red); se aplica al volver online. */
    suspend fun enqueueJournalDelete(key: String) {
        outbox?.enqueue(OutboxType.JOURNAL_DELETE, "", key)
    }

    /** Encola un BORRADO de entrada de diario por su uid (borrada sin red desde el
     *  perfil). Se aplica al volver la conexión. Borra por id → no puede tocar otra. */
    suspend fun enqueueJournalDeleteById(id: String) {
        outbox?.enqueue(OutboxType.JOURNAL_DELETE_ID, "", id)
    }

    // ─── Diario: claves pendientes ──────────────────────────────────────────

    /** Claves "escuela|vía" de las vías encoladas para CREAR (✓ sin red aún). */
    suspend fun pendingJournalKeys(): Set<String> {
        val pend = outbox?.all() ?: return emptySet()
        return pend.filter { it.type == OutboxType.JOURNAL }
            .mapNotNull { row ->
                runCatching {
                    json.decodeFromString(CreateJournalRequest.serializer(), row.payloadJson)
                }.getOrNull()
            }
            .map { "${it.schoolId ?: ""}|${it.blockName.trim().lowercase()}" }
            .toSet()
    }

    /** Como [pendingJournalKeys], pero solo las de estado [status] (DONE|PROJECT).
     *  Necesario porque la cola JOURNAL guarda tanto "hechas" como "proyecto"
     *  bajo el mismo tipo — sin filtrar por status no se pueden distinguir. */
    suspend fun pendingJournalKeysByStatus(status: String): Set<String> {
        val pend = outbox?.all() ?: return emptySet()
        return pend.filter { it.type == OutboxType.JOURNAL }
            .mapNotNull { row ->
                runCatching {
                    json.decodeFromString(CreateJournalRequest.serializer(), row.payloadJson)
                }.getOrNull()
            }
            .filter { (it.status ?: "DONE") == status }
            // Clave por lineId si lo tiene (aguanta vías homónimas — fix "La
            // ola"); por nombre solo como legado. Mismo formato que Android
            // (journalViaKey) y que las claves que computa SchoolDetailView.
            .map { req ->
                val lid = req.lineId
                if (!lid.isNullOrBlank()) "${req.schoolId ?: ""}|#$lid"
                else "${req.schoolId ?: ""}|${req.blockName.trim().lowercase()}"
            }
            .toSet()
    }

    /** Claves "escuela|vía" con BORRADO pendiente (desmarcadas sin red). */
    suspend fun pendingJournalDeleteKeys(): Set<String> {
        val pend = outbox?.all() ?: return emptySet()
        return pend.filter { it.type == OutboxType.JOURNAL_DELETE }
            .map { it.payloadJson }.toSet()
    }

    /** uids de entradas de diario con BORRADO pendiente (borradas sin red). */
    suspend fun pendingJournalDeleteIds(): Set<String> {
        val pend = outbox?.all() ?: return emptySet()
        return pend.filter { it.type == OutboxType.JOURNAL_DELETE_ID }
            .map { it.payloadJson }.toSet()
    }

    // ─── Favoritas ──────────────────────────────────────────────────────────

    /** Encola marcar/desmarcar una favorita sin red (anula la opuesta pendiente). */
    suspend fun enqueueFavorite(schoolId: String, favorite: Boolean) {
        outbox?.enqueueFavorite(schoolId, favorite)
    }

    /** ids con FAVORITE pendiente (reflejar la estrella offline). */
    suspend fun pendingFavoriteIds(): Set<String> =
        outbox?.pendingFavoriteIds() ?: emptySet()

    /** ids con FAVORITE_DELETE pendiente (quitar la estrella offline). */
    suspend fun pendingFavoriteDeleteIds(): Set<String> =
        outbox?.pendingFavoriteDeleteIds() ?: emptySet()

    // ─── Drenado del diario/favoritas ───────────────────────────────────────

    /**
     * Sube/aplica todo lo encolado del diario y favoritas (marcado sin red).
     * Llamar al abrir o activar la app. Borra cada entrada al aplicarla con
     * éxito; las que fallen se quedan en la cola para el próximo intento.
     */
    suspend fun flushJournalOutbox() {
        val repo = outbox ?: return
        journal.flush()
        repo.all().forEach { waiting ->
            // Mientras se mandaban las de antes puede haberse quitado, o haber entrado otra persona.
            val row = repo.byId(waiting.id) ?: return@forEach
            when (row.type) {
                OutboxType.FAVORITE -> {
                    val ok = runCatching { addFavorite(row.schoolId); true }.isSuccess
                    if (ok) repo.delete(row.id)
                }
                OutboxType.FAVORITE_DELETE -> {
                    val ok = runCatching { removeFavorite(row.schoolId); true }.isSuccess
                    if (ok) repo.delete(row.id)
                }
                else -> {}
            }
        }
        runCatching { flushPendingHeight() }
    }
}
