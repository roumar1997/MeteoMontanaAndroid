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
    /** El encuadre deja 40 puntos alrededor de las piedras (44 arriba) y, a la derecha, 20 hasta los botones: más allá, el nombre quedaría tapado. */
    private const val ROOM = 38.0
    private const val ROOM_ABOVE = 42.0
    private const val ROOM_RIGHT = 20.0
    private const val FINGER = 20.0
    /** Lo que cuesta, al colocar un nombre, cada punto que se separa de su zona, quedar más cerca de otra y no salir. */
    private const val AWAY = 12.0
    private const val CONFUSING = 4000.0
    /** Cada punto cuadrado de nombre que no se vería. */
    private const val HIDDEN = 4.0
    /** Lo que ocupan los botones de la derecha, y el aire hasta ellos y hasta los bordes. */
    private const val CONTROLS = 54.0
    private const val EDGE = 6.0
    private const val MISSING = 6000.0

    fun isFar(zoom: Double): Boolean = zoom < NEAR_ZOOM

    /** El zoom con el que se hacen las cuentas: a saltos, para no rehacerlas con cada temblor de los dedos. */
    fun step(zoom: Double): Double = kotlin.math.floor(zoom / ZOOM_STEP) * ZOOM_STEP

    /**
     * [visible] = lo que se está pintando; [all] = también las piedras recogidas bajo su sector, que cuentan aunque no se vean.
     * [school] = dónde está el pin de la escuela, para no taparlo. [whole] = la vista de la escuela entera: en ella, ningún nombre se
     * sale de la pantalla ni queda debajo de los botones.
     */
    fun of(visible: List<Block>, all: List<Block>, zoom: Double, school: GeoPoint? = null, whole: WholeFrame? = null): List<SectorArea> {
        // En la vista entera se cuenta con su zoom exacto, no con el del salto: hay que saber dónde cae cada borde.
        val shownWhole = whole?.takeIf { step(it.camera.zoom) == zoom }
        val plane = Plane(shownWhole?.camera?.zoom ?: zoom)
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
        val dots = visible.filter { it.isStone }.map { plane.at(it.place()) }
        val screen = if (shownWhole != null) freeScreen(plane.at(GeoPoint(shownWhole.camera.lat, shownWhole.camera.lon)), shownWhole.free)
        else if (dots.isEmpty()) null
        else Box(dots.minOf { it.x } - ROOM, dots.minOf { it.y } - ROOM_ABOVE, dots.maxOf { it.x } + ROOM_RIGHT, dots.maxOf { it.y } + ROOM)

        val options = shapes.associateWith { shape ->
            val name = SectorLabel.short(shape.sector.name)
            if (name.isEmpty()) emptyList() else spots(shape, labelWidth(name, shape.count), things, shapes, screen)
        }
        val chosen = bestLayout(shapes, options)
        return shapes.map { shape ->
            val spot = chosen[shape]
            val label = spot?.let { P(it.centerX, it.centerY) } ?: P(shape.box.centerX, shape.box.centerY)
            SectorArea(
                shape.sector.id, SectorLabel.short(shape.sector.name).takeIf { spot != null }, shape.count,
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

    /** Lo que se ve de verdad con la escuela entera en pantalla: entre lo de arriba, lo de abajo y los botones. */
    private fun freeScreen(center: P, free: MapFrameRoom): Box {
        val left = center.x - free.width / 2
        val top = center.y - free.height / 2
        return Box(left + EDGE, top + free.top - ROOM_ABOVE, left + free.width - CONTROLS - EDGE, top + free.height - free.bottom + ROOM)
    }

    /** Lo que ocupa a lo ancho un nombre con su número. */
    private fun labelWidth(name: String, count: Int): Double =
        (name.length + if (count > 0) 2 + count.toString().length else 0) * LETTER + LABEL_SIDES

    /** Dónde puede ir un nombre y lo malo que es cada sitio: lo que tapa, lo que se aleja de su zona y si parece de otra. */
    private fun spots(shape: Shape, width: Double, things: List<Box>, shapes: List<Shape>, screen: Box?): List<Spot> {
        val b = shape.box
        val w = width / 2
        val h = LABEL_HEIGHT / 2
        val limits = screen?.takeIf { b.centerX in it.left..it.right && b.centerY in it.top..it.bottom }
        return (0..3).flatMap { ring ->
            val gap = ring * 11.0
            val up = b.top - h - gap
            val down = b.bottom + h + gap
            listOf(
                P(b.centerX, up), P(b.centerX, down), P(b.right + w + gap, b.centerY), P(b.left - w - gap, b.centerY),
                P(b.right + w * 0.6, up), P(b.right + w * 0.6, down), P(b.left - w * 0.6, up), P(b.left - w * 0.6, down),
                P(b.right + w, up), P(b.right + w, down), P(b.left - w, up), P(b.left - w, down)
            ).map { at ->
                val box = Box(at.x - w, at.y - h, at.x + w, at.y + h)
                val outside = if (limits == null) 0.0 else box.area - box.overlap(limits)
                // Se mide desde el centro: un nombre puede rozar su zona con una punta y estar entero encima de la de al lado.
                val own = b.distance(at)
                val confusing = shapes.any { it !== shape && it.shown > 0 && it.box.distance(at) < own }
                Spot(box, things.sumOf(box::overlap) + gap * AWAY + outside * HIDDEN + if (confusing) CONFUSING else 0.0)
            }
        }
    }

    /**
     * Se colocan de uno en uno, y el orden decide quién se queda con el mejor sitio: se prueban varios y gana el que deja el conjunto
     * mejor. Un nombre que taparía a otro no sale.
     */
    private fun bestLayout(shapes: List<Shape>, options: Map<Shape, List<Spot>>): Map<Shape, Box> {
        val orders = listOf(
            shapes, shapes.asReversed(), shapes.sortedBy { it.box.centerY }, shapes.sortedByDescending { it.box.centerY },
            shapes.sortedBy { it.box.centerX }, shapes.sortedByDescending { it.box.centerX }
        )
        return orders.map { order ->
            val placed = LinkedHashMap<Shape, Box>()
            var cost = 0.0
            order.forEach { shape ->
                val best = options.getValue(shape).minByOrNull { spot -> spot.cost + placed.values.sumOf(spot.box::overlap) * 4 }
                if (best != null && placed.values.sumOf(best.box::overlap) < best.box.area * 0.1) {
                    placed[shape] = best.box
                    cost += best.cost + placed.values.sumOf(best.box::overlap) * 4 - best.box.area * 4
                } else cost += MISSING
            }
            placed to cost
        }.minBy { it.second }.first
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
        val area get() = (right - left) * (bottom - top)
        fun distance(p: P): Double {
            val dx = maxOf(left - p.x, p.x - right, 0.0)
            val dy = maxOf(top - p.y, p.y - bottom, 0.0)
            return dx * dx + dy * dy
        }
        fun shrunk(by: Double) = Box(left + by, top + by, right - by, bottom - by)
        fun overlap(o: Box): Double =
            (minOf(right, o.right) - maxOf(left, o.left)).coerceAtLeast(0.0) * (minOf(bottom, o.bottom) - maxOf(top, o.top)).coerceAtLeast(0.0)
    }

    private class Spot(val box: Box, val cost: Double)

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

/** Guarda las últimas zonas: el mapa se repinta con cada giro de la brújula y no hay que rehacerlas si nada ha cambiado. */
class SectorAreasCache {
    private var visible: List<Block> = emptyList()
    private var all: List<Block> = emptyList()
    private var zoom = Double.NaN
    private var whole: WholeFrame? = null
    private var last: List<SectorArea> = emptyList()

    fun of(visible: List<Block>, all: List<Block>, zoom: Double, school: GeoPoint?, whole: WholeFrame?): List<SectorArea> {
        if (zoom != this.zoom || whole != this.whole || visible != this.visible || all != this.all) {
            last = SectorAreas.of(visible, all, zoom, school, whole)
            this.visible = visible
            this.all = all
            this.zoom = zoom
            this.whole = whole
        }
        return last
    }
}
