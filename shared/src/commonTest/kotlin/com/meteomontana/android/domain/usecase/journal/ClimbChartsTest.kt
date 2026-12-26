package com.meteomontana.android.domain.usecase.journal

import com.meteomontana.android.domain.model.JournalSession
import com.meteomontana.android.domain.model.gym.GymAscent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ClimbChartsTest {
    private fun entry(id: String, grade: String?, date: String = "2026-07-06", school: String = "z", flash: Boolean = false, onsight: Boolean = false) =
        JournalSession(
            id = id, schoolId = school, schoolName = school, sector = null, blockName = id, grade = grade, notes = null, date = date,
            createdAt = "", alFlash = flash, aVista = onsight
        )

    @Test fun `quinto y por debajo van en la misma columna`() {
        assertEquals(ClimbCharts.EASY, ClimbCharts.columnOf("3"))
        assertEquals(ClimbCharts.EASY, ClimbCharts.columnOf("5C+"))
        assertEquals("6a+", ClimbCharts.columnOf(" 6A+ "))
        assertNull(ClimbCharts.columnOf("?"))
        assertNull(ClimbCharts.columnOf(null))
    }

    @Test fun `un grado doble va a la misma columna en roca y en rocodromo`() {
        val rock = listOf(entry("a", "7a/7a+"))
        val gym = listOf(GymAscent("route:solo:sent:7a/7a+", 1), GymAscent("board:kilter:7a/7a+:40", 1))
        assertEquals("7a+", ClimbCharts.columnOf("7A/7A+"))
        assertEquals(listOf("7a+" to 3), ClimbCharts.allGradeColumns(rock, gym).map { it.key to it.count })
        assertEquals(1, ClimbCharts.inColumn(rock, "7a+").size)
        assertEquals("7a/7a+", ClimbCharts.facts(rock + entry("b", "7a"), rock).maxGrade)
    }

    @Test fun `la escala va seguida entre lo mas facil y el maximo`() {
        val cols = ClimbCharts.gradeColumns(listOf(entry("a", "6a"), entry("b", "6b"), entry("c", "6b"), entry("d", null)))
        assertEquals(listOf("6a" to 1, "6a+" to 0, "6b" to 2), cols.map { it.key to it.count })
        assertEquals(emptyList(), ClimbCharts.gradeColumns(emptyList()))
    }

    @Test fun `dentro de una columna lo ultimo primero`() {
        val list = listOf(entry("vieja", "4", "2025-01-01"), entry("nueva", "5+", "2026-01-01"), entry("otra", "6a"))
        assertEquals(listOf("nueva", "vieja"), ClimbCharts.inColumn(list, ClimbCharts.EASY).map { it.id })
    }

    @Test fun `los doce meses de un año y lo mas duro de un mes primero`() {
        val list = listOf(entry("a", "6a"), entry("b", "7b"), entry("c", "8a", "2025-07-01"), entry("d", "6c", "2026-10-02"))
        val months = ClimbCharts.months(list, "2026")
        assertEquals(12, months.size)
        assertEquals(listOf(2, 1), listOf(months[6], months[9]))
        assertEquals(listOf("b", "a"), ClimbCharts.inMonth(list, "2026-07").map { it.id })
    }

    @Test fun `los datos redondean y no dividen entre cero`() {
        val list = listOf(entry("a", "6a", flash = true), entry("b", "7b"), entry("c", "6c", "2026-07-07", school = "p"))
        val f = ClimbCharts.facts(list, list)
        assertEquals(RockFacts(3, 2, 1.5, 2, "7b", 33, 0), f)
        assertEquals(RockFacts(0, 0, 0.0, 0, null, 0, 0), ClimbCharts.facts(emptyList(), emptyList()))
    }

    @Test fun `en rocodromo los colores no cuentan como grado`() {
        val cols = ClimbCharts.gymGradeColumns(listOf(GymAscent("azul", 9), GymAscent("route:solo:sent:6a", 2), GymAscent("board:kilter:5c:40", 1)))
        assertEquals(listOf(ClimbCharts.EASY to 1, "6a" to 2), cols.map { it.key to it.count })
    }
}
