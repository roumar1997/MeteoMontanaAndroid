package com.meteomontana.android.domain.util

import com.meteomontana.android.domain.model.LineSearchHit

/** Los resultados de «Vías y bloques» de una escuela. */
data class ExploreGroup(val schoolId: String, val schoolName: String, val hits: List<LineSearchHit>)

/** Una fila de «Vías y bloques». La lista se aplana para que cada fila sea un elemento suelto: hay escuelas con cientos. */
sealed class LineRow {
    abstract val key: String

    /** Última fila de su tarjeta: redondea por abajo y deja hueco. */
    abstract val last: Boolean

    data class School(val group: ExploreGroup, val open: Boolean) : LineRow() {
        override val key get() = "school-${group.schoolId}"
        override val last get() = !open
    }

    data class Sector(val schoolId: String, val bucket: SectorBucket, val open: Boolean, override val last: Boolean) : LineRow() {
        override val key get() = "sector-$schoolId|${bucket.name.orEmpty()}"
    }

    data class Line(val hit: LineSearchHit, val inSector: Boolean, val first: Boolean, override val last: Boolean) : LineRow() {
        override val key get() = "line-${hit.schoolId}-${hit.blockId}-${hit.lineId}"
    }
}

/** Cómo se colocan los resultados en la lista. Compartido por Android e iOS. */
object LineRows {
    fun sectorKey(schoolId: String, sector: String?) = "$schoolId|${sector.orEmpty()}"

    /** Resultados por escuela, en el orden en que llegan; con [scores], la escuela de mejor nota primero. */
    fun bySchool(hits: List<LineSearchHit>, scores: Map<String, Int>?): List<ExploreGroup> {
        val groups = hits.groupBy { it.schoolId }.map { (id, list) -> ExploreGroup(id, list.first().schoolName, list) }
        return if (scores == null) groups else groups.sortedByDescending { scores[it.schoolId] ?: NO_SCORE }
    }

    /** Lista seguida, con el mismo criterio de orden que [bySchool]. */
    fun sorted(hits: List<LineSearchHit>, scores: Map<String, Int>?): List<LineSearchHit> =
        if (scores == null) hits else hits.sortedByDescending { scores[it.schoolId] ?: NO_SCORE }

    /**
     * Escuela > sector > líneas. Todo empieza plegado salvo que se esté buscando o solo quede una escuela. Si la escuela no
     * tiene sectores, sus líneas van directamente debajo.
     */
    fun grouped(groups: List<ExploreGroup>, openSchools: Set<String>, openSectors: Set<String>, searching: Boolean): List<LineRow> = buildList {
        groups.forEach { g ->
            val open = g.schoolId in openSchools || searching || groups.size == 1
            add(LineRow.School(g, open))
            if (!open) return@forEach
            val sectors = LineResults.sectors(g.hits)
            if (sectors.size == 1 && sectors[0].name == null) {
                addLines(g.hits, inSector = false, closes = true)
            } else sectors.forEachIndexed { i, s ->
                val sectorOpen = sectorKey(g.schoolId, s.name) in openSectors || searching
                val lastSector = i == sectors.lastIndex
                add(LineRow.Sector(g.schoolId, s, sectorOpen, last = lastSector && !sectorOpen))
                if (sectorOpen) addLines(s.hits, inSector = true, closes = lastSector)
            }
        }
    }

    fun flat(hits: List<LineSearchHit>): List<LineRow> = buildList { addLines(hits, inSector = false, closes = true, firstOpensCard = true) }

    private fun MutableList<LineRow>.addLines(hits: List<LineSearchHit>, inSector: Boolean, closes: Boolean, firstOpensCard: Boolean = false) {
        hits.forEachIndexed { i, h -> add(LineRow.Line(h, inSector, first = firstOpensCard && i == 0, last = closes && i == hits.lastIndex)) }
    }

    private const val NO_SCORE = -1
}
