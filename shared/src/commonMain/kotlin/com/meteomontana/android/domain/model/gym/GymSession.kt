package com.meteomontana.android.domain.model.gym

import kotlinx.datetime.LocalDate

/** Como se apunto el entreno: a mano («He entrenado aqui hoy») o al marcar «Aqui» y aceptar la propuesta. */
enum class GymSessionSource {
    MANUAL, PRESENCE;

    companion object {
        fun parse(raw: String?): GymSessionSource = entries.firstOrNull { it.name == raw } ?: MANUAL
    }
}

/** Un dia entrenado en un rocodromo. Como mucho una por rocodromo y dia (marcar dos veces no duplica). */
data class GymSession(
    val gymId: Long,
    val date: LocalDate,
    val source: GymSessionSource = GymSessionSource.MANUAL,
    /** Id del servidor; 0 mientras la sesion solo existe en el movil. */
    val id: Long = 0,
    /** Lo hecho ese dia por color o grado (vacio si no se apunto nada). */
    val ascents: List<GymAscent> = emptyList(),
    /** Bloques de board con nombre (opcional; los recuentos de [ascents] mandan). */
    val boardProblems: List<BoardProblem> = emptyList()
) {
    /** Lo HECHO ese día: los proyectos van en [ascents], pero no suman. */
    val totalAscents: Int get() = GymBreakdown.climbedCount(ascents)
    val day: GymDay get() = GymDay(gymId, date)

    /** false = «Solo board»: boards sin rocodromo (tablero de casa); cuenta en Boards y totales, pero no en ningun rocodromo ni en las rachas. */
    val hasGym: Boolean get() = gymId != NO_GYM

    companion object {
        /** gymId de las sesiones «Solo board» (el servidor las guarda aparte: PUT me/board-sessions/{fecha}). */
        const val NO_GYM = 0L
    }
}

/** Un día en un rocódromo (gymId 0 = «Solo board»): lo que distingue un entreno de otro. */
data class GymDay(val gymId: Long, val date: LocalDate)

/** Qué ha llegado del servidor: el historial de rocódromos y el de «Solo board» se piden aparte y puede fallar uno solo. */
data class GymPull(val gyms: Boolean, val boards: Boolean) {
    fun of(gymId: Long): Boolean = if (gymId == GymSession.NO_GYM) boards else gyms
}

/**
 * Resumen de entrenos para la tarjeta «Rocodromo» del perfil. [streakWeeks] cuenta semanas seguidas (lunes a
 * domingo) con al menos un entreno; la semana en curso no corta la racha si todavia no has entrenado en ella.
 */
data class GymStats(
    val week: Int = 0,
    val month: Int = 0,
    val year: Int = 0,
    val topGymId: Long? = null,
    val topGymVisits: Int = 0,
    val streakWeeks: Int = 0
) {
    val isEmpty: Boolean get() = year == 0 && streakWeeks == 0
}

/** Calculo puro de las estadisticas (igual en iOS y Android). Las fechas son las del movil. */
object GymStatsCalculator {

    fun compute(sessions: List<GymSession>, today: LocalDate): GymStats {
        val withGym = sessions.filter { it.hasGym }
        if (withGym.isEmpty()) return GymStats()
        val unique = withGym.distinctBy { it.gymId to it.date }
        val thisWeek = weekIndex(today)
        val ofYear = unique.filter { it.date.year == today.year }
        val top = ofYear.groupBy { it.gymId }
            .map { (id, list) -> Triple(id, list.size, list.maxOf { it.date }) }
            .maxWithOrNull(compareBy<Triple<Long, Int, LocalDate>> { it.second }.thenBy { it.third }.thenByDescending { it.first })
        return GymStats(
            week = unique.count { weekIndex(it.date) == thisWeek },
            month = unique.count { it.date.year == today.year && it.date.monthNumber == today.monthNumber },
            year = ofYear.size,
            topGymId = top?.first,
            topGymVisits = top?.second ?: 0,
            streakWeeks = streakWeeks(unique, thisWeek)
        )
    }

    private fun streakWeeks(sessions: List<GymSession>, thisWeek: Int): Int {
        val weeks = sessions.map { weekIndex(it.date) }.toSet()
        var week = if (thisWeek in weeks) thisWeek else thisWeek - 1
        var streak = 0
        while (week in weeks) { streak++; week-- }
        return streak
    }

    /** Numero de semana (lunes primero) contado desde 1970: 1970-01-05 abre la semana 1. */
    internal fun weekIndex(date: LocalDate): Int = (date.toEpochDays() + 3).floorDiv(7)
}
