package com.meteomontana.android.domain.usecase.schools

import com.meteomontana.android.domain.model.RangeDayScore
import com.meteomontana.android.domain.model.RangeScore
import com.meteomontana.android.domain.repository.ForecastRepository
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class PickedDaysTest {
    private val today = "2026-12-25"

    @Test fun `al dia siguiente el jueves elegido ya no esta`() {
        assertEquals(emptySet(), PickedDays.upcoming(setOf("2026-12-24"), today))
        assertEquals(setOf("2026-12-25", "2027-01-01"), PickedDays.upcoming(setOf("2026-12-24", "2026-12-25", "2027-01-01"), today))
    }

    @Test fun `se juntan hasta cinco y los pasados no ocupan sitio`() {
        val five = setOf("2026-12-24", "2026-12-26", "2026-12-27", "2026-12-28", "2026-12-29")
        assertEquals(five - "2026-12-24" + "2026-12-30", PickedDays.toggle(five, "2026-12-30", today))
        val full = five - "2026-12-24" + "2026-12-30"
        assertEquals(full, PickedDays.toggle(full, "2026-12-31", today))
        assertEquals(full - "2026-12-26", PickedDays.toggle(full, "2026-12-26", today))
    }

    /** Un servidor antiguo contesta 0 cuando no tiene ninguno de esos días; el nuevo no manda la escuela. En los dos, sin nota. */
    @Test fun `una escuela sin ninguno de esos dias se queda sin nota`() = runTest {
        val day = RangeDayScore("2026-12-26", 70, 0.0, 0, false)
        val answer = listOf(RangeScore("a", 70, 70, listOf(day), 0, 0.0), RangeScore("b", 0, 0, emptyList(), 0, 0.0))
        val useCase = GetRangeScoresUseCase(RangeOnly(answer))
        assertEquals(listOf("a"), useCase(listOf("a", "b", "c"), listOf("2026-12-26")).map { it.id })
    }
}

private class RangeOnly(private val answer: List<RangeScore>) : ForecastRepository {
    override suspend fun getRangeScores(ids: List<String>, dates: List<String>) = answer
    override suspend fun getForecast(schoolId: String) = error("no se pide")
    override suspend fun getForecastByLocation(lat: Double, lon: Double, schoolId: String?) = error("no se pide")
    override suspend fun getTodayScores(ids: List<String>) = error("no se pide")
    override suspend fun getRainOutlook(ids: List<String>) = error("no se pide")
}
