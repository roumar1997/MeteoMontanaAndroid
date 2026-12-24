package com.meteomontana.android.ui.assistant

import com.meteomontana.android.presentation.assistant.AssistantPresenter
import com.meteomontana.android.presentation.assistant.*
import com.meteomontana.android.data.local.JournalDoneStore
import com.meteomontana.android.data.outbox.OutboxRepository
import com.meteomontana.android.data.outbox.OutboxType
import com.meteomontana.android.domain.port.NetworkMonitor
import com.meteomontana.android.domain.usecase.assistant.AssistantActions
import com.meteomontana.android.domain.usecase.favorites.AddFavoriteUseCase
import com.meteomontana.android.domain.usecase.favorites.RemoveFavoriteUseCase
import com.meteomontana.android.domain.usecase.journal.CreateJournalEntryUseCase
import com.meteomontana.android.domain.usecase.profile.GetWeekendAlertUseCase
import com.meteomontana.android.domain.usecase.profile.UpdateWeekendAlertUseCase
import javax.inject.Inject
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Las acciones que el asistente hace por ti tras CONFIRMAR: favoritas, avisos de fin de semana y de cada mañana, y
 * apuntar una vía en el diario (a la cola si no hay red). Devuelven la frase de respuesta. Sacado de
 * AssistantViewModel (2026-11-05).
 */
class AssistantActionRunner @Inject constructor(
    private val createJournalEntry: CreateJournalEntryUseCase,
    private val outboxRepo: OutboxRepository,
    private val networkMonitor: NetworkMonitor,
    private val journalDoneStore: JournalDoneStore,
    private val addFavoriteUseCase: AddFavoriteUseCase,
    private val removeFavoriteUseCase: RemoveFavoriteUseCase,
    private val getWeekendAlert: GetWeekendAlertUseCase,
    private val updateWeekendAlert: UpdateWeekendAlertUseCase
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    suspend fun addFavorite(schoolId: String) = addFavoriteUseCase(schoolId)
    suspend fun removeFavorite(schoolId: String) = removeFavoriteUseCase(schoolId)

    suspend fun weekendAlert(action: PendingAction, p: AssistantPresenter): String {
        val change = AssistantActions.withSchoolAlert(getWeekendAlert(), action.schoolId)
        if (change.already) return p.alreadyInWeekendAlert(action.schoolName)
        val alert = change.alert ?: return p.weekendAlertFull()
        updateWeekendAlert(alert)
        return p.weekendAlertDone(action.schoolName)
    }

    suspend fun morningAlert(p: AssistantPresenter): String {
        val change = AssistantActions.withMorningAlert(getWeekendAlert())
        if (change.already) return p.morningAlertAlready()
        val alert = change.alert ?: throw IllegalStateException("aviso no disponible")
        updateWeekendAlert(alert)
        return p.morningAlertDone()
    }

    /** Apunta la vía como hecha o proyecto; sin red va a la cola y se sube al recuperar la conexión. */
    suspend fun log(action: PendingAction, p: AssistantPresenter): String {
        val hit = action.hit ?: throw IllegalStateException("falta la vía")
        val date = action.date ?: throw IllegalStateException("falta la fecha")
        val status = if (action.kind == "LOG_PROJECT") "PROJECT" else "DONE"
        val req = AssistantActions.journalRequest(hit, status, date)
        val sent = networkMonitor.isOnline.value && runCatching { createJournalEntry(req) }.isSuccess
        if (!sent) outboxRepo.enqueue(OutboxType.JOURNAL, hit.schoolId, json.encodeToString(req))
        if (status == "DONE") journalDoneStore.add(AssistantActions.doneKey(hit))
        val line = hit.lineName ?: hit.blockName
        return when {
            !sent -> p.loggedOffline(line)
            status == "DONE" -> p.loggedDone(line)
            else -> p.loggedProject(line)
        }
    }
}
