package com.meteomontana.android.domain.usecase.journal

import com.meteomontana.android.domain.model.JournalSession
import com.meteomontana.android.domain.model.JournalStats
import com.meteomontana.android.domain.model.ScoredSchools
import com.meteomontana.android.domain.repository.AchievementRarity
import com.meteomontana.android.domain.util.ClimbedSchool
import com.meteomontana.android.domain.util.SchoolBubbles
import com.meteomontana.android.domain.util.SchoolSpot

/**
 * El diario en roca de una persona con todo lo que hace falta para pintar su perfil. Va llegando a trozos (lo apuntado, las
 * escuelas, el catálogo) y cada uno rehace solo lo suyo. Igual en iOS y Android.
 */
data class ProfileJournalState(
    val loading: Boolean = true,
    /** No se pudo traer y no hay nada que enseñar. */
    val failed: Boolean = false,
    /** Cada línea una vez, lo más reciente primero. */
    val entries: List<JournalSession> = emptyList(),
    /** Con las repeticiones, para los logros y los días. */
    val logged: List<JournalSession> = emptyList(),
    /** Foto, piedra, sector y grado de ahora de cada apunte. */
    val info: Map<String, ViaCatalogInfo> = emptyMap(),
    val places: ScoredSchools = ScoredSchools(),
    val climbed: List<ClimbedSchool> = emptyList(),
    val achievements: List<Achievement> = emptyList(),
    /** Cuánta gente tiene cada logro; null = aún no se sabe. */
    val rarity: AchievementRarity? = null
) {
    /** Lo hecho, lo más reciente primero. */
    val done: List<JournalSession> = Diary.done(entries)
    val projects: List<JournalSession> = Diary.projects(entries)
    /** null mientras no se sepa. */
    val stats: JournalStats? = if (loading || failed) null else Diary.stats(entries, info)

    /** Para las estadísticas: con las repeticiones y con el grado de hoy. Los logros y el objetivo siguen con el que se apuntó. */
    val rock: RockLog = RockLog(logged.map { e -> gradeOf(e).let { if (it == e.grade) e else e.copy(grade = it) } })

    /** El grado que tiene hoy la vía; si ya no está en el catálogo, el que se apuntó. */
    fun gradeOf(e: JournalSession): String? = Diary.gradeOf(e, info)

    /** Ha llegado lo apuntado ([kept]: ya sin lo que se borró sin conexión). */
    fun received(kept: List<JournalSession>, today: String): ProfileJournalState =
        copy(loading = false, failed = false, entries = Diary.clean(kept), logged = kept).counted(today)

    /** No ha llegado: lo que ya se veía se queda. */
    fun missed(): ProfileJournalState = copy(loading = false, failed = entries.isEmpty())

    fun placed(places: ScoredSchools, today: String): ProfileJournalState = copy(places = places).counted(today)
    fun described(info: Map<String, ViaCatalogInfo>): ProfileJournalState = copy(info = info)
    fun rated(rarity: AchievementRarity): ProfileJournalState = copy(rarity = rarity)

    /**
     * La escuela de mis proyectos con mejor nota hoy y cuál es (null si no se sabe la de ninguna). null = no hay proyectos
     * con escuela conocida.
     */
    fun bestProjectSchool(): ProjectSchool? {
        val best = projects.filter { it.schoolId != null }.distinctBy { it.schoolId }.maxByOrNull { places.score(it.schoolId!!) ?: -1 } ?: return null
        return best.schoolName?.let { ProjectSchool(it, places.score(best.schoolId!!)) }
    }

    /** El proyecto que da la cara: el primero con foto. */
    fun projectCover(): JournalSession? = projects.firstOrNull { info[it.id]?.photoUrl != null } ?: projects.firstOrNull()

    private fun counted(today: String): ProfileJournalState = copy(
        climbed = SchoolBubbles.climbed(entries, places.schools.map { SchoolSpot(it.id, it.name, it.lat, it.lon) }),
        achievements = AchievementsCalculator.compute(logged, places.schools.associate { it.id to SchoolPlace(it.region, it.country) }, today)
    )

    companion object {
        val EMPTY = ProfileJournalState()
    }
}

data class ProjectSchool(val name: String, val score: Int?)
