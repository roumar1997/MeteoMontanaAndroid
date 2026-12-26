package com.meteomontana.android.data.repository

import com.meteomontana.android.domain.model.gym.GymDay
import com.meteomontana.android.domain.model.gym.GymSession

/** Une el historial recién bajado con lo del móvil. Cálculo puro. */
internal object GymHistoryMerge {

    /** @property rescued días que solo estaban en el móvil y que hay que subir (ver [merge]). */
    class Result(val sessions: List<GymSession>, val rescued: Set<GymDay>)

    /**
     * Manda el servidor: lo que ya no está allí se ha borrado en otro móvil. Del móvil solo queda lo que falta por subir
     * ([pending]) y lo que se ha tocado mientras se bajaba ([before] es lo que había al empezar).
     *
     * [firstTime]: las versiones anteriores nunca llegaban a bajar el historial ni decían siempre qué quedaba por subir. Esa vez, lo
     * que el servidor no conoce se conserva y se sube, para no perderlo.
     */
    fun merge(remote: List<GymSession>, now: List<GymSession>, before: List<GymSession>, pending: Map<GymDay, PendingChange>, firstTime: Boolean): Result {
        val server = remote.associateBy { it.day }
        val local = now.associateBy { it.day }
        val old = before.associateBy { it.day }
        val rescued = mutableSetOf<GymDay>()
        val sessions = (server.keys + local.keys).mapNotNull { day ->
            val r = server[day]
            val l = local[day]
            when {
                pending[day] is PendingChange.Delete -> null
                pending[day] == PendingChange.Upsert && l != null -> if (r == null) l else r.with(l)
                l != old[day] -> l
                l == null -> r
                firstTime && r == null && l.id == 0L -> l.also { rescued += day }
                firstTime && r != null && r.ascents.isEmpty() && l.ascents.isNotEmpty() -> r.with(l).also { rescued += day }
                else -> r
            }
        }
        return Result(sessions, rescued)
    }

    /** La del servidor con lo apuntado en el móvil. Un «He entrenado aquí» sin nada apuntado no borra lo que ya hubiera. */
    private fun GymSession.with(local: GymSession): GymSession =
        if (local.ascents.isEmpty() && local.id == 0L) this else copy(ascents = local.ascents, boardProblems = local.boardProblems)
}
