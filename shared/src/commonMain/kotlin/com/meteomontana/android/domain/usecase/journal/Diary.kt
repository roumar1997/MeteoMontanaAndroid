package com.meteomontana.android.domain.usecase.journal

import com.meteomontana.android.domain.model.JournalSession
import com.meteomontana.android.domain.model.JournalStats
import com.meteomontana.android.domain.model.SchoolStats
import com.meteomontana.android.domain.usecase.schools.SchoolLinesExplorer

/** Lo que se ha elegido para mirar el diario. Vacío = todo. */
data class DiaryFilter(val query: String = "", val grades: Set<String> = emptySet(), val onsight: Boolean = false, val flash: Boolean = false) {
    /** Con algo puesto se enseñan las líneas que casan en vez de los sectores. */
    val active: Boolean get() = query.isNotBlank() || grades.isNotEmpty() || onsight || flash
}

/** Un mes («2026-11») con lo hecho en él, lo más reciente primero. */
data class DiaryMonth(val month: String, val entries: List<JournalSession>)

/** Un sector de una escuela del diario: cuánto se ha hecho, su máximo y la foto de lo más duro. */
data class DiarySector(val name: String, val count: Int, val maxGrade: String?, val photoUrl: String?, val linePath: String?)

/** Lo de una escuela, junto. */
data class DiarySchool(val id: String?, val name: String, val entries: List<JournalSession>)

/**
 * Cómo se enseña el diario: qué se cuenta, qué se esconde y cómo se agrupa. Cálculo puro, igual en iOS y Android.
 * El grado que vale es el que la línea tiene HOY en el catálogo ([gradeOf]); el apuntado solo si ya no está.
 */
object Diary {
    const val PROJECT = "PROJECT"
    private const val ROUTE = "ROUTE"
    private const val MONTH = 7

    /**
     * El diario sin lo que se ha borrado sin conexión ([pendingDeletes], las claves de la cola) y con cada línea una sola vez,
     * la más reciente. Dos líneas que se llaman igual son distintas si se sabe cuál es cada una.
     */
    fun clean(entries: List<JournalSession>, pendingDeletes: Set<String> = emptySet()): List<JournalSession> = kept(entries, pendingDeletes)
        .sortedWith(compareByDescending<JournalSession> { it.date }.thenByDescending { it.createdAt })
        .distinctBy { e -> e.status to (e.lineId?.takeIf(String::isNotBlank) ?: "${nameKey(e)}|${e.sector.orEmpty().trim().lowercase()}") }

    /** Todo lo apuntado menos lo borrado sin conexión, repeticiones incluidas: lo que vale para contar días y logros. */
    fun kept(entries: List<JournalSession>, pendingDeletes: Set<String>): List<JournalSession> =
        entries.filter { e -> lineKey(e) !in pendingDeletes && nameKey(e) !in pendingDeletes }

    /** Los números del perfil salen de lo mismo que se lista: si el diario enseña 123, el perfil dice 123. */
    fun stats(entries: List<JournalSession>, info: Map<String, ViaCatalogInfo>): JournalStats {
        val (routes, boulders) = done(entries).partition(::isRoute)
        val (routeProjects, boulderProjects) = projects(entries).partition(::isRoute)
        fun hardest(list: List<JournalSession>) = list.mapNotNull { gradeOf(it, info) }.maxByOrNull(JournalStatsCalculator::gradeRank)
        val schools = bySchool(done(entries)).map { SchoolStats(it.name, it.entries.size, hardest(it.entries)) }
        return JournalStats(
            blockCount = boulders.size + routes.size, boulderCount = boulders.size, routeCount = routes.size, schoolCount = schools.size,
            maxGrade = hardest(boulders + routes), maxBoulderGrade = hardest(boulders), maxRouteGrade = hardest(routes), bySchool = schools,
            projectCount = boulderProjects.size + routeProjects.size, projectBoulderCount = boulderProjects.size, projectRouteCount = routeProjects.size
        )
    }

    fun done(entries: List<JournalSession>): List<JournalSession> = entries.filter { it.status != PROJECT }

    fun projects(entries: List<JournalSession>): List<JournalSession> = entries.filter { it.status == PROJECT }

    /** Las entradas antiguas no dicen qué son: cuentan como bloque. */
    fun isRoute(e: JournalSession): Boolean = e.discipline.equals(ROUTE, ignoreCase = true)

    fun gradeOf(e: JournalSession, info: Map<String, ViaCatalogInfo>): String? = info[e.id]?.grade ?: e.grade

    fun sectorOf(e: JournalSession, info: Map<String, ViaCatalogInfo>): String? = (info[e.id]?.sector ?: e.sector)?.takeIf { it.isNotBlank() }

    /** Los grados que hay y cuántas líneas tiene cada uno, de más duro a más fácil. Un grado doble cuenta en sus dos mitades. */
    fun grades(entries: List<JournalSession>, info: Map<String, ViaCatalogInfo>): List<Pair<String, Int>> = entries
        .flatMap { gradeParts(gradeOf(it, info)) }.groupingBy { it }.eachCount().toList()
        .sortedByDescending { JournalStatsCalculator.gradeRank(it.first) }

    fun filter(entries: List<JournalSession>, info: Map<String, ViaCatalogInfo>, f: DiaryFilter): List<JournalSession> {
        val query = SchoolLinesExplorer.fold(f.query)
        return entries.filter { e ->
            (f.grades.isEmpty() || gradeParts(gradeOf(e, info)).any { it in f.grades }) &&
                ((!f.onsight && !f.flash) || (f.onsight && e.aVista) || (f.flash && e.alFlash)) &&
                (query.isEmpty() || query in SchoolLinesExplorer.fold(searchable(e, info)))
        }
    }

    fun months(entries: List<JournalSession>): List<DiaryMonth> =
        entries.groupBy { it.date.take(MONTH) }.toList().sortedByDescending { it.first }.map { (month, list) -> DiaryMonth(month, list) }

    /** Por escuela, primero la que más tiene. */
    fun bySchool(entries: List<JournalSession>): List<DiarySchool> = entries
        .groupBy { it.schoolId ?: it.schoolName.orEmpty() }.values
        .map { list -> DiarySchool(list.first().schoolId, list.first().schoolName.orEmpty(), list) }
        .sortedWith(compareByDescending<DiarySchool> { it.entries.size }.thenBy { it.name })

    fun inSchool(entries: List<JournalSession>, name: String): List<JournalSession> = entries.filter { it.schoolName.equals(name, ignoreCase = true) }

    fun inSector(entries: List<JournalSession>, info: Map<String, ViaCatalogInfo>, name: String): List<JournalSession> =
        entries.filter { sectorOf(it, info).equals(name, ignoreCase = true) }

    /** Los sectores de lo que se le pasa, primero el que más tiene. Lo que no tiene sector no sale: ver [withoutSector]. */
    fun sectors(entries: List<JournalSession>, info: Map<String, ViaCatalogInfo>): List<DiarySector> = entries
        .mapNotNull { e -> sectorOf(e, info)?.let { it to e } }.groupBy({ it.first.lowercase() }, { it }).values
        .map { list ->
            val hardest = list.map { it.second }.sortedByDescending { JournalStatsCalculator.gradeRank(gradeOf(it, info).orEmpty()) }
            val cover = hardest.firstNotNullOfOrNull { e -> info[e.id]?.takeIf { !it.photoUrl.isNullOrBlank() } }
            DiarySector(list.first().first, list.size, hardest.firstNotNullOfOrNull { gradeOf(it, info) }, cover?.photoUrl, cover?.linePath)
        }.sortedWith(compareByDescending<DiarySector> { it.count }.thenBy { it.name })

    fun withoutSector(entries: List<JournalSession>, info: Map<String, ViaCatalogInfo>): List<JournalSession> = entries.filter { sectorOf(it, info) == null }

    private fun searchable(e: JournalSession, info: Map<String, ViaCatalogInfo>): String =
        listOf(e.blockName, e.schoolName.orEmpty(), sectorOf(e, info).orEmpty(), info[e.id]?.boulderNumber.orEmpty()).joinToString(" ")

    private fun gradeParts(grade: String?): List<String> = grade.orEmpty().lowercase().split('/').map { it.trim() }.filter { it.isNotEmpty() }

    private fun lineKey(e: JournalSession): String? = e.lineId?.takeIf { it.isNotBlank() }?.let { "${e.schoolId.orEmpty()}|#$it" }

    private fun nameKey(e: JournalSession): String = "${e.schoolId.orEmpty()}|${e.blockName.trim().lowercase()}"
}
