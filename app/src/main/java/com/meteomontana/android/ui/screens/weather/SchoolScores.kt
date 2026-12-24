package com.meteomontana.android.ui.screens.weather

import com.meteomontana.android.data.saved.CachedSchoolsRepository
import com.meteomontana.android.domain.model.School
import com.meteomontana.android.domain.model.SchoolScore
import com.meteomontana.android.domain.usecase.schools.GetSchoolsUseCase
import com.meteomontana.android.domain.usecase.schools.GetTodayScoresUseCase
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import javax.inject.Inject

/** Las escuelas con su nota de hoy, para pintarlas en un mapa. */
data class ScoredSchools(val schools: List<School> = emptyList(), val scores: Map<String, SchoolScore> = emptyMap()) {
    fun score(id: String): Int? = scores[id]?.todayScore
    fun isWet(id: String): Boolean = scores[id]?.dryRock == false
}

/** Primero lo guardado en el móvil, luego lo del servidor y al final las notas: cada paso se enseña en cuanto está. */
class ScoredSchoolsSource @Inject constructor(
    private val cached: CachedSchoolsRepository,
    private val getSchools: GetSchoolsUseCase,
    private val getTodayScores: GetTodayScoresUseCase
) {
    fun load(): Flow<ScoredSchools> = flow {
        var schools = attempt { cached.load() }.orEmpty()
        if (schools.isNotEmpty()) emit(ScoredSchools(schools))
        schools = attempt { getSchools() } ?: schools
        if (schools.isEmpty()) return@flow
        emit(ScoredSchools(schools, attempt { getTodayScores(schools.map { it.id }) }.orEmpty().associateBy { it.id }))
    }

    /** Sin red no hay pines nuevos, y ya está: el mapa sigue sirviendo. */
    private suspend fun <T> attempt(block: suspend () -> T): T? = try {
        block()
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }
}
