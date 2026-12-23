package com.meteomontana.android.domain.util

import com.meteomontana.android.domain.model.Block
import com.meteomontana.android.domain.model.BlockLine

/**
 * Filtro de una escuela por grado, modalidad y vídeo de beta. Lo comparten el mapa y la guía, para que elegir «7a» en
 * uno valga en el otro. Lógica PURA: la usan Android e iOS.
 */
data class StoneFilter(
    /** Grados elegidos, en mayúsculas. Vacío = todos. */
    val grades: Set<String> = emptySet(),
    /** "BOULDER", "ROUTE" o null (las dos). */
    val discipline: String? = null,
    /** Vías con beta; null = no se filtra por beta. */
    val betaLineIds: Set<String>? = null
) {
    val isActive: Boolean get() = picksLines || discipline != null

    /** ¿Descarta vías sueltas, y no solo piedras enteras? */
    val picksLines: Boolean get() = grades.isNotEmpty() || betaLineIds != null

    fun matches(block: Block, line: BlockLine): Boolean =
        ofDiscipline(block) && gradeMatches(line.grade, grades) && (betaLineIds == null || line.id in betaLineIds)

    /** ¿Se ve en el mapa? Los parkings siempre; un sector sin piedras también (no hay nada con qué compararlo). */
    fun shows(block: Block): Boolean = when (block.type.uppercase()) {
        "BLOCK" -> ofDiscipline(block) && (!picksLines || block.lines.any { matches(block, it) })
        "ZONE" -> discipline == null || block.sectorDisciplines.isNullOrEmpty() ||
            block.sectorDisciplines.any { it.equals(discipline, ignoreCase = true) }
        else -> true
    }

    /** Las vías que pasan, en el orden de las piedras. */
    fun hits(blocks: List<Block>): List<Pair<Block, BlockLine>> =
        blocks.filter { it.isStone }.flatMap { b -> b.lines.filter { matches(b, it) }.map { b to it } }

    private fun ofDiscipline(block: Block) = discipline == null || block.discipline.equals(discipline, ignoreCase = true)

    companion object {
        const val BOULDER = "BOULDER"
        const val ROUTE = "ROUTE"

        /** Un grado doble («7a/7a+») vale por cualquiera de los dos. Sin grados elegidos, vale todo. */
        fun gradeMatches(grade: String?, chosen: Set<String>): Boolean =
            chosen.isEmpty() || GradeRange.parts(grade).any { it in chosen }

        /** Cuántas vías hay de cada grado; una doble cuenta en los dos. */
        fun gradeCounts(blocks: List<Block>, discipline: String? = null): Map<String, Int> =
            StoneFilter(discipline = discipline).hits(blocks).flatMap { (_, l) -> GradeRange.parts(l.grade) }.groupingBy { it }.eachCount()

        private val EASY = listOf("3", "4", "5", "5+")
        private val LETTERS = listOf("A", "A+", "B", "B+", "C", "C+")

        /** La escala en filas, como se enseña para elegir: lo fácil junto y una fila por número. El 9, solo si hay. */
        fun gradeRows(present: Set<String>): List<List<String>> {
            val easy = (EASY + present.filter { (gradeScore(it) ?: Int.MAX_VALUE) < SIX }).distinct().sortedBy { gradeScore(it) }
            val top = if (present.any { (gradeScore(it) ?: 0) >= NINE }) 9 else 8
            return listOf(easy) + (6..top).map { n -> LETTERS.map { "$n$it" } }
        }

        private const val SIX = 600
        private const val NINE = 900
    }
}

/** Una piedra o un muro (no un parking ni un sector). */
val Block.isStone: Boolean get() = type.equals("BLOCK", ignoreCase = true)
