package com.meteomontana.android.domain.usecase.journal

import com.meteomontana.android.domain.model.JournalSession
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Repetir una vía es otro día de escalada, pero no otra vía. */
class RockLogTest {
    private fun entry(id: String, line: String, date: String, grade: String = "6a") = JournalSession(
        id, "z", "z", null, line, grade, null, date, "${date}T10:00:00Z", lineId = line, status = "DONE"
    )

    private val log = RockLog(listOf(
        entry("1", "a", "2025-05-01"), entry("2", "a", "2026-05-01"), entry("3", "a", "2026-05-08"), entry("4", "b", "2026-05-08", "7a")
    ))

    @Test
    fun losDiasCuentanLasRepeticionesYLosAscensosNo() {
        val f = log.facts(RockFilter())
        assertEquals(2 to 3, f.ascents to f.days)
        assertEquals(3, log.days(RockFilter()).size)
    }

    @Test
    fun unaViaRepetidaCuentaEnCadaAño() {
        assertEquals(1, log.lines(RockFilter(year = "2025")).size)
        assertEquals(2, log.lines(RockFilter(year = "2026")).size)
        val c = log.compareYears("2026")
        assertEquals(listOf(2, 1), listOf(c.ascents, c.previousAscents))
        assertEquals(listOf(2, 1), listOf(c.days, c.previousDays))
    }

    @Test
    fun elGradoEsElQueLaViaTieneHoy() {
        val state = ProfileJournalState.EMPTY.received(listOf(entry("1", "a", "2026-05-01")), "2026-12-26")
            .described(mapOf("1" to ViaCatalogInfo("1", null, grade = "6c")))
        assertEquals("6c", state.rock.facts(RockFilter()).maxGrade)
        assertTrue(state.logged.single().grade == "6a")
    }
}
