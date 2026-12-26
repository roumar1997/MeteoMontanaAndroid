package com.meteomontana.android.data.outbox

import com.meteomontana.android.data.api.dto.ContributionRequest
import com.meteomontana.android.domain.model.FeatureDisabledException
import com.meteomontana.android.domain.usecase.contributions.ContributionOutcome
import com.meteomontana.android.domain.usecase.contributions.ProposalType
import com.meteomontana.db.Outbox
import io.ktor.client.plugins.ResponseException
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

/** Las fotos que esperan en el móvil. */
interface QueuedPhotos {
    /** El JPEG ya reducido, o null si el fichero no está o no se puede leer. */
    fun read(path: String): ByteArray?
    fun delete(path: String)
}

/** Lo que se dejó a medias en el móvil. */
interface QueuedDrafts {
    /** Lo de esa propuesta ya va de camino o se ha descartado: no puede quedarse también a medias. */
    fun clear(clientKey: String)
}

/** Por qué algo no va a salir solo. */
enum class QueueFailure {
    /** El servidor no lo acepta. */
    REJECTED,
    /** Falta una de sus fotos en el móvil. */
    PHOTO_LOST,
    /** Lo guardado no se entiende. */
    UNREADABLE,
    /** No ha salido y tampoco se ha podido guardar. */
    NOT_SAVED,
}

enum class SendState { SENT, QUEUED, FAILED }

/** @property photo la foto que ha fallado, desde 1; 0 si no es cosa de una foto. */
data class SendOutcome(val state: SendState, val failure: QueueFailure? = null, val photo: Int = 0)

/** Una propuesta que espera conexión. Con [failure] ya no sale sola: se reintenta a mano o se borra. */
data class QueuedContribution(
    val id: Long,
    val type: ProposalType,
    val name: String?,
    val schoolId: String,
    val schoolName: String?,
    val createdAt: Long,
    val photo: String?,
    val failure: QueueFailure?,
    val clientKey: String?,
)

/**
 * Mandar propuestas sin perder ni repetir ninguna. Todo lo que se envía se guarda primero en el móvil: si se corta a mitad, sigue
 * desde donde iba en cuanto haya conexión, con la misma [ContributionRequest.clientKey]. Lo que el servidor rechaza no se repite
 * para siempre ni desaparece: se queda dicho hasta que se reintenta o se borra. La usan las dos apps.
 *
 * @param upload sube una foto para una escuela y devuelve su dirección.
 */
class ContributionQueue(
    private val outbox: OutboxRepository?,
    private val photos: QueuedPhotos,
    private val online: () -> Boolean,
    private val submit: suspend (schoolId: String, request: ContributionRequest) -> Unit,
    private val upload: suspend (bytes: ByteArray, schoolId: String) -> String,
    private val drafts: QueuedDrafts? = null,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true }

    /** Una fila cada vez: un envío directo no espera a que se vacíe toda la cola. */
    private val busy = Mutex()

    @Throws(Exception::class)
    suspend fun send(schoolId: String, schoolName: String?, request: ContributionRequest): SendOutcome {
        val keyed = request.copy(clientKey = request.clientKey ?: newKey())
        val body = JsonObject(
            (json.encodeToJsonElement(ContributionRequest.serializer(), keyed) as JsonObject) + (SCHOOL_NAME to JsonPrimitive(schoolName))
        )
        return dispatch(OutboxType.CONTRIBUTION, schoolId, body.toString(), keyed.clientKey)
    }

    @Throws(Exception::class)
    suspend fun sendStone(stone: QueuedStone): SendOutcome {
        val keyed = stone.copy(clientKey = stone.clientKey ?: newKey())
        val type = if (keyed.targetBlockId == null) OutboxType.CONTRIBUTION_BOULDER else OutboxType.CONTRIBUTION_EDIT_BLOCK
        return dispatch(type, keyed.schoolId, encode(keyed), keyed.clientKey)
    }

    /** Lo mismo con la piedra ya escrita en JSON, que es como la prepara iOS. */
    @Throws(Exception::class)
    suspend fun sendStoneJson(payloadJson: String): SendOutcome = sendStone(json.decodeFromString(QueuedStone.serializer(), payloadJson))

    private suspend fun dispatch(type: String, schoolId: String, payload: String, key: String?): SendOutcome = withContext(dispatcher + NonCancellable) {
        ContributionOutcome.publishedDirectly = false
        busy.withLock {
            val row = runCatching { store(type, schoolId, payload, key) }.getOrNull()
            when {
                row != null && !online() -> SendOutcome(SendState.QUEUED)
                row != null -> sendNow(row)
                else -> sendUnsaved(Outbox(NO_ROW, type, schoolId, payload, 0, 0, null, null))
            }.also { if (it.state != SendState.FAILED) forgetDraft(key) }
        }
    }

    /** Si ya esperaba una versión de lo mismo (la app se cerró a mitad de enviarla), manda la nueva. */
    private suspend fun store(type: String, schoolId: String, payload: String, key: String?): Outbox? {
        val repo = outbox ?: return null
        val stale = if (key == null) emptyList() else repo.all().filter { it.type in TYPES && keyOf(it) == key }
        val row = repo.add(type, schoolId, payload)
        val kept = photosOf(row)
        stale.forEach { old -> repo.delete(old.id); (photosOf(old) - kept).forEach(photos::delete) }
        return row
    }

    private suspend fun sendNow(row: Outbox): SendOutcome {
        val problem = attempt(row) ?: return SendOutcome(SendState.SENT)
        if (problem.failure == null) return SendOutcome(SendState.QUEUED)
        // Se está mirando la pantalla y lo escrito sigue ahí: se dice ahora, no se deja también en la cola.
        remove(row)
        return SendOutcome(SendState.FAILED, problem.failure, problem.photo)
    }

    private suspend fun sendUnsaved(row: Outbox): SendOutcome {
        val problem = attempt(row) ?: return SendOutcome(SendState.SENT)
        return SendOutcome(SendState.FAILED, problem.failure ?: QueueFailure.NOT_SAVED, problem.photo)
    }

    /** Manda lo que espera, de lo más antiguo a lo más nuevo. Sin conexión lo deja para la próxima. */
    @Throws(Exception::class)
    suspend fun flush() = withContext(dispatcher) {
        val repo = outbox ?: return@withContext
        if (!online()) return@withContext
        for (waiting in repo.all()) {
            if (waiting.type !in TYPES || waiting.definitive() != null) continue
            val reachable = busy.withLock {
                // Mientras se esperaba el turno puede haber salido o haberse borrado.
                val row = repo.byId(waiting.id) ?: return@withLock true
                attempt(row)?.reachable ?: true
            }
            if (!reachable) break
        }
    }

    @Throws(Exception::class)
    suspend fun retry(id: Long) {
        outbox?.markRetry(id, null)
        flush()
    }

    @Throws(Exception::class)
    suspend fun delete(id: Long) = withContext(dispatcher) {
        busy.withLock { outbox?.byId(id)?.let { remove(it); forgetDraft(keyOf(it)) } }
        Unit
    }

    fun observe(): Flow<List<QueuedContribution>> =
        outbox?.observePending()?.map { rows -> rows.filter { it.type in TYPES }.map(::describe) } ?: flowOf(emptyList())

    // ── Un intento ──────────────────────────────────────────────────────────

    /** @property failure null si puede salir más tarde. @property reachable se ha llegado al servidor. */
    private class Problem(val failure: QueueFailure?, val photo: Int = 0, val reachable: Boolean = true)

    /** null si ha salido. */
    private suspend fun attempt(row: Outbox): Problem? {
        val problem = if (row.type == OutboxType.CONTRIBUTION) attemptSimple(row) else attemptStone(row)
        when {
            row.id == NO_ROW -> Unit
            problem == null -> { remove(row); forgetDraft(keyOf(row)) }
            else -> outbox?.markRetry(row.id, problem.failure?.let { DEFINITIVE + it.name })
        }
        return problem
    }

    private suspend fun attemptSimple(row: Outbox): Problem? {
        val stored = runCatching { json.decodeFromString(ContributionRequest.serializer(), row.payloadJson) }.getOrNull()
            ?: return Problem(QueueFailure.UNREADABLE)
        val request = if (stored.clientKey != null) stored else stored.copy(clientKey = newKey()).also {
            save(row, json.encodeToString(ContributionRequest.serializer(), it))
        }
        return trying { submit(row.schoolId, request) }
    }

    private suspend fun attemptStone(row: Outbox): Problem? {
        var stone = runCatching { json.decodeFromString(QueuedStone.serializer(), row.payloadJson) }.getOrNull() ?: return Problem(QueueFailure.UNREADABLE)
        if (stone.clientKey == null) stone = stone.copy(clientKey = newKey()).also { save(row, encode(it)) }
        stone.faces.forEachIndexed { i, face ->
            val path = face.localPhotoPath ?: return@forEachIndexed
            if (face.uploadedUrl != null) return@forEachIndexed
            // Sin su foto, las líneas acabarían dibujadas sobre otra: no se manda.
            val bytes = photos.read(path) ?: return Problem(QueueFailure.PHOTO_LOST, i + 1)
            var url = ""
            trying(i + 1) { url = upload(bytes, row.schoolId) }?.let { return it }
            stone = stone.copy(faces = stone.faces.mapIndexed { j, f -> if (j == i) f.copy(uploadedUrl = url) else f })
            save(row, encode(stone))
        }
        return trying { submit(row.schoolId, stone.toRequest()) }
    }

    private suspend fun trying(photo: Int = 0, work: suspend () -> Unit): Problem? = try {
        work()
        null
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        val code = (e as? ResponseException)?.response?.status?.value
        val again = code == null || code >= 500 || code in RETRY_CODES
        Problem(if (again) null else QueueFailure.REJECTED, photo, reachable = code != null || e is FeatureDisabledException)
    }

    private fun QueuedStone.toRequest(): ContributionRequest {
        val urls = faces.map { it.uploadedUrl ?: it.existingPhotoPath }
        val new = targetBlockId == null
        return ContributionRequest(
            type = "BOULDER", name = name?.takeIf { it.isNotBlank() }, lat = lat, lon = lon, targetBlockId = targetBlockId,
            sectorBlockId = sectorBlockId, photoUrl = if (new) urls.firstNotNullOfOrNull { it } else null, bloquesJson = bloquesJson(urls),
            discipline = discipline, geometry = geometry, path = pathJson, direction = direction, orientationsJson = orientationsJson, clientKey = clientKey,
            baseLineIds = if (new) null else baseLines?.mapNotNull { it.targetLineId }
        )
    }

    // ── Filas ───────────────────────────────────────────────────────────────

    private suspend fun save(row: Outbox, payload: String) { if (row.id != NO_ROW) outbox?.updatePayload(row.id, payload) }

    private suspend fun remove(row: Outbox) {
        outbox?.delete(row.id)
        photosOf(row).forEach(photos::delete)
    }

    private fun forgetDraft(key: String?) { key?.let { runCatching { drafts?.clear(it) } } }

    private fun photosOf(row: Outbox): Set<String> = stoneOf(row)?.faces?.mapNotNull { it.localPhotoPath }?.toSet().orEmpty()

    private fun keyOf(row: Outbox): String? = fields(row)["clientKey"]?.jsonPrimitive?.contentOrNull

    private fun stoneOf(row: Outbox): QueuedStone? =
        if (row.type == OutboxType.CONTRIBUTION) null else runCatching { json.decodeFromString(QueuedStone.serializer(), row.payloadJson) }.getOrNull()

    private fun fields(row: Outbox): JsonObject = runCatching { json.parseToJsonElement(row.payloadJson) as JsonObject }.getOrDefault(JsonObject(emptyMap()))

    private fun describe(row: Outbox): QueuedContribution {
        val f = fields(row)
        fun text(key: String) = f[key]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
        val stone = stoneOf(row)
        val lines = stone?.faces.orEmpty().flatMap { it.vias }
        return QueuedContribution(
            id = row.id,
            type = ProposalType.of(text("type") ?: "BOULDER", text("targetBlockId"), text("targetLineId")),
            // Una piedra nueva no tiene nombre propio: se la reconoce por su primera línea.
            name = text("placeName") ?: text("name") ?: lines.firstOrNull { it.name.isNotBlank() }?.name,
            schoolId = row.schoolId, schoolName = text(SCHOOL_NAME), createdAt = row.createdAt,
            photo = stone?.faces?.firstNotNullOfOrNull { it.localPhotoPath ?: it.existingPhotoPath },
            failure = row.definitive(), clientKey = text("clientKey")
        )
    }

    private fun Outbox.definitive(): QueueFailure? =
        lastError?.takeIf { it.startsWith(DEFINITIVE) }?.let { e -> QueueFailure.entries.firstOrNull { it.name == e.removePrefix(DEFINITIVE) } }

    private fun encode(stone: QueuedStone) = json.encodeToString(QueuedStone.serializer(), stone)

    @OptIn(ExperimentalUuidApi::class)
    private fun newKey(): String = Uuid.random().toString()

    private companion object {
        val TYPES = setOf(OutboxType.CONTRIBUTION, OutboxType.CONTRIBUTION_BOULDER, OutboxType.CONTRIBUTION_EDIT_BLOCK)
        /** Sesión caducada, tiempo agotado o demasiadas peticiones: más tarde puede salir. */
        val RETRY_CODES = setOf(401, 408, 425, 429)
        const val DEFINITIVE = "FINAL:"
        const val SCHOOL_NAME = "schoolName"
        const val NO_ROW = -1L
    }
}
