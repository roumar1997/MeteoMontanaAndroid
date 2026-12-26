package com.meteomontana.android.ui.screens.profile

import com.meteomontana.android.data.outbox.OutboxRepository
import com.meteomontana.android.data.outbox.OutboxType
import com.meteomontana.android.domain.model.JournalSession
import com.meteomontana.android.domain.usecase.journal.Diary
import com.meteomontana.android.domain.usecase.journal.GetJournalViaInfoUseCase
import com.meteomontana.android.domain.usecase.journal.GetMyJournalUseCase
import com.meteomontana.android.domain.usecase.journal.GetUserJournalUseCase
import com.meteomontana.android.domain.usecase.journal.ViaCatalogInfo
import javax.inject.Inject

/** Trae el diario de una persona (null = el mío), ya sin repetidos ni lo borrado sin conexión. */
class DiarySource @Inject constructor(
    private val getMyJournal: GetMyJournalUseCase,
    private val getUserJournal: GetUserJournalUseCase,
    private val getViaInfo: GetJournalViaInfoUseCase,
    private val outbox: OutboxRepository
) {
    suspend fun entries(uid: String?): List<JournalSession> = Diary.clean(logged(uid))

    /** Con las repeticiones: cada vez que se apuntó. */
    suspend fun logged(uid: String?): List<JournalSession> {
        if (uid != null) return getUserJournal(uid)
        val waiting = outbox.all()
        fun deleted(type: String) = waiting.filter { it.type == type }.map { it.payloadJson }.toSet()
        val ids = deleted(OutboxType.JOURNAL_DELETE_ID)
        return Diary.kept(getMyJournal().filter { it.id !in ids }, deleted(OutboxType.JOURNAL_DELETE))
    }

    /** Apunta un borrado que no ha llegado al servidor: deja de salir ya y se manda al volver la conexión. */
    suspend fun deleteLater(entryId: String) = outbox.enqueue(OutboxType.JOURNAL_DELETE_ID, "", entryId)

    /** Foto, piedra, sector y grado de hoy de cada apunte. */
    suspend fun info(entries: List<JournalSession>): Map<String, ViaCatalogInfo> = getViaInfo(entries)
}
