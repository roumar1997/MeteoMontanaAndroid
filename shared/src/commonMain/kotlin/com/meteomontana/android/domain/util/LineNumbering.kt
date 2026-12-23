package com.meteomontana.android.domain.util

import com.meteomontana.android.domain.model.Block

/**
 * Qué número lleva cada línea de una piedra: siguen de una foto a otra. En un muro numerado de derecha a izquierda (RTL)
 * se cuenta al revés. Un solo sitio para el editor, la ficha y la guía, en las dos apps.
 */
object LineNumbering {
    /** [counts] = cuántas líneas tiene cada foto; [index] = posición dentro de la foto [face]. */
    fun number(counts: List<Int>, face: Int, index: Int, descending: Boolean): Int {
        val position = counts.take(face).sum() + index
        return if (descending) counts.sum() - position else position + 1
    }

    /** Cuánto cambia el número de una línea a la siguiente. */
    fun step(descending: Boolean): Int = if (descending) -1 else 1

    fun descends(geometry: String, direction: String): Boolean = geometry.equals("LINE", true) && direction.equals("RTL", true)

    fun descends(block: Block): Boolean = descends(block.geometry, block.direction)
}
