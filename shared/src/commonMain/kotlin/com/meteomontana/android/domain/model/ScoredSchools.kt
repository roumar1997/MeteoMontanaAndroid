package com.meteomontana.android.domain.model

/** Las escuelas con su nota de hoy: para pintarlas en un mapa o decir cuál está mejor. */
data class ScoredSchools(val schools: List<School> = emptyList(), val scores: Map<String, SchoolScore> = emptyMap()) {
    fun score(id: String): Int? = scores[id]?.todayScore
    fun isWet(id: String): Boolean = scores[id]?.dryRock == false

    /** Con la nota de [forecast] para la escuela [id] si no la tenía: su punto dice lo mismo que su ficha. */
    fun withScoreOf(id: String?, forecast: Forecast?): ScoredSchools =
        if (id == null || forecast == null || id in scores) this
        else copy(scores = scores + (id to SchoolScore(id, forecast.current.score, emptyList(), forecast.current.dryRock)))
}
