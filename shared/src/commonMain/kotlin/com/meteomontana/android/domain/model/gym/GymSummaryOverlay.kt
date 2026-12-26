package com.meteomontana.android.domain.model.gym

import kotlinx.datetime.LocalDate

/**
 * El resumen guardado del servidor con lo que se ha cambiado sin conexión en este móvil. Hace falta mientras aquí no esté el
 * historial entero: entonces no se puede calcular de nuevo, solo quitar lo que había esos días y poner lo que hay. Cálculo puro.
 */
object GymSummaryOverlay {

    /** [days]: cada día tocado y cómo queda (null = borrado). */
    fun apply(base: GymSummary, days: Map<GymDay, GymSession?>, today: LocalDate, name: (Long) -> String? = { null }): GymSummary =
        days.entries.fold(base) { summary, (day, now) ->
            val gone = known(summary, day)?.let { GymBreakdown.summarize(listOf(it), today) } ?: GymSummary()
            val new = now?.let { GymBreakdown.summarize(listOf(it), today, name) } ?: GymSummary()
            swap(summary, day, gone, new)
        }

    /** Lo que el resumen dice de ese día. */
    private fun known(s: GymSummary, day: GymDay): GymSession? {
        val date = day.date.toString()
        val names = s.boardProblems.filter { it.on(day) }.map { it.problem }
        if (day.gymId == GymSession.NO_GYM) {
            val rows = s.boardAscents.filter { it.on(day) }.map { GymAscent(it.key, it.count, it.attempts) }
            return if (rows.isEmpty()) null else GymSession(day.gymId, day.date, ascents = rows, boardProblems = names)
        }
        val kept = s.byGym.firstOrNull { it.gymId == day.gymId }?.days?.firstOrNull { it.date == date } ?: return null
        return GymSession(day.gymId, day.date, ascents = kept.items, boardProblems = kept.boardProblems.ifEmpty { names })
    }

    private fun swap(s: GymSummary, day: GymDay, gone: GymSummary, new: GymSummary): GymSummary {
        val items = swapItems(s.items, gone.items, new.items)
        val gym = swapGym(s.byGym.firstOrNull { it.gymId == day.gymId }, day, gone.byGym.firstOrNull(), new.byGym.firstOrNull())
        val byGym = s.byGym.filterNot { it.gymId == day.gymId } + listOfNotNull(gym)
        return s.copy(
            sessions = s.sessions - gone.sessions + new.sessions,
            gyms = s.gyms + byGym.size - s.byGym.size,
            ascents = s.ascents - gone.ascents + new.ascents,
            maxGrade = maxOf(items) ?: new.maxGrade,
            byGym = byGym.sortedWith(compareByDescending<GymSummaryGym> { it.ascents }.thenByDescending { it.sessions }),
            items = items,
            byMonth = swapMonths(s.byMonth, gone.byMonth, new.byMonth),
            boardProblems = (s.boardProblems.filterNot { it.on(day) } + new.boardProblems).sortedByDescending { it.date },
            boardAscents = (s.boardAscents.filterNot { it.on(day) } + new.boardAscents).sortedByDescending { it.date }
        )
    }

    private fun swapGym(base: GymSummaryGym?, day: GymDay, gone: GymSummaryGym?, new: GymSummaryGym?): GymSummaryGym? {
        if (base == null) return new
        val sessions = base.sessions - (gone?.sessions ?: 0) + (new?.sessions ?: 0)
        if (sessions <= 0) return null
        val items = swapItems(base.items, gone?.items.orEmpty(), new?.items.orEmpty())
        return base.copy(
            name = base.name ?: new?.name, sessions = sessions, ascents = base.ascents - (gone?.ascents ?: 0) + (new?.ascents ?: 0),
            maxGrade = maxOf(items) ?: new?.maxGrade, items = items,
            days = (base.days.filterNot { it.date == day.date.toString() } + new?.days.orEmpty()).sortedByDescending { it.date }
        )
    }

    private fun swapItems(base: List<GymAscent>, gone: List<GymAscent>, new: List<GymAscent>): List<GymAscent> {
        val counts = LinkedHashMap<String, Int>()
        base.forEach { counts[it.key] = (counts[it.key] ?: 0) + it.count }
        gone.forEach { counts[it.key] = (counts[it.key] ?: 0) - it.count }
        new.forEach { counts[it.key] = (counts[it.key] ?: 0) + it.count }
        return counts.filterValues { it > 0 }.map { (key, n) -> GymAscent(key, n) }.sortedByDescending { it.count }
    }

    private fun swapMonths(base: List<GymSummaryMonth>, gone: List<GymSummaryMonth>, new: List<GymSummaryMonth>): List<GymSummaryMonth> {
        val counts = base.associate { it.month to it.ascents }.toMutableMap()
        gone.forEach { counts[it.month] = ((counts[it.month] ?: 0) - it.ascents).coerceAtLeast(0) }
        new.forEach { counts[it.month] = (counts[it.month] ?: 0) + it.ascents }
        return counts.map { (month, n) -> GymSummaryMonth(month, n) }.sortedBy { it.month }.takeLast(MONTHS)
    }

    private fun maxOf(items: List<GymAscent>): String? =
        items.fold<GymAscent, String?>(null) { max, a -> GymAscentKeys.harder(max, GymAscentKeys.maxGradeOfKey(a.key)) }

    private fun NamedBoardProblem.on(day: GymDay) = gymId == day.gymId && date == day.date.toString()
    private fun BoardAscentRow.on(day: GymDay) = gymId == day.gymId && date == day.date.toString()

    private const val MONTHS = 12
}
