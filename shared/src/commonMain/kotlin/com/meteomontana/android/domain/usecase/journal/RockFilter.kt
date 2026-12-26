package com.meteomontana.android.domain.usecase.journal

import com.meteomontana.android.domain.model.JournalSession
import com.meteomontana.android.domain.util.GradeSpan

/** Qué parte del diario de roca se mira en Estadísticas: un año, un día suelto y unos grados. Igual en las dos apps. */
data class RockFilter(val year: String? = null, val day: String? = null, val grades: GradeSpan = GradeSpan()) {
    /** Más estrecho que un año: los resúmenes de temporada no dirían la verdad. */
    val narrow: Boolean get() = day != null || grades.active

    /** Lo del diario que entra, en su orden. */
    fun on(entries: List<JournalSession>): List<JournalSession> = entries.filter { inTime(it) && inGrades(it) }

    /** Otro año es otra cosa: el día suelto se quita. */
    fun inYear(year: String?): RockFilter = copy(year = year, day = null)

    fun onDay(day: String?): RockFilter = copy(day = day)

    fun tapGrade(grade: String): RockFilter = copy(grades = grades.tap(grade, ClimbCharts.ladder))

    fun anyGrade(): RockFilter = copy(grades = GradeSpan())

    /** Los días que se pueden elegir, el último primero, con lo hecho en cada uno: una línea repetida sale en todos sus días. */
    fun days(entries: List<JournalSession>): List<RockDay> =
        onDay(null).on(entries).groupBy { it.date }.map { (day, list) -> RockDay(day, Diary.clean(list)) }.sortedByDescending { it.day }

    private fun inTime(e: JournalSession): Boolean = (day ?: year)?.let { e.date.startsWith(it) } ?: true

    private fun inGrades(e: JournalSession): Boolean = !grades.active || ClimbCharts.columnOf(e.grade)?.let { grades.has(it, ClimbCharts.ladder) } ?: false
}

data class RockDay(val day: String, val entries: List<JournalSession>)
