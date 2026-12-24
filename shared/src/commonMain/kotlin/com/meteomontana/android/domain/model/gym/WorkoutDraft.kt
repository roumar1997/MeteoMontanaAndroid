package com.meteomontana.android.domain.model.gym

/**
 * Un entreno a medio apuntar que se cambia de día o de rocódromo: lo que se acaba de escribir se lleva al sitio nuevo y se
 * suma a lo que ya hubiera allí, sin arrastrar lo que ya estaba guardado en el sitio de antes. Igual en iOS y Android.
 */
object WorkoutDraft {

    /**
     * [loaded] = lo guardado que se enseñó al abrir; [current] = eso más lo escrito; [target] = lo guardado en el sitio nuevo.
     * [keepBlocks] false = no se llevan los bloques (los colores de una sala no valen en otra).
     */
    fun carry(current: BoardLog, loaded: BoardLog, target: BoardLog, keepBlocks: Boolean): BoardLog {
        val typed = current.ascents.mapNotNull { a ->
            val extra = a.count - GymTraining.countOf(loaded.ascents, a.key)
            if (extra <= 0 || (!keepBlocks && GymAscentKeys.parse(a.key) is AscentKey.Block)) null else a.copy(count = extra)
        }
        val ascents = typed.fold(target.ascents) { log, a ->
            GymTraining.adjust(log, a.key, a.count).map { if (it.key == a.key) it.copy(attempts = Attempts.best(listOf(it.attempts, a.attempts))) else it }
        }
        val left = loaded.problems.toMutableList()
        return BoardLog(ascents, target.problems + current.problems.filter { !left.remove(it) })
    }
}
