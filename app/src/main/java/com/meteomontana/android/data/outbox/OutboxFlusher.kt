package com.meteomontana.android.data.outbox

import co.touchlab.kermit.Logger
import com.meteomontana.android.data.api.dto.CreateJournalRequest
import com.meteomontana.android.data.api.dto.CreateNoteRequest
import com.meteomontana.android.domain.port.NetworkMonitor
import com.meteomontana.android.domain.usecase.journal.CreateJournalEntryUseCase
import com.meteomontana.android.domain.usecase.journal.DeleteJournalEntryUseCase
import com.meteomontana.android.domain.usecase.journal.GetMyServerJournalUseCase
import com.meteomontana.android.domain.usecase.notes.CreateNoteUseCase
import com.meteomontana.android.domain.journal.JournalEntries
import com.meteomontana.android.domain.journal.journalViaKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import android.app.Activity
import android.app.Application
import android.os.Bundle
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
    private val contributions: ContributionQueue,
    private val createNote: CreateNoteUseCase,
    private val createJournalEntry: CreateJournalEntryUseCase,
    private val getServerJournal: GetMyServerJournalUseCase,
    private val deleteJournalEntry: DeleteJournalEntryUseCase,
    private val addFavorite: com.meteomontana.android.domain.usecase.favorites.AddFavoriteUseCase,
    private val removeFavorite: com.meteomontana.android.domain.usecase.favorites.RemoveFavoriteUseCase,
    private val flushPendingHeight: com.meteomontana.android.domain.usecase.profile.FlushPendingHeightUseCase,
    private val gymSessions: com.meteomontana.android.domain.usecase.gym.RecordGymSessionUseCase,
    private val chatMutes: com.meteomontana.android.domain.chat.ChatMutes
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val log = Logger.withTag("Outbox")
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    /** Volver la conexión y volver a la app pueden coincidir: sin esto la misma fila se mandaría dos veces. */
    private val flushing = Mutex()

    /** Al arrancar con conexión, cada vez que vuelva y cada vez que se vuelve a la app. */
    fun start(app: Application) {
        scope.launch { networkMonitor.isOnline.filter { it }.collect { flush(); syncGymSessions() } }
        // Chats silenciados: al arrancar con conexión y cada vez que vuelva.
        scope.launch { networkMonitor.isOnline.filter { it }.collect { chatMutes.sync() } }
        app.registerActivityLifecycleCallbacks(BackToApp { scope.launch { if (networkMonitor.isOnline.value) flush() } })
    }

    /** Entrenos de rocodromo apuntados sin red (con sus boards y nombres): se suben al volver la conexion o al abrir la app. */
    private suspend fun syncGymSessions() { runCatching { gymSessions.syncPending() } }

    private suspend fun flush() = flushing.withLock {
        runCatching { contributions.flush() }.onFailure { log.w("Propuestas sin enviar: ${it.message}") }
        flushRest()
    }

    private suspend fun flushRest() {
        val pending = outbox.all().filter { it.type !in CONTRIBUTIONS }
        if (pending.isEmpty()) return
        log.i("Drenando outbox: ${pending.size} pendientes")
        pending.forEach { waiting ->
            // Mientras se mandaban las de antes puede haberse quitado, o haber entrado otra persona.
            val row = outbox.byId(waiting.id) ?: return@forEach
            val result = runCatching {
                when (row.type) {
                    OutboxType.NOTE -> {
                        val req = json.decodeFromString<CreateNoteRequest>(row.payloadJson)
                        createNote(row.schoolId, req.text, req.photoUrl)
                    }
                    OutboxType.JOURNAL -> {
                        val req = json.decodeFromString<CreateJournalRequest>(row.payloadJson)
                        // Idempotente: si esa vía ya está en el diario ese día (p.ej. se
                        // marcó también en otro sitio), NO la creamos otra vez.
                        // Clave POR lineId (journalViaKey) para no confundir homónimas.
                        val key = journalViaKey(req.schoolId, req.lineId, req.blockName)
                        val journal = getServerJournal()
                        if (!JournalEntries.isRepeated(journal, key, req.date, req.status)) createJournalEntry(req)
                        JournalEntries.projectsLeftBehind(journal, key, req.status).forEach { deleteJournalEntry(it.id) }
                    }
                    OutboxType.JOURNAL_DELETE -> {
                        // payload = clave journalViaKey ("escuela|#lineId", o por
                        // nombre en entradas antiguas sin lineId). Resolvemos la
                        // entrada real con la MISMA función de clave y la borramos.
                        // ANTES se comparaba solo por nombre → nunca casaba con las
                        // claves por id → el borrado offline se perdía al reconectar
                        // (el ✓ reaparecía). Ahora casa por id y por nombre-legado.
                        JournalEntries.toDelete(getServerJournal(), row.payloadJson).forEach { deleteJournalEntry(it.id) }
                        // Si no existe, ya estaba borrada → se considera hecho.
                    }
                    // Borrada por su id: si ya no está, se considera hecho.
                    OutboxType.JOURNAL_DELETE_ID -> if (getServerJournal().any { it.id == row.payloadJson }) deleteJournalEntry(row.payloadJson)
                    OutboxType.FAVORITE -> addFavorite(row.schoolId)
                    OutboxType.FAVORITE_DELETE -> removeFavorite(row.schoolId)
                    // Altura elegida sin red: la sube su caso de uso (y él mismo limpia la fila).
                    OutboxType.HEIGHT -> { flushPendingHeight(); return@forEach }
                    // Lo guardó una versión más nueva: se conserva, no se da por enviado.
                    else -> { log.w("Tipo desconocido en outbox: ${row.type}"); return@forEach }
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

    private companion object {
        /** Las lleva [ContributionQueue]. */
        val CONTRIBUTIONS = setOf(OutboxType.CONTRIBUTION, OutboxType.CONTRIBUTION_BOULDER, OutboxType.CONTRIBUTION_EDIT_BLOCK)
    }
}

/** Avisa cada vez que la app vuelve a estar delante. */
private class BackToApp(private val onBack: () -> Unit) : Application.ActivityLifecycleCallbacks {
    private var visible = 0
    override fun onActivityStarted(activity: Activity) { if (visible++ == 0) onBack() }
    // Al girar, la nueva pantalla puede empezar antes de que pare la vieja, y al registrarse ya había una visible: nunca por debajo de cero.
    override fun onActivityStopped(activity: Activity) { visible = (visible - 1).coerceAtLeast(0) }
    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
    override fun onActivityResumed(activity: Activity) = Unit
    override fun onActivityPaused(activity: Activity) = Unit
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
    override fun onActivityDestroyed(activity: Activity) = Unit
}
