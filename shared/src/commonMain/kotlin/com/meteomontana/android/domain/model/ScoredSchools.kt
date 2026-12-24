package com.meteomontana.android.domain.model

/** Las escuelas con su nota de hoy: para pintarlas en un mapa o decir cuál está mejor. */
data class ScoredSchools(val schools: List<School> = emptyList(), val scores: Map<String, SchoolScore> = emptyMap()) {
    fun score(id: String): Int? = scores[id]?.todayScore
    fun isWet(id: String): Boolean = scores[id]?.dryRock == false
}
