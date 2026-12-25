package com.meteomontana.android.domain.usecase.journal

import com.meteomontana.android.domain.model.JournalSession
import kotlin.test.Test
import kotlin.test.assertEquals

class DiaryTest {
    private fun entry(
        id: String, name: String = id, date: String = "2026-11-10", grade: String? = "6a", school: String = "s1", sector: String? = null, line: String? = null,
        status: String = "DONE", route: Boolean = false, onsight: Boolean = false, flash: Boolean = false
    ) = JournalSession(
        id, school, "Escuela $school", sector, name, grade, null, date, "", if (route) "ROUTE" else "BOULDER", line, status, aVista = onsight, alFlash = flash
    )

    private fun ids(list: List<JournalSession>) = list.map { it.id }

    @Test
    fun `the same line logged twice shows once with its latest day`() {
        val list = Diary.clean(listOf(entry("a", "Techo", "2026-10-01", line = "l1"), entry("b", "Techo", "2026-11-01", line = "l1")))
        assertEquals(listOf("b"), ids(list))
    }

    @Test
    fun `two lines with the same name are two lines`() {
        assertEquals(2, Diary.clean(listOf(entry("a", "Sin nombre", line = "l1"), entry("b", "Sin nombre", line = "l2"))).size)
    }

    @Test
    fun `a line that was a project and is now done keeps both`() {
        val list = Diary.clean(listOf(entry("a", line = "l1", status = Diary.PROJECT, date = "2026-11-12"), entry("b", line = "l1")))
        assertEquals(listOf("b"), ids(Diary.done(list)))
        assertEquals(listOf("a"), ids(Diary.projects(list)))
    }

    @Test
    fun `what was deleted offline is hidden by line or by name`() {
        val list = listOf(entry("a", line = "l1"), entry("b", "Techo"), entry("c"))
        assertEquals(listOf("c"), ids(Diary.clean(list, setOf("s1|#l1", "s1|techo"))))
    }

    @Test
    fun `grades and filters use the grade the line has today`() {
        val list = listOf(entry("a", grade = "6a"), entry("b", grade = "7a/7a+"))
        val info = mapOf("a" to ViaCatalogInfo("1", null, "6c"))
        assertEquals(listOf("7a+" to 1, "7a" to 1, "6c" to 1), Diary.grades(list, info))
        assertEquals(listOf("a"), ids(Diary.filter(list, info, DiaryFilter(grades = setOf("6c")))))
        assertEquals(listOf("b"), ids(Diary.filter(list, info, DiaryFilter(grades = setOf("7a+")))))
    }

    @Test
    fun `search looks at name school sector and stone without accents`() {
        val list = listOf(entry("a", "Fisura"), entry("b", "Lanza"))
        val info = mapOf("b" to ViaCatalogInfo("12", "Pradéra"))
        assertEquals(listOf("b"), ids(Diary.filter(list, info, DiaryFilter("pradera"))))
        assertEquals(listOf("a", "b"), ids(Diary.filter(list, info, DiaryFilter(" ESCUELA "))))
        assertEquals(listOf("b"), ids(Diary.filter(list, info, DiaryFilter("12"))))
    }

    @Test
    fun `both styles together show either of them`() {
        val list = listOf(entry("a", onsight = true), entry("b", flash = true), entry("c"))
        assertEquals(listOf("a", "b"), ids(Diary.filter(list, emptyMap(), DiaryFilter(onsight = true, flash = true))))
        assertEquals(listOf("b"), ids(Diary.filter(list, emptyMap(), DiaryFilter(flash = true))))
    }

    @Test
    fun `months go from latest to oldest`() {
        val months = Diary.months(listOf(entry("a", date = "2025-12-30"), entry("b", date = "2026-11-02"), entry("c", date = "2026-11-20")))
        assertEquals(listOf("2026-11" to 2, "2025-12" to 1), months.map { it.month to it.entries.size })
    }

    @Test
    fun `sectors count and keep the hardest and its photo`() {
        val list = listOf(entry("a", grade = "6a", sector = "Techos"), entry("b", grade = "7a", sector = "techos"), entry("c"))
        val sectors = Diary.sectors(list, mapOf("a" to ViaCatalogInfo("1", "Techos", "6a", photoUrl = "foto")))
        assertEquals(DiarySector("Techos", 2, "7a", "foto", null), sectors.single())
        assertEquals(listOf("c"), ids(Diary.withoutSector(list, emptyMap())))
    }

    @Test
    fun `schools with more go first`() {
        val list = listOf(entry("a", school = "x"), entry("b", school = "y"), entry("c", school = "y"))
        assertEquals(listOf("y" to 2, "x" to 1), Diary.bySchool(list).map { it.id to it.entries.size })
    }

    @Test
    fun `stats count what the diary lists with the grade of today`() {
        val list = listOf(entry("a", grade = "6a"), entry("b", grade = "7a", route = true), entry("c", grade = "8a", status = Diary.PROJECT), entry("d", grade = "5", school = "s2"))
        val stats = Diary.stats(list, mapOf("a" to ViaCatalogInfo("1", null, "6c")))
        assertEquals(listOf(3, 2, 1, 2, 1), listOf(stats.blockCount, stats.boulderCount, stats.routeCount, stats.schoolCount, stats.projectCount))
        assertEquals(listOf("6c", "7a", "7a"), listOf(stats.maxBoulderGrade, stats.maxRouteGrade, stats.maxGrade))
    }

    @Test fun `sin nada elegido no hay filtro`() {
        assertEquals(false, DiaryFilter(query = "  ").active)
        assertEquals(true, DiaryFilter(query = "pla").active)
        assertEquals(true, DiaryFilter(grades = setOf("6a")).active)
        assertEquals(true, DiaryFilter(flash = true).active)
    }
}
