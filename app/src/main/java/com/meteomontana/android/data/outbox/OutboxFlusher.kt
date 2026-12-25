package com.meteomontana.android.data.outbox

import co.touchlab.kermit.Logger
import com.meteomontana.android.data.api.dto.ContributionRequest
import com.meteomontana.android.data.api.dto.CreateJournalRequest
import com.meteomontana.android.data.api.dto.CreateNoteRequest
import com.meteomontana.android.domain.port.NetworkMonitor
import com.meteomontana.android.domain.usecase.contributions.SubmitContributionUseCase
import com.meteomontana.android.domain.usecase.journal.CreateJournalEntryUseCase
import com.meteomontana.android.domain.usecase.journal.DeleteJournalEntryUseCase
import com.meteomontana.android.domain.usecase.journal.GetMyJournalUseCase
import com.meteomontana.android.domain.usecase.notes.CreateNoteUseCase
import com.meteomontana.android.domain.journal.journalViaKey
import com.meteomontana.android.ui.screens.detail.toBloquesJson
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Drena el outbox cuando el dispositivo recupera la conexión.
 * Se inicia desde MeteoMontanaApp.onCreate().
 */
@Singleton
class OutboxFlusher @Inject constructor(
    private val outbox: OutboxRepository,
    private val networkMonitor: NetworkMonitor,
    private val submitContribution: SubmitContributionUseCase,
    private val createNote: CreateNoteUseCase,
    private val createJournalEntry: CreateJournalEntryUseCase,
    private val getMyJournal: GetMyJournalUseCase,
    private val deleteJournalEntry: DeleteJournalEntryUseCase,
    private val addFavorite: com.meteomontana.android.domain.usecase.favorites.AddFavoriteUseCase,
    private val removeFavorite: com.meteomontana.android.domain.usecase.favorites.RemoveFavoriteUseCase,
    private val photoUploader: com.meteomontana.android.domain.port.PhotoUploader,
    private val flushPendingHeight: com.meteomontana.android.domain.usecase.profile.FlushPendingHeightUseCase,
    private val gymSessions: com.meteomontana.android.domain.usecase.gym.RecordGymSessionUseCase,
    private val chatMutes: com.meteomontana.android.domain.chat.ChatMutes
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val log = Logger.withTag("Outbox")
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    fun start() {
        // 1) Cuando el monitor cambie a online → drenar.
        scope.launch {
            networkMonitor.isOnline
                .filter { it }
                .collect { flush(); syncGymSessions() }
        }
        // Chats silenciados: al arrancar con conexión y cada vez que vuelva.
        scope.launch { networkMonitor.isOnline.filter { it }.collect { chatMutes.sync() } }
        // 2) Al arrancar la app, si ya hay conexión, intenta drenar también.
        scope.launch {
            if (networkMonitor.isOnline.value) { flush(); syncGymSessions() }
        }
    }

    /** Entrenos de rocodromo apuntados sin red (con sus boards y nombres): se suben al volver la conexion o al abrir la app. */
    private suspend fun syncGymSessions() { runCatching { gymSessions.syncPending() } }

    private suspend fun flush() {
        val pending = outbox.all()
        if (pending.isEmpty()) return
        log.i("Drenando outbox: ${pending.size} pendientes")
        pending.forEach { row ->
            val result = runCatching {
                when (row.type) {
                    OutboxType.CONTRIBUTION -> {
                        val req = json.decodeFromString<ContributionRequest>(row.payloadJson)
                        submitContribution(row.schoolId, req)
                    }
                    OutboxType.CONTRIBUTION_BOULDER -> {
                        // Piedra guardada sin red: sube las fotos locales y monta
                        // el request igual que el envío online.
                        val q = json.decodeFromString<QueuedBoulder>(row.payloadJson)
                        val (faces, localByFace) = q.toFaces()
                        val urlByFace = HashMap<String, String?>()
                        faces.forEach { f ->
                            val path = localByFace[f.id]
                            urlByFace[f.id] = path?.let {
                                val fichero = java.io.File(it)
                                // Encolada CON foto pero el fichero ya no está:
                                // lanzar deja la fila en la cola para reintentar.
                                // Antes se subía la piedra SIN esa foto y se
                                // borraba la fila — el usuario perdía el trabajo
                                // sin enterarse ("subo 3 fotos y sube 1",
                                // reportado 2026-08-15).
                                if (!fichero.exists()) {
                                    error("Falta la foto encolada de una cara: $it")
                                }
                                photoUploader.uploadBoulderPhoto(
                                    fichero.readBytes(), "image/jpeg", q.schoolId
                                )
                            }
                        }
                        val req = ContributionRequest(
                            type = "BOULDER",
                            name = q.name?.takeIf { it.isNotBlank() },
                            lat = q.lat, lon = q.lon,
                            notes = null, description = null,
                            proposedLat = null, proposedLon = null,
                            correctionReason = null, targetBlockId = null, targetLineId = null,
                            sectorBlockId = q.sectorBlockId,
                            photoUrl = faces.firstNotNullOfOrNull { urlByFace[it.id] },
                            bloquesJson = com.meteomontana.android.ui.screens.detail
                                .facesToBloquesJson(faces, urlByFace),
                            topoLinesJson = null,
                            discipline = q.discipline,
                            geometry = q.geometry,
                            path = q.pathJson,
                            direction = q.direction,
                            orientationsJson = q.orientationsJson
                        )
                        submitContribution(q.schoolId, req)
                        // Limpia las fotos copiadas — ya viven en Storage.
                        localByFace.values.filterNotNull()
                            .forEach { runCatching { java.io.File(it).delete() } }
                    }
                    OutboxType.CONTRIBUTION_EDIT_BLOCK -> {
                        // Edición de una piedra existente guardada sin red: se
                        // suben las fotos nuevas y se manda el estado completo,
                        // igual que el envío online.
                        val q = json.decodeFromString<QueuedBlockEdit>(row.payloadJson)
                        val bloques = q.faces.flatMap { cara ->
                            val fotoDeLaCara = cara.localPhotoPath?.let { ruta ->
                                val fichero = java.io.File(ruta)
                                // Igual que en la piedra nueva: si la foto
                                // encolada ya no está, fallar y conservar la
                                // fila. Mandar la cara sin foto colapsaría sus
                                // vías en la portada, mezclándolas con otras.
                                if (!fichero.exists()) error("Falta la foto encolada de una cara: $ruta")
                                photoUploader.uploadBoulderPhoto(
                                    fichero.readBytes(), "image/jpeg", q.schoolId
                                )
                            } ?: cara.existingPhotoPath
                            cara.vias.map { v ->
                                com.meteomontana.android.ui.screens.detail.BoulderBloqueForm(
                                    name = v.name, grade = v.grade, startType = v.startType,
                                    linePath = v.points.map { androidx.compose.ui.geometry.Offset(it[0], it[1]) },
                                    facePhoto = fotoDeLaCara,
                                    existingLineId = v.targetLineId,
                                    description = v.description, variant = v.variant
                                )
                            }
                        }
                        submitContribution(q.schoolId, ContributionRequest(
                            type = "BOULDER", name = null, lat = q.lat, lon = q.lon,
                            notes = null, description = null,
                            proposedLat = null, proposedLon = null,
                            correctionReason = null,
                            targetBlockId = q.targetBlockId, targetLineId = null,
                            photoUrl = null,
                            bloquesJson = bloques.toBloquesJson(),
                            topoLinesJson = null,
                            geometry = q.geometry, path = q.pathJson, direction = q.direction, discipline = q.discipline
                        ))
                        // Las fotos ya viven en Storage.
                        q.faces.mapNotNull { it.localPhotoPath }
                            .forEach { runCatching { java.io.File(it).delete() } }
                    }
                    OutboxType.NOTE -> {
                        val req = json.decodeFromString<CreateNoteRequest>(row.payloadJson)
                        createNote(row.schoolId, req.text, req.photoUrl)
                    }
                    OutboxType.JOURNAL -> {
                        val req = json.decodeFromString<CreateJournalRequest>(row.payloadJson)
                        // Idempotente: si esa vía ya está en el diario (p.ej. se
                        // marcó también en otro sitio), NO la creamos otra vez.
                        // Clave POR lineId (journalViaKey) para no confundir homónimas.
                        val key = journalViaKey(req.schoolId, req.lineId, req.blockName)
                        val exists = getMyJournal().any { e ->
                            journalViaKey(e.schoolId, e.lineId, e.blockName) == key
                        }
                        if (!exists) createJournalEntry(req)
                    }
                    OutboxType.JOURNAL_DELETE -> {
                        // payload = clave journalViaKey ("escuela|#lineId", o por
                        // nombre en entradas antiguas sin lineId). Resolvemos la
                        // entrada real con la MISMA función de clave y la borramos.
                        // ANTES se comparaba solo por nombre → nunca casaba con las
                        // claves por id → el borrado offline se perdía al reconectar
                        // (el ✓ reaparecía). Ahora casa por id y por nombre-legado.
                        val key = row.payloadJson
                        val entry = getMyJournal().firstOrNull { e ->
                            journalViaKey(e.schoolId, e.lineId, e.blockName) == key
                        }
                        if (entry != null) deleteJournalEntry(entry.id)
                        // Si no existe, ya estaba borrada → se considera hecho.
                    }
                    OutboxType.FAVORITE -> addFavorite(row.schoolId)
                    OutboxType.FAVORITE_DELETE -> removeFavorite(row.schoolId)
                    // Altura elegida sin red: la sube su caso de uso (y él mismo limpia la fila).
                    OutboxType.HEIGHT -> { flushPendingHeight(); return@forEach }
                    else -> log.w("Tipo desconocido en outbox: ${row.type}")
                }
            }
            if (result.isSuccess) {
                outbox.delete(row.id)
                log.i("Outbox #${row.id} enviada y borrada")
            } else {
                val err = result.exceptionOrNull()?.message ?: "unknown"
                outbox.markRetry(row.id, err)
                log.w("Outbox #${row.id} falló: $err (reintentos=${row.retries + 1})")
            }
        }
    }
}
