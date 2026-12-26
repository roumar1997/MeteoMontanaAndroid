package com.meteomontana.android.domain.usecase.journal

import com.meteomontana.android.domain.model.JournalSession

/**
 * De dónde salen las estadísticas de roca: [entries] es todo lo apuntado, con las repeticiones y con el grado que cada vía tiene
 * hoy. Los días, las semanas y las rachas cuentan todas las veces; los ascensos, los grados y las escuelas, cada línea una vez.
 * Primero se elige qué parte se mira y después se quitan las repeticiones: una línea de este año que también se hizo el pasado
 * cuenta en los dos. Igual en iOS y Android.
 */
class RockLog(private val entries: List<JournalSession> = emptyList()) {
    private val done = Diary.done(entries)

    val isEmpty: Boolean get() = done.isEmpty()

    fun years(): List<String> = JournalStatsCalculator.availableYears(done)

    /** Cada línea una vez, lo más reciente primero. */
    fun lines(filter: RockFilter): List<JournalSession> = Diary.clean(filter.on(done))

    /** Las de una modalidad («BOULDER» o «ROUTE»). */
    fun lines(filter: RockFilter, discipline: String): List<JournalSession> = lines(filter).filter { it.discipline == discipline }

    fun days(filter: RockFilter): List<RockDay> = filter.days(done)

    fun facts(filter: RockFilter): RockFacts = ClimbCharts.facts(lines(filter), filter.on(done))

    /** Escuela, cuántas líneas y grado máximo; primero la que más tiene. */
    fun schools(filter: RockFilter, today: String): List<Triple<String, Int, String?>> = JournalStatsCalculator.progression(lines(filter), today).perSchool

    /** Semanas con salida y grado máximo de cada trimestre. */
    fun progression(filter: RockFilter, today: String): JournalStatsCalculator.Progression = JournalStatsCalculator.progression(filter.on(done), today)

    fun summary(filter: RockFilter, today: String): JournalStatsCalculator.Summary {
        val lines = lines(filter)
        val times = JournalStatsCalculator.summary(filter.on(done), entries, today)
        // El mes sale de la gráfica de su año, que es lo que se ve al tocarlo.
        val best = filter.inEachYear().flatMap { lines(it) }.groupingBy { it.date.take(MONTH) }.eachCount().maxByOrNull { it.value }
        return JournalStatsCalculator.summary(lines, entries, today).copy(
            daysOut = times.daysOut, currentStreakWeeks = times.currentStreakWeeks,
            avgPerDay = if (times.daysOut == 0) 0.0 else (lines.size * 10 / times.daysOut) / 10.0,
            bestMonth = best?.key, bestMonthCount = best?.value ?: 0
        )
    }

    fun compareYears(year: String): YearComparison = GoalCalculator.compareYears(done, year)

    /** Solo los bloques o solo las vías. */
    fun only(route: Boolean): RockLog = RockLog(entries.filter { Diary.isRoute(it) == route })

    private fun RockFilter.inEachYear(): List<RockFilter> = if (day != null || year != null) listOf(this) else years().map { copy(year = it) }

    private companion object { const val MONTH = 7 }
}
