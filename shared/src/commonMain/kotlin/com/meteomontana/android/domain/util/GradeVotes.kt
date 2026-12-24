package com.meteomontana.android.domain.util

import kotlin.math.abs

/** Votar un grado: los que hay, en orden, y qué voto queda al ir tocándolos. Se puede dudar entre dos seguidos («6b/6b+»). */
object GradeVotes {
    val SUFFIXES = listOf("a", "a+", "b", "b+", "c", "c+")

    /** 4a, 4a+… 8c+. */
    val ALL = listOf("4", "5", "6", "7", "8").flatMap { n -> SUFFIXES.map { n + it } }

    /** Los grados sueltos, en minúsculas («6B+/6C» → 6b+, 6c). */
    fun parts(grade: String?): List<String> = grade.orEmpty().lowercase().split('/').map { it.trim() }.filter { it.isNotEmpty() }

    /** Tocar el elegido de un par deja el otro; tocar el de al lado hace el par (de menor a mayor); si no, es el nuevo voto. */
    fun next(tapped: String, current: String?): String {
        val parts = parts(current)
        val at = ALL.indexOf(tapped)
        if (at < 0) return tapped
        if (tapped in parts) return parts.firstOrNull { it != tapped } ?: tapped
        val only = parts.singleOrNull() ?: return tapped
        val other = ALL.indexOf(only)
        if (other < 0 || abs(other - at) != 1) return tapped
        return if (other < at) "$only/$tapped" else "$tapped/$only"
    }

    /** Como [next], pero tocar el único elegido lo quita: al apuntar un ascenso, votar es opcional. */
    fun nextOptional(tapped: String, current: String?): String? = if (parts(current) == listOf(tapped)) null else next(tapped, current)

    /** El grado de la línea y sus dos vecinos; vacío si no tiene uno conocido (sin grado o doble). */
    fun near(grade: String?): List<String> {
        val i = ALL.indexOf(grade?.trim()?.lowercase())
        return if (i < 0) emptyList() else (i - 1..i + 1).mapNotNull { ALL.getOrNull(it) }
    }
}
