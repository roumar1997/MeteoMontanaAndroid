package com.meteomontana.android.domain.util

/**
 * Grados DOBLES ("7a/7a+"): una vía cuya dificultad no está clara se puede
 * apuntar como rango entre dos grados consecutivos, tal y como se hace en las
 * guías de papel (Álvaro, 2026-08-24).
 *
 * El grado sigue siendo un String libre en `BlockLine` — no hay cambio de datos
 * ni migración. El COLOR sale del grado base, el primero del rango ([base]); lo que
 * cuenta u ordena (gráficas, máximos, filtros por grado) usa SIEMPRE el alto ([high]),
 * en roca y en rocódromo. Puro Kotlin: Android e iOS comparten exactamente estas reglas.
 */
object GradeRange {

    /** La escala que se ofrece al apuntar una vía, de fácil a difícil. «PROY» no está: no es un grado, así que no hace pareja. */
    private val SCALE = listOf(
        "3", "4", "5", "5+", "6A", "6A+", "6B", "6B+", "6C", "6C+", "7A", "7A+", "7B", "7B+", "7C", "7C+",
        "8A", "8A+", "8B", "8B+", "8C", "8C+", "9A"
    )

    /** Separador del rango. Un rango tiene siempre exactamente dos grados. */
    const val SEP = "/"

    /**
     * Grado con el que se colorea una vía: el primero del rango.
     * "7a/7a+" → "7A"; "6b" → "6B"; null/vacío → null.
     */
    fun base(grade: String?): String? =
        grade?.split(SEP)?.firstOrNull()?.trim()?.uppercase()?.takeIf { it.isNotEmpty() }

    /** Grado con el que CUENTA una vía: el alto del rango. "7a/7a+" → "7A+"; "6b" → "6B"; null/vacío → null. */
    fun high(grade: String?): String? = parts(grade).lastOrNull()

    /** Los grados que componen la selección actual (1 o 2, en orden). */
    fun parts(grade: String?): List<String> =
        (grade ?: "").split(SEP).map { it.trim().uppercase() }.filter { it.isNotEmpty() }

    /** ¿Está [candidate] seleccionado dentro de [current] (grado suelto o rango)? */
    fun contains(current: String?, candidate: String): Boolean =
        candidate.trim().uppercase() in parts(current)

    /**
     * Regla de toque en la rejilla de grados:
     *  - nada seleccionado → queda ese grado suelto.
     *  - uno seleccionado y tocas el de AL LADO en la escala → los dos, de fácil a
     *    difícil ("7a/7a+", nunca "7a+/7a").
     *  - uno seleccionado y tocas otro que NO es vecino → se cambia por ese: una vía no
     *    puede estar «entre 6a+ y 8b».
     *  - tocas uno YA seleccionado → se quita (si era rango, queda el otro solo).
     *  - rango completo y tocas un TERCERO → se empieza de nuevo con ese.
     */
    fun toggle(current: String?, tapped: String): String? {
        val t = tapped.trim().uppercase()
        if (t.isEmpty()) return current
        val p = parts(current)
        return when {
            t in p -> (p - t).firstOrNull()
            p.isEmpty() -> t
            p.size == 1 && areNeighbours(p[0], t) -> listOf(p[0], t).sortedBy { SCALE.indexOf(it) }.joinToString(SEP)
            else -> t
        }
    }

    /** ¿Van seguidos en la escala (6A+ y 6B)? */
    fun areNeighbours(a: String, b: String): Boolean {
        val i = SCALE.indexOf(a.trim().uppercase())
        val j = SCALE.indexOf(b.trim().uppercase())
        return i >= 0 && j >= 0 && (i - j == 1 || j - i == 1)
    }
}
