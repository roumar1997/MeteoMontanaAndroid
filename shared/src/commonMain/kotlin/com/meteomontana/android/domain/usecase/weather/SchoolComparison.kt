package com.meteomontana.android.domain.usecase.weather

import com.meteomontana.android.domain.model.BestDay
import com.meteomontana.android.domain.model.Forecast
import kotlin.math.roundToInt

/** Lo que se compara de una escuela, ya redondeado como se enseña. */
data class ComparedSchool(
    val id: String,
    val name: String,
    val score: Int,
    val dryRock: Boolean,
    val rockType: String?,
    val distanceKm: Double?,
    val temperature: Int,
    val wind: Int,
    val humidity: Int,
    val rainChance: Int,
    /** Las horas buenas de hoy («10», «14»); null si no hay. */
    val windowStart: Int?,
    val windowEnd: Int?,
    val bestDay: BestDay?
)

/** Comparar escuelas: la misma cuenta en iOS y Android. */
object SchoolComparison {
    fun of(forecast: Forecast, rockType: String?, distanceKm: Double?): ComparedSchool = with(forecast) {
        ComparedSchool(
            schoolId, schoolName, current.score, current.dryRock, rockType, distanceKm, current.temperature.roundToInt(), current.windSpeed.roundToInt(),
            current.humidity.roundToInt(), current.precipitationProbability, bestWindow?.start?.let(::hour), bestWindow?.end?.let(::hour), bestDay
        )
    }

    /** La de más nota; con la misma nota, la seca y, si siguen igual, la más cercana. */
    fun winner(schools: List<ComparedSchool>): ComparedSchool? =
        schools.sortedWith(compareByDescending<ComparedSchool> { it.score }.thenByDescending { it.dryRock }.thenBy { it.distanceKm ?: Double.MAX_VALUE }).firstOrNull()

    /** Dónde está el valor más bajo. Si todas tienen el mismo no destaca ninguna. */
    fun lowest(values: List<Double?>): Set<Int> {
        val known = values.filterNotNull()
        val min = known.minOrNull() ?: return emptySet()
        if (known.size < 2 || known.all { it == min }) return emptySet()
        return values.indices.filter { values[it] == min }.toSet()
    }

    /** «2026-12-24T08:00» u «08:00» → 8. */
    private fun hour(time: String): Int? = time.substringAfter('T').take(2).toIntOrNull()
}
