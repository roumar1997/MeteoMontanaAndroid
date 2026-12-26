package com.meteomontana.android.domain.usecase.journal

import com.meteomontana.android.data.api.dto.CreateJournalRequest
import com.meteomontana.android.domain.model.JournalSession
import com.meteomontana.android.domain.model.JournalStats
import com.meteomontana.android.domain.model.gym.StyleAttempts
import com.meteomontana.android.domain.repository.JournalRepository
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class EditAscentUseCaseTest {
    private val calls = mutableListOf<String>()
    private val entry = JournalSession(
        id = "e", schoolId = "s", schoolName = null, sector = null, blockName = "La ola", grade = "6a", notes = null,
        date = "2026-12-20T00:00:00", createdAt = "2026-12-20", alFlash = true, attempts = 1
    )
    private val repo = object : JournalRepository {
        override suspend fun createJournalSession(req: CreateJournalRequest): JournalSession = error("no")
        override suspend fun getMyJournal(): List<JournalSession> = error("no")
        override suspend fun getMyJournalFromServer(): List<JournalSession> = error("no")
        override suspend fun getMyJournalStats(): JournalStats = error("no")
        override suspend fun getUserStats(uid: String): JournalStats = error("no")
        override suspend fun getUserJournal(uid: String): List<JournalSession> = error("no")
        override suspend fun deleteJournalSession(id: String) = error("no")
        override suspend fun updateJournalDate(id: String, date: String): JournalSession { calls += "date $date"; return entry }
        override suspend fun updateJournalStyle(id: String, aVista: Boolean, alFlash: Boolean, attempts: Int?): JournalSession {
            calls += "style $aVista $alFlash $attempts"; return entry
        }
    }
    private val edit = EditAscentUseCase(repo)

    @Test fun `sin cambios no se manda nada`() = runTest {
        edit(entry, "2026-12-20", entry.styleAttempts())
        assertEquals(emptyList(), calls)
    }

    @Test fun `solo el dia`() = runTest {
        edit(entry, "2026-12-19", entry.styleAttempts())
        assertEquals(listOf("date 2026-12-19"), calls)
    }

    @Test fun `de flash a tres intentos`() = runTest {
        edit(entry, "2026-12-20", StyleAttempts(flash = false, attempts = 3))
        assertEquals(listOf("style false false 3"), calls)
    }

    @Test fun `quitar el estilo quita tambien los intentos`() = runTest {
        edit(entry, "2026-12-20", StyleAttempts(flash = false, attempts = null))
        assertEquals(listOf("style false false 0"), calls)
    }

    @Test fun `de flash a vista no toca los intentos porque siguen siendo uno`() = runTest {
        edit(entry, "2026-12-20", StyleAttempts(flash = false, attempts = 1, onsight = true))
        assertEquals(listOf("style true false null"), calls)
    }
}
