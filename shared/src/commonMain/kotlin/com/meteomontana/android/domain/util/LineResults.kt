package com.meteomontana.android.domain.util

import com.meteomontana.android.domain.model.LineSearchHit

/** Lo que la pestaña «Vías y bloques» hace con sus resultados antes de pintarlos. Compartido por Android e iOS. */
object LineResults {
    /** Texto libre sobre lo ya filtrado: vía, piedra, sector o escuela, sin distinguir tildes ni mayúsculas. */
    fun matching(hits: List<LineSearchHit>, query: String): List<LineSearchHit> {
        val q = SearchText.normalize(query.trim())
        if (q.isEmpty()) return hits
        return hits.filter { h ->
            listOf(h.lineName, h.blockName, h.sectorName, h.schoolName).any { it != null && q in SearchText.normalize(it) }
        }
    }

    /** El grado más fácil y el más difícil, con [ladder] de fácil a difícil. Null si ninguno está en la escalera. */
    fun gradeSpan(hits: List<LineSearchHit>, ladder: List<String>): Pair<String, String>? {
        val index = ladder.withIndex().associate { (i, g) -> g.lowercase() to i }
        val found = hits.mapNotNull { index[it.grade?.trim()?.lowercase()] }
        if (found.isEmpty()) return null
        return ladder[found.min()] to ladder[found.max()]
    }

    /** Resultados de una escuela por sector; los que no tienen sector van al final con nombre null. */
    fun sectors(hits: List<LineSearchHit>): List<SectorBucket> =
        hits.groupBy { it.sectorName?.trim()?.ifEmpty { null } }
            .map { (name, list) -> SectorBucket(name, list) }
            .sortedBy { it.name == null }
}

/** Texto listo para comparar: en minúsculas y sin tildes. */
object SearchText {
    private const val FROM = "áàäâãéèëêíìïîóòöôõúùüûñç"
    private const val TO = "aaaaaeeeeiiiiooooouuuunc"

    fun normalize(text: String): String = buildString(text.length) {
        text.lowercase().forEach { c -> append(FROM.indexOf(c).let { if (it >= 0) TO[it] else c }) }
    }
}
