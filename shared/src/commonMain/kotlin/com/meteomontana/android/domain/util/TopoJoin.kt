package com.meteomontana.android.domain.util

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * Unir la línea que se dibuja a las que ya hay en la foto. Vale para las dos apps: si cada una decidiera por su cuenta, la misma
 * piedra se guardaría distinta según el móvil.
 *
 * Todo se mide en anchos de foto **tal como se ve en pantalla** ([aspect] = alto / ancho), porque lo que manda es la puntería del
 * dedo: [reach] es lo lejos que puede pasar de otra línea para que siga siendo «ir por encima de ella». Lo unido son trozos
 * exactos de la otra línea, así que se pinta como camino compartido ([withSharedVertices]).
 */
class TopoJoin(others: List<List<Pair<Float, Float>>>, private val aspect: Float, private val reach: Float) {
    private val rails = others.filter { it.size >= 2 }.map { Rail(it, aspect) }

    /** Un trazo a mano: donde va siguiendo a otra línea se copia esa línea; cruzarla no une; lo demás solo se suaviza. */
    fun stroke(drawn: List<Pair<Float, Float>>): List<Pair<Float, Float>> {
        if (drawn.size < 2) return drawn.map { nearest(it, reach)?.point ?: it }
        val points = densified(drawn)
        val runs = trimmed(points, segmented(points))
        val out = mutableListOf<Pair<Float, Float>>()
        runs.forEachIndexed { i, run ->
            val rail = run.rail
            if (rail != null) { out += follow(rail, points.subList(run.from, run.to + 1)); return@forEachIndexed }
            var free = points.subList(run.from, run.to + 1)
            // Las puntas sueltas se pegan si caen al lado de otra línea; pegadas a un trozo unido, enganchan con él sin escalón.
            val before = if (i > 0) out.last() else nearest(free.first(), reach)?.point
            val after = if (i < runs.lastIndex) {
                follow(runs[i + 1].rail!!, points.subList(runs[i + 1].from, runs[i + 1].to + 1)).first()
            } else nearest(free.last(), reach)?.point
            if (before != null) free = free.dropWhile { distance(it, before) < reach }
            if (after != null) free = free.dropLastWhile { distance(it, after) < reach }
            val whole = simplified(listOfNotNull(before) + free + listOfNotNull(after))
            out += if (i > 0) whole.drop(1) else whole
        }
        return out.filterIndexed { i, p -> i == 0 || p != out[i - 1] }
    }

    /**
     * Un toque: añade [point] al final de [line]. Si el toque y el último punto están sobre la misma línea, se sigue por ella;
     * lo ya puesto no se mueve.
     */
    fun append(line: List<Pair<Float, Float>>, point: Pair<Float, Float>): List<Pair<Float, Float>> {
        val last = line.lastOrNull()
        val along = last?.let { from ->
            rails.filter { it.holds(from) }.mapNotNull { rail -> hit(rail, point, reach * TAP) }.minByOrNull { it.distance }
        }
        val hit = along ?: nearest(point, reach * TAP) ?: return line + point
        if (along == null || last == null) return if (hit.point == last) line else line + hit.point
        return line + along.rail.path(along.rail.arcOf(last), along.arc).drop(1)
    }

    /** Se ha movido el punto [index] de [line]: se pega a la línea que tenga debajo, y el resto se queda como estaba. */
    fun moved(line: List<Pair<Float, Float>>, index: Int): List<Pair<Float, Float>> {
        val start = append(line.take(index), line[index])
        val next = line.getOrNull(index + 1) ?: return start
        val rail = rails.firstOrNull { it.holds(start.last()) && it.holds(next) } ?: return start + line.drop(index + 1)
        return start + rail.path(rail.arcOf(start.last()), rail.arcOf(next)).drop(1) + line.drop(index + 2)
    }

    /** El vértice de [line] que hay bajo el dedo. */
    fun grab(line: List<Pair<Float, Float>>, point: Pair<Float, Float>): Int? =
        line.indices.minByOrNull { distance(line[it], point) }?.takeIf { distance(line[it], point) <= reach }

    private fun distance(a: Pair<Float, Float>, b: Pair<Float, Float>) = hypot(a.first - b.first, (a.second - b.second) * aspect)

    private class Hit(val rail: Rail, val arc: Float, val distance: Float) { val point get() = rail.at(arc) }

    private fun hit(rail: Rail, p: Pair<Float, Float>, within: Float): Hit? {
        val (arc, distance) = rail.project(p)
        return if (distance <= within) Hit(rail, settled(rail, arc), distance) else null
    }

    private fun nearest(p: Pair<Float, Float>, within: Float): Hit? = rails.mapNotNull { hit(it, p, within) }.minByOrNull { it.distance }

    /** Al lado de una punta o de un vértice es ahí: los inicios y los finales compartidos coinciden exactos. */
    private fun settled(rail: Rail, arc: Float): Float = when {
        arc <= min(reach, rail.length / 2) -> 0f
        rail.length - arc <= min(reach, rail.length / 2) -> rail.length
        else -> rail.arcs.minByOrNull { abs(it - arc) }?.takeIf { abs(it - arc) < reach / 2 } ?: arc
    }

    /** Un tramo seguido del trazo: sobre [rail] o suelto. Extremos incluidos. */
    private class Run(val rail: Rail?, val from: Int, val to: Int)

    /** Con el dedo rápido llegan pocos puntos: entre ellos también se mira si va por encima de otra línea. */
    private fun densified(drawn: List<Pair<Float, Float>>): List<Pair<Float, Float>> {
        val step = reach / STEPS
        return drawn.take(1) + drawn.zipWithNext().flatMap { (a, b) ->
            val n = ceil(distance(a, b) / step).toInt().coerceIn(1, 400)
            (1..n).map { k -> if (k == n) b else (a.first + (b.first - a.first) * k / n) to (a.second + (b.second - a.second) * k / n) }
        }
    }

    /**
     * Reparte el trazo entre «suelto» y cada línea por el reparto más barato: ir separado de una línea cuesta, y cambiar de
     * una a otra también, así que un cruce no llega a unirse y un temblor no corta lo que ya va unido.
     */
    private fun segmented(points: List<Pair<Float, Float>>): List<Run> {
        val states = rails.size + 1
        val gaps = points.zipWithNext { a, b -> distance(a, b) * STEPS / reach }
        var costs = FloatArray(states)
        val from = Array(points.size) { IntArray(states) { it } }
        points.forEachIndexed { i, p ->
            val weight = ((gaps.getOrNull(i - 1) ?: 0f) + (gaps.getOrNull(i) ?: 0f)) / 2
            val before = costs
            costs = FloatArray(states) { s ->
                val here = if (s == 0) 1f else min(9f, (rails[s - 1].project(p).second / reach).let { it * it })
                var best = before[s]
                if (i > 0) for (o in 0 until states) {
                    val cost = before[o] + if (o == s) 0f else if (o == 0 || s == 0) JOIN_COST else SWAP_COST
                    if (cost < best) { best = cost; from[i][s] = o }
                }
                best + here * weight
            }
        }
        var state = costs.indices.minByOrNull { costs[it] } ?: 0
        val runs = mutableListOf<Run>()
        var end = points.lastIndex
        for (i in points.lastIndex downTo 0) {
            val previous = if (i == 0) -1 else from[i][state]
            if (previous == state) continue
            runs.add(0, Run(rails.getOrNull(state - 1), i, end))
            end = i - 1
            state = previous
        }
        return runs
    }

    /** Al entrar y al salir de otra línea, lo que aún va lejos de ella se queda suelto: si no, la salida sería un escalón. */
    private fun trimmed(points: List<Pair<Float, Float>>, runs: List<Run>): List<Run> {
        val out = mutableListOf<Run>()
        fun free(from: Int, to: Int) {
            if (from > to) return
            val last = out.lastOrNull()
            if (last != null && last.rail == null) out[out.lastIndex] = Run(null, last.from, to) else out += Run(null, from, to)
        }
        runs.forEachIndexed { i, run ->
            val rail = run.rail
            if (rail == null) { free(run.from, run.to); return@forEachIndexed }
            val close = (run.from..run.to).filter { rail.project(points[it]).second <= reach / 2 }
            val worth = close.isNotEmpty() && close.last() - close.first() >= (run.to - run.from) / 2
            val from = if (worth && i > 0 && runs[i - 1].rail == null) close.first() else run.from
            val to = if (worth && i < runs.lastIndex && runs[i + 1].rail == null) close.last() else run.to
            free(run.from, from - 1)
            out += Run(rail, from, to)
            free(to + 1, run.to)
        }
        return out
    }

    /** El trozo de [rail] por el que pasa el trazo. Se avanza poco a poco: donde se cruza consigo misma no salta a la otra parte. */
    private fun follow(rail: Rail, points: List<Pair<Float, Float>>): List<Pair<Float, Float>> {
        val first = rail.project(points.first()).first
        var arc = first
        points.zipWithNext { a, b ->
            val room = distance(a, b) * 3 + reach
            arc = rail.project(b, arc - room, arc + room).first
        }
        return rail.path(settled(rail, first), settled(rail, arc))
    }

    private fun simplified(points: List<Pair<Float, Float>>): List<Pair<Float, Float>> =
        simplifyStroke(points.map { it.first to it.second * aspect }, reach / 8).map { (x, y) -> x to y / aspect }.let { smooth ->
            // Las puntas, exactas: dividir y multiplicar por la forma de la foto las movería una pizca.
            if (points.size < 2) points else listOf(points.first()) + smooth.drop(1).dropLast(1) + points.last()
        }

    private companion object {
        /** Tocar es menos preciso que arrastrar. */
        const val TAP = 1.4f
        const val STEPS = 5
        const val JOIN_COST = 6f
        const val SWAP_COST = 1f
    }
}

/** Una línea ya dibujada, recorrida por su longitud (en anchos de foto). */
private class Rail(val points: List<Pair<Float, Float>>, private val aspect: Float) {
    /** A qué distancia del principio está cada vértice. */
    val arcs: List<Float> = points.zipWithNext { a, b -> hypot(b.first - a.first, (b.second - a.second) * aspect) }.runningFold(0f, Float::plus)
    val length: Float get() = arcs.last()

    /** Dónde cae [p] sobre la línea y a cuánto está de ella, mirando solo entre [from] y [to]. */
    fun project(p: Pair<Float, Float>, from: Float = 0f, to: Float = Float.MAX_VALUE): Pair<Float, Float> {
        var best = 0f; var distance = Float.MAX_VALUE
        for (i in 0 until points.lastIndex) {
            if (arcs[i + 1] < from || arcs[i] > to) continue
            val (ax, ay) = points[i]; val (bx, by) = points[i + 1]
            val dx = bx - ax; val dy = (by - ay) * aspect
            val size = arcs[i + 1] - arcs[i]
            if (size <= 0f) continue
            val t = (((p.first - ax) * dx + (p.second - ay) * aspect * dy) / (size * size))
                .coerceIn(max(0f, (from - arcs[i]) / size), min(1f, (to - arcs[i]) / size))
            val d = hypot(p.first - (ax + dx * t), (p.second - ay) * aspect - dy * t)
            if (d < distance) { distance = d; best = arcs[i] + size * t }
        }
        return best to distance
    }

    fun arcOf(p: Pair<Float, Float>): Float = points.indexOf(p).takeIf { it >= 0 }?.let { arcs[it] } ?: project(p).first
    fun holds(p: Pair<Float, Float>): Boolean = project(p).second < ON_LINE * max(1f, aspect)

    fun at(arc: Float): Pair<Float, Float> {
        val i = arcs.indexOfLast { it <= arc }.coerceAtLeast(0)
        if (i >= points.lastIndex) return points.last()
        val t = (arc - arcs[i]) / (arcs[i + 1] - arcs[i]).coerceAtLeast(1e-9f)
        val (a, b) = points[i] to points[i + 1]
        return if (t < 1e-4f) a else if (t > 0.9999f) b else (a.first + (b.first - a.first) * t) to (a.second + (b.second - a.second) * t)
    }

    /** De [from] a [to] por la línea, con sus vértices de en medio, en el sentido en que se recorre. */
    fun path(from: Float, to: Float): List<Pair<Float, Float>> {
        val between = points.indices.filter { arcs[it] > min(from, to) && arcs[it] < max(from, to) }.map { points[it] }
        val all = listOf(at(from)) + (if (to >= from) between else between.reversed()) + at(to)
        return all.filterIndexed { i, p -> i == 0 || p != all[i - 1] }
    }
}

/** Lo que puede separarse un punto de una línea (de 0 a 1) y seguir estando encima: solo el redondeo al guardarlo. */
private const val ON_LINE = 4e-4f

/** Dónde cae [p] dentro del tramo [a]–[b] (0..1), o null si no está encima. */
private fun along(p: Pair<Float, Float>, a: Pair<Float, Float>, b: Pair<Float, Float>): Float? {
    if (p.first < min(a.first, b.first) - ON_LINE || p.first > max(a.first, b.first) + ON_LINE) return null
    if (p.second < min(a.second, b.second) - ON_LINE || p.second > max(a.second, b.second) + ON_LINE) return null
    val dx = b.first - a.first; val dy = b.second - a.second
    val size = dx * dx + dy * dy
    val t = if (size <= 0f) 0f else (((p.first - a.first) * dx + (p.second - a.second) * dy) / size).coerceIn(0f, 1f)
    return if (hypot(p.first - a.first - dx * t, p.second - a.second - dy * t) <= ON_LINE) t else null
}

/**
 * Los puntos en los que [line] engancha con otra o la deja, que son los que se marcan en el editor. Los de en medio de un camino
 * compartido no: con varias líneas juntas, marcarlos todos tapa justo lo que hay que ver.
 */
fun jointIndices(line: List<Pair<Float, Float>>, others: List<List<Pair<Float, Float>>>): Set<Int> {
    val rails = others.filter { it.size >= 2 }
    fun carries(rail: List<Pair<Float, Float>>, p: Pair<Float, Float>) = rail.zipWithNext().any { (a, b) -> along(p, a, b) != null }
    /** Qué líneas van por el tramo que sale del punto [i]. */
    fun together(i: Int): Set<Int> {
        val a = line[i]; val b = line[i + 1]
        val middle = (a.first + b.first) / 2 to (a.second + b.second) / 2
        return rails.indices.filter { r -> carries(rails[r], a) && carries(rails[r], middle) && carries(rails[r], b) }.toSet()
    }
    return line.indices.filter { i ->
        // Donde dos empiezan o acaban juntas ya se ven sus dos marcas, una al lado de la otra.
        if (i == 0 || i == line.lastIndex) rails.any { r -> carries(r, line[i]) && !near(r.first(), line[i]) && !near(r.last(), line[i]) }
        else rails.any { carries(it, line[i]) } && (together(i - 1) intersect together(i)).isEmpty()
    }.toSet()
}

/**
 * A cada línea se le añaden los vértices de las demás que caen sobre ella. No cambia cómo se ve; hace que un camino compartido
 * tenga los mismos tramos en todas, aunque una entre o salga a mitad de un tramo de otra ([sharedSegmentLines]).
 */
fun withSharedVertices(lines: List<List<Pair<Float, Float>>>): List<List<Pair<Float, Float>>> {
    if (lines.size < 2) return lines
    return lines.mapIndexed { me, line ->
        if (line.size < 2) return@mapIndexed line
        val vertices = lines.filterIndexed { i, _ -> i != me }.flatten().distinct()
        line.take(1) + line.zipWithNext().flatMap { (a, b) ->
            vertices.mapNotNull { v -> along(v, a, b)?.takeIf { it > 0f && it < 1f && !near(v, a) && !near(v, b) }?.let { it to v } }
                .sortedBy { it.first }.map { it.second } + b
        }
    }
}

private fun near(a: Pair<Float, Float>, b: Pair<Float, Float>) = abs(a.first - b.first) < ON_LINE / 4 && abs(a.second - b.second) < ON_LINE / 4
