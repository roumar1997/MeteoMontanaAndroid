package com.meteomontana.android.domain.usecase.journal

import com.meteomontana.android.domain.model.JournalSession
import com.meteomontana.android.domain.model.gym.GymAscent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RockFilterTest {
    private fun entry(id: String, grade: String?, date: String) =
        JournalSession(id = id, schoolId = "z", schoolName = "z", sector = null, blockName = id, grade = grade, notes = null, date = date, createdAt = "")

    private val diary = listOf(
        entry("a", "6a", "2026-07-06"), entry("b", "7b", "2026-07-06"), entry("c", "4", "2026-10-02"), entry("d", "6b", "2025-07-06"), entry("e", null, "2026-10-02")
    )

    private fun RockFilter.ids() = on(diary).map { it.id }

    @Test fun `sin elegir nada entra todo`() {
        assertEquals(diary, RockFilter().on(diary))
        assertFalse(RockFilter(year = "2026").narrow)
    }

    @Test fun `un dia suelto manda sobre el año y cambiar de año lo quita`() {
        val day = RockFilter(year = "2026").onDay("2026-07-06")
        assertEquals(listOf("a", "b"), day.ids())
        assertTrue(day.narrow)
        assertNull(day.inYear("2025").day)
        assertEquals(listOf("d"), day.inYear("2025").ids())
    }

    @Test fun `un tramo de grados deja fuera lo que no tiene grado`() {
        val span = RockFilter().tapGrade("6a").tapGrade("6b")
        assertEquals(listOf("a", "d"), span.ids())
        assertEquals(listOf("c"), RockFilter().tapGrade(ClimbCharts.EASY).ids())
        assertEquals(diary, span.anyGrade().on(diary))
    }

    @Test fun `los dias salen del ultimo al primero aunque ya haya uno elegido`() {
        val days = RockFilter(year = "2026", day = "2026-07-06").days(diary)
        assertEquals(listOf("2026-10-02" to 2, "2026-07-06" to 2), days.map { it.day to it.entries.size })
    }

    @Test fun `roca y rocodromo se suman en la misma escala`() {
        val all = ClimbCharts.allGradeColumns(diary, listOf(GymAscent("route:solo:sent:6a", 3), GymAscent("azul", 9)))
        assertEquals(4, all.first { it.key == "6a" }.count)
        assertEquals(diary.count { it.grade != null } + 3, all.sumOf { it.count })
    }
}
