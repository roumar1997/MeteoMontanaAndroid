package com.meteomontana.android.domain.util

/**
 * Los grados elegidos en un filtro: uno solo o desde uno hasta otro. Los dos a null = todos, también lo que no tiene grado.
 * Igual en Android e iOS; las pantallas solo pintan las pastillas (Álvaro, 2026-12-25: «elijo el primero y el último, o solo uno»).
 */
data class GradeSpan(val from: String? = null, val to: String? = null) {
    val active: Boolean get() = from != null || to != null

    /** «6A» o «6A–7B»; null = todos. */
    val label: String? get() = when {
        from == null || to == null -> null
        from == to -> from.uppercase()
        else -> "${from.uppercase()}–${to.uppercase()}"
    }

    fun has(grade: String, ladder: List<String>): Boolean {
        val i = ladder.indexOf(grade)
        return active && i >= 0 && i in ladder.indexOf(from)..ladder.indexOf(to)
    }

    /**
     * Tocar un grado: sin nada, solo ese; con uno, el tramo entre los dos; el que ya estaba, se quita. En un tramo, tocar una
     * punta deja solo la otra, y tocar cualquier otro empieza de nuevo con él.
     */
    fun tap(grade: String, ladder: List<String>): GradeSpan {
        val now = on(ladder)
        val at = ladder.indexOf(grade)
        return when {
            at < 0 -> now
            !now.active -> GradeSpan(grade, grade)
            now.from == now.to -> when {
                grade == now.from -> GradeSpan()
                at < ladder.indexOf(now.from) -> GradeSpan(grade, now.to)
                else -> GradeSpan(now.from, grade)
            }
            grade == now.from -> GradeSpan(now.to, now.to)
            grade == now.to -> GradeSpan(now.from, now.from)
            else -> GradeSpan(grade, grade)
        }
    }

    /** Con las dos puntas en la escala: antes se guardaba un lado abierto («hasta 7A»), y un grado que ya no existe no cuenta. */
    fun on(ladder: List<String>): GradeSpan {
        val a = from?.takeIf { it in ladder }
        val b = to?.takeIf { it in ladder }
        if (ladder.isEmpty() || (a == null && b == null)) return GradeSpan()
        val low = a ?: ladder.first()
        val high = b ?: ladder.last()
        return if (ladder.indexOf(low) <= ladder.indexOf(high)) GradeSpan(low, high) else GradeSpan(high, low)
    }

    companion object {
        /** Una fila por número; los fáciles (3, 4 y 5), juntos. */
        fun rows(ladder: List<String>): List<List<String>> =
            ladder.groupBy { (it.firstOrNull()?.digitToIntOrNull() ?: 0).coerceAtLeast(5) }.values.toList()
    }
}
