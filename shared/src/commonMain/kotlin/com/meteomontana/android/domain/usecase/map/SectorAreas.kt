package com.meteomontana.android.domain.usecase.map

import com.meteomontana.android.domain.model.Block
import com.meteomontana.android.domain.util.SectorLabel
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tan

/**
 * Un sector visto de lejos: el contorno que rodea sus piedras y dónde va su nombre. [name] es null si no hay sitio para él;
 * [outline] está vacío si no tiene piedras a la vista. [count] = cuántas tiene.
 */
data class SectorArea(val id: String, val name: String?, val count: Int, val outline: List<GeoPoint>, val label: GeoPoint) {
    /** No hay nada que lo enseñe: se queda con su pin. */
    val needsPin: Boolean get() = name == null && outline.isEmpty()
}

/**
 * El mapa de una escuela de lejos (Álvaro, 2026-12-27): los sectores son zonas, como en una guía de papel, y las piedras van pequeñas y
 * sin número. De cerca, el mapa de siempre. Las medidas son en puntos de pantalla y las cuentas, iguales en iOS y Android.
 */
object SectorAreas {
    /** Desde aquí hacia dentro, cada piedra con su número y cada sector con su pin. */
    const val NEAR_ZOOM = 15.8

    /** Cada cuánto zoom hay que rehacerlas: el aire alrededor de las piedras es fijo en pantalla. */
    const val ZOOM_STEP = 0.25

    /** Alto del rótulo del nombre. */
    const val LABEL_HEIGHT = 22.0

    private const val AROUND = 15.0
    private const val TILE = 512.0
    private const val LETTER = 6.9
    private const val LABEL_SIDES = 18.0
    /** El encuadre deja 40 puntos a cada lado de las piedras: más allá, el nombre se saldría de la pantalla. */
    private const val SIDE_ROOM = 34.0
    private const val FINGER = 20.0

    fun isFar(zoom: Double): Boolean = zoom < NEAR_ZOOM

    /** El zoom con el que se hacen las cuentas: a saltos, para no rehacerlas con cada temblor de los dedos. */
    fun step(zoom: Double): Double = kotlin.math.floor(zoom / ZOOM_STEP) * ZOOM_STEP

    /**
     * [visible] = lo que se está pintando; [all] = también las piedras recogidas bajo su sector, que cuentan aunque no se vean.
     * [school] = dónde está el pin de la escuela, para no taparlo.
     */
    fun of(visible: List<Block>, all: List<Block>, zoom: Double, school: GeoPoint? = null): List<SectorArea> {
        val plane = Plane(zoom)
        val stones = visible.filter { it.isStone && it.sectorBlockId != null }.groupBy { it.sectorBlockId }
        val counts = all.filter { it.isStone }.groupingBy { it.sectorBlockId }.eachCount()
        val shapes = visible.filter { it.type.equals("ZONE", true) }
            .map { sector ->
                val points = stones[sector.id].orEmpty().map { plane.at(it.place()) }
                Shape(sector, counts[sector.id] ?: 0, points.size, surround(points.ifEmpty { listOf(plane.at(sector.place())) }))
            }
            .sortedWith(compareByDescending<Shape> { it.count }.thenBy { it.sector.id })

        val pins = visible.filter { it.type.equals("PARKING", true) }.map { it.place() } + listOfNotNull(school)
        val things = pins.map { plane.at(it).let { p -> Box(p.x - 15, p.y - 40, p.x + 15, p.y + 4) } } +
            visible.filter { it.isStone }.map { plane.at(it.place()).let { p -> Box(p.x - 10, p.y - 8, p.x + 10, p.y + 8) } } +
            shapes.filter { it.shown > 0 }.map { it.box.shrunk(6.0) }
        val columns = visible.filter { it.isStone }.map { plane.at(it.place()).x }
        val sides = if (columns.isEmpty()) null else (columns.min() - SIDE_ROOM) to (columns.max() + SIDE_ROOM)

        val names = mutableListOf<Box>()
        return shapes.map { shape ->
            val name = SectorLabel.short(shape.sector.name)
            val spot = if (name.isEmpty()) null else freeSpot(shape, labelWidth(name, shape.count), things, names, sides)
            spot?.let { names += it }
            val label = spot?.let { P(it.centerX, it.centerY) } ?: P(shape.box.centerX, shape.box.centerY)
            SectorArea(
                shape.sector.id, name.takeIf { spot != null }, shape.count,
                if (shape.shown > 0) shape.ring.map(plane::back) else emptyList(), plane.back(label)
            )
        }
    }

    /**
     * Qué sector hay donde se ha tocado: su nombre o su zona. null si el dedo está sobre una piedra o un pin de [visible], que se abren
     * ellos. Si dos zonas se pisan, la más pequeña: la grande se puede tocar por otro lado.
     */
    fun hit(areas: List<SectorArea>, visible: List<Block>, at: GeoPoint, zoom: Double): String? {
        val plane = Plane(zoom)
        val finger = plane.at(at)
        areas.firstOrNull { a ->
            val p = plane.at(a.label)
            a.name != null && abs(p.x - finger.x) <= labelWidth(a.name, a.count) / 2 && abs(p.y - finger.y) <= LABEL_HEIGHT / 2 + 4
        }?.let { return it.id }
        val onMarker = visible.any { b ->
            val p = plane.at(b.place())
            !b.type.equals("ZONE", true) && abs(p.x - finger.x) < FINGER && finger.y - p.y in (if (b.isStone) -FINGER else -40.0)..FINGER
        }
        if (onMarker) return null
        return areas.filter { inside(it.outline.map(plane::at), finger) }.minByOrNull { it.count }?.id
    }

    /** Lo que ocupa a lo ancho un nombre con su número. */
    private fun labelWidth(name: String, count: Int): Double =
        (name.length + if (count > 0) 2 + count.toString().length else 0) * LETTER + LABEL_SIDES

    /** El sitio más cercano a la zona donde el nombre no pisa nada; si ninguno está libre, el que menos, y null si taparía otro nombre. */
    private fun freeSpot(shape: Shape, width: Double, things: List<Box>, names: List<Box>, sides: Pair<Double, Double>?): Box? {
        val b = shape.box
        val w = width / 2
        val h = LABEL_HEIGHT / 2
        val spots = (0..3).flatMap { ring ->
            val gap = ring * 11.0
            val up = b.top - h - gap
            val down = b.bottom + h + gap
            listOf(
                P(b.centerX, up), P(b.centerX, down), P(b.right + w + gap, b.centerY), P(b.left - w - gap, b.centerY),
                P(b.right + w * 0.6, up), P(b.right + w * 0.6, down), P(b.left - w * 0.6, up), P(b.left - w * 0.6, down)
            )
        }.map { Box(it.x - w, it.y - h, it.x + w, it.y + h) }
        fun outside(box: Box) = sides != null && b.centerX in sides.first..sides.second && (box.left < sides.first || box.right > sides.second)
        fun onNames(box: Box) = names.sumOf(box::overlap)
        fun cost(box: Box) = things.sumOf(box::overlap) + onNames(box) * 4 + if (outside(box)) width * LABEL_HEIGHT else 0.0
        val best = spots.firstOrNull { cost(it) == 0.0 } ?: spots.minBy(::cost)
        return best.takeIf { onNames(it) < width * LABEL_HEIGHT * 0.1 }
    }

    /** El contorno redondeado que deja aire alrededor de todas. */
    private fun surround(points: List<P>): List<P> = hull(
        points.flatMap { p -> (0 until 24).map { val turn = it * PI / 12; P(p.x + AROUND * cos(turn), p.y + AROUND * sin(turn)) } }
    )

    /** Envolvente convexa (cadena monótona de Andrew). */
    private fun hull(points: List<P>): List<P> {
        val sorted = points.sortedWith(compareBy({ it.x }, { it.y }))
        fun half(list: List<P>): List<P> {
            val out = mutableListOf<P>()
            list.forEach { c ->
                while (out.size > 1 && turn(out[out.size - 2], out.last(), c) <= 0) out.removeAt(out.size - 1)
                out += c
            }
            return out.dropLast(1)
        }
        return half(sorted) + half(sorted.asReversed())
    }

    private fun turn(a: P, b: P, c: P) = (b.x - a.x) * (c.y - a.y) - (b.y - a.y) * (c.x - a.x)

    private fun inside(ring: List<P>, p: P): Boolean = ring.size > 2 && ring.indices.all { turn(ring[it], ring[(it + 1) % ring.size], p) >= 0 }

    private val Block.isStone: Boolean get() = type.equals("BLOCK", true)

    /** Un muro está en el medio de su línea, donde va su pin. */
    private fun Block.place(): GeoPoint =
        (if (geometry.equals("LINE", true)) MapGeometry.wallMidpoint(path) else null) ?: GeoPoint(lat, lon)

    private class P(val x: Double, val y: Double)

    private class Box(val left: Double, val top: Double, val right: Double, val bottom: Double) {
        val centerX get() = (left + right) / 2
        val centerY get() = (top + bottom) / 2
        fun shrunk(by: Double) = Box(left + by, top + by, right - by, bottom - by)
        fun overlap(o: Box): Double =
            (minOf(right, o.right) - maxOf(left, o.left)).coerceAtLeast(0.0) * (minOf(bottom, o.bottom) - maxOf(top, o.top)).coerceAtLeast(0.0)
    }

    private class Shape(val sector: Block, val count: Int, val shown: Int, val ring: List<P>) {
        val box = Box(ring.minOf { it.x }, ring.minOf { it.y }, ring.maxOf { it.x }, ring.maxOf { it.y })
    }

    /** El mundo en puntos de pantalla a un zoom, con el norte arriba. */
    private class Plane(zoom: Double) {
        private val world = TILE * 2.0.pow(zoom)
        fun at(p: GeoPoint) = P((p.lon + 180) / 360 * world, (0.5 - ln(tan(PI / 4 + p.lat * PI / 360)) / (2 * PI)) * world)
        fun back(p: P) = GeoPoint((2 * atan(exp((0.5 - p.y / world) * 2 * PI)) - PI / 2) * 180 / PI, p.x / world * 360 - 180)
    }
}
