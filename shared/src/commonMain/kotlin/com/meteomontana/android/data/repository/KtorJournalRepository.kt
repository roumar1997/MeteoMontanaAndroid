package com.meteomontana.android.data.repository

import com.meteomontana.android.data.api.KtorJournalApi
import com.meteomontana.android.data.api.dto.CreateJournalRequest
import com.meteomontana.android.data.api.dto.JournalSessionDto
import com.meteomontana.android.data.api.dto.JournalStatsDto
import com.meteomontana.android.data.api.dto.toDomain
import com.meteomontana.android.data.cache.ServerPageCache
import com.meteomontana.android.domain.model.JournalSession
import com.meteomontana.android.domain.model.JournalStats
import com.meteomontana.android.domain.repository.JournalRepository
import kotlinx.serialization.builtins.ListSerializer

/** Mi diario se guarda en el móvil: sin conexión se siguen viendo lo hecho y los proyectos. */
class KtorJournalRepository(
    private val api: KtorJournalApi,
    private val cache: ServerPageCache = ServerPageCache(null)
) : JournalRepository {
    override suspend fun createJournalSession(req: CreateJournalRequest): JournalSession =
        api.createJournalSession(req).toDomain()
    override suspend fun getMyJournal(): List<JournalSession> =
        cache.load("journal/me", ListSerializer(JournalSessionDto.serializer())) { api.getMyJournal() }.map { it.toDomain() }
    override suspend fun getMyJournalFromServer(): List<JournalSession> = api.getMyJournal().map { it.toDomain() }
    override suspend fun getMyJournalStats(): JournalStats =
        cache.load("journal/me/stats", JournalStatsDto.serializer()) { api.getMyJournalStats() }.toDomain()
    override suspend fun getUserStats(uid: String): JournalStats =
        api.getUserStats(uid).toDomain()
    override suspend fun getUserJournal(uid: String): List<JournalSession> =
        api.getUserJournal(uid).map { it.toDomain() }
    override suspend fun deleteJournalSession(id: String) =
        api.deleteJournalSession(id)
    override suspend fun updateJournalDate(id: String, date: String): JournalSession =
        api.updateJournalDate(id, date).toDomain()
    override suspend fun updateJournalStyle(id: String, aVista: Boolean, alFlash: Boolean, attempts: Int?): JournalSession =
        api.updateJournalStyle(id, aVista, alFlash, attempts).toDomain()
}
