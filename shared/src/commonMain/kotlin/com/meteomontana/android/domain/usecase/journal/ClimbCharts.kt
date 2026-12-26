package com.meteomontana.android.domain.usecase.journal

import com.meteomontana.android.domain.model.JournalSession
import com.meteomontana.android.domain.model.gym.GymAscent
import com.meteomontana.android.domain.model.gym.GymBreakdown
import com.meteomontana.android.domain.util.GradeRange

/** Una columna del histograma de grados. [key] es el grado, o [ClimbCharts.EASY] para todo lo de quinto o menos. */
data class GradeColumn(val key: String, val count: Int)

/** Los números de «Datos» en roca. */
data class RockFacts(
    val ascents: Int,
    val days: Int,
    val perDay: Double,
    val schools: Int,
    val maxGrade: String?,
    val flashPercent: Int,
    val onsightPercent: Int
)

/**
 * Las gráficas de Estadísticas: qué columnas salen y qué hay dentro de cada una. Cálculo puro sobre el diario, igual en iOS y
 * Android. La escala va seguida (de lo más fácil a tu máximo): un grado sin nada deja su hueco, que también dice algo.
 */
object ClimbCharts {
    /** «≤5+»: quintos y por debajo van juntos, que ahí el matiz no aporta. */
    const val EASY = "5"

    /** Las columnas que hay, de fácil a difícil. */
    val ladder: List<String> =
        listOf(EASY) + (6..9).flatMap { n -> listOf("a", "b", "c").flatMap { l -> listOf("$n$l", "$n$l+") } }

    /** La columna de un grado (uno doble, la del alto, igual en roca y en rocódromo); null si no es un grado que se entienda. */
    fun columnOf(grade: String?): String? {
        val g = GradeRange.high(grade)?.lowercase() ?: return null
        if (g in ladder) return g
        val rank = JournalStatsCalculator.gradeRank(g)
        return when {
            rank == 0 -> null
            rank < FIRST_SIXTH -> EASY
            // «6», «7+»: sin letra cuenta como su «a».
            else -> ladder.lastOrNull { it != EASY && JournalStatsCalculator.gradeRank(it) <= rank }
        }
    }

    fun gradeColumns(entries: List<JournalSession>): List<GradeColumn> = columns(entries.mapNotNull { columnOf(it.grade) }.map { it to 1 })

    fun gymGradeColumns(items: List<GymAscent>): List<GradeColumn> =
        columns(GymBreakdown.byGrade(items).mapNotNull { (g, n) -> columnOf(g)?.let { it to n } })

    /** Roca y rocódromo juntos; lo apuntado por color no tiene grado y no entra. */
    fun allGradeColumns(entries: List<JournalSession>, items: List<GymAscent>): List<GradeColumn> =
        columns((gradeColumns(entries) + gymGradeColumns(items)).map { it.key to it.count })

    /** Lo de una columna, lo más reciente primero: tantos como dice la columna. */
    fun inColumn(entries: List<JournalSession>, key: String): List<JournalSession> =
        entries.filter { columnOf(it.grade) == key }.sortedByDescending { it.date }

    /** Ascensos de cada mes de [year], de enero a diciembre. */
    fun months(entries: List<JournalSession>, year: String): List<Int> {
        val byMonth = entries.filter { it.date.startsWith(year) }.groupingBy { it.date.substring(5, 7) }.eachCount()
        return (1..12).map { byMonth[it.toString().padStart(2, '0')] ?: 0 }
    }

    /** Lo de un mes («2026-07»), lo más duro primero. */
    fun inMonth(entries: List<JournalSession>, month: String): List<JournalSession> =
        entries.filter { it.date.startsWith(month) }.sortedWith(
            compareByDescending<JournalSession> { JournalStatsCalculator.gradeRank(it.grade.orEmpty()) }.thenByDescending { it.date }
        )

    /** [entries]: lo hecho, cada línea una vez. [logged]: lo mismo con las repeticiones, que también son días de roca. */
    fun facts(entries: List<JournalSession>, logged: List<JournalSession>): RockFacts {
        val days = JournalStatsCalculator.rockDays(logged)
        fun percent(n: Int) = if (entries.isEmpty()) 0 else (n * 100.0 / entries.size).let { kotlin.math.round(it).toInt() }
        return RockFacts(
            ascents = entries.size,
            days = days,
            perDay = if (days == 0) 0.0 else kotlin.math.round(entries.size * 10.0 / days) / 10,
            schools = entries.mapNotNull { it.schoolId ?: it.schoolName }.distinct().size,
            maxGrade = entries.mapNotNull { it.grade }.maxByOrNull(JournalStatsCalculator::gradeRank),
            flashPercent = percent(entries.count { it.alFlash }),
            onsightPercent = percent(entries.count { it.aVista })
        )
    }

    private const val FIRST_SIXTH = 600

    private fun columns(counts: List<Pair<String, Int>>): List<GradeColumn> {
        val sums = counts.groupBy({ it.first }, { it.second }).mapValues { it.value.sum() }
        val present = ladder.indices.filter { (sums[ladder[it]] ?: 0) > 0 }
        if (present.isEmpty()) return emptyList()
        return ladder.subList(present.first(), present.last() + 1).map { GradeColumn(it, sums[it] ?: 0) }
    }
}
