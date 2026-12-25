package com.meteomontana.android.domain.util

/** Dónde ha dejado alguien la burbuja del asistente: pegada a un lado y a qué altura (0 = arriba del todo, 1 = abajo). */
data class BubbleSpot(val right: Boolean, val height: Double)

/** Por dónde puede moverse: una caja de [width] × [height] con [top] y [bottom] tapados (la hora, la cápsula de pestañas). */
data class BubbleArea(val width: Double, val height: Double, val top: Double, val bottom: Double)

data class BubblePoint(val x: Double, val y: Double)

/**
 * Sitio de la burbuja del asistente. Mientras nadie la mueve va abajo a la derecha y se aparta de lo que haya encima de la
 * cápsula; movida a mano se queda donde se dejó, pegada al lado más cercano y sin salirse ni tapar las pestañas.
 */
object BubbleDock {
    const val SIZE = 48.0
    private const val SIDE = 14.0
    private const val GAP = 8.0
    /** Soltarla así de cerca de su esquina la devuelve a su sitio de siempre. */
    private const val HOME_REACH = 40.0

    /** Esquina superior izquierda de la burbuja. [lift] solo cuenta en su sitio de siempre. */
    fun place(spot: BubbleSpot?, area: BubbleArea, lift: Double): BubblePoint {
        if (spot == null) return BubblePoint(side(area, true), (lowest(area) - lift).coerceIn(highest(area), lowest(area)))
        val top = highest(area)
        return BubblePoint(side(area, spot.right), top + (lowest(area) - top) * spot.height.coerceIn(0.0, 1.0))
    }

    /** Mientras se arrastra: sigue al dedo sin salirse de su caja. */
    fun drag(x: Double, y: Double, area: BubbleArea): BubblePoint = BubblePoint(
        x.coerceIn(side(area, false), side(area, true)), y.coerceIn(highest(area), lowest(area))
    )

    /** Al soltarla en ([x], [y]): el lado más cercano. null = ha vuelto a su esquina. */
    fun drop(x: Double, y: Double, area: BubbleArea, lift: Double): BubbleSpot? {
        val at = drag(x, y, area)
        val right = at.x + SIZE / 2 >= area.width / 2
        val home = place(null, area, lift)
        if (right && at.y in home.y - HOME_REACH..home.y + HOME_REACH) return null
        val room = lowest(area) - highest(area)
        return BubbleSpot(right, if (room <= 0) 1.0 else (at.y - highest(area)) / room)
    }

    fun encode(spot: BubbleSpot?): String = spot?.let { "${if (it.right) "R" else "L"}${it.height}" }.orEmpty()

    fun decode(text: String?): BubbleSpot? {
        val side = text?.firstOrNull()?.takeIf { it == 'R' || it == 'L' } ?: return null
        val height = text.drop(1).toDoubleOrNull()?.takeIf { it in 0.0..1.0 } ?: return null
        return BubbleSpot(side == 'R', height)
    }

    private fun side(area: BubbleArea, right: Boolean) = if (right) (area.width - SIDE - SIZE).coerceAtLeast(SIDE) else SIDE
    private fun highest(area: BubbleArea) = area.top + GAP
    private fun lowest(area: BubbleArea) = (area.height - area.bottom - GAP - SIZE).coerceAtLeast(highest(area))
}
