package com.meteomontana.android.domain.util

import kotlin.math.hypot

/** Una línea ya limpia (0 a 1 sobre la foto) y lo que lleva encima: el número en su primer punto y la salida («PIE») en el último. */
data class BadgeLine(val points: List<Pair<Float, Float>>, val number: Boolean, val start: Boolean)

/** Dónde van el número y la salida de una línea, en píxeles; null = no lleva. */
data class BadgePlace(val number: Pair<Float, Float>?, val start: Pair<Float, Float>?)

/**
 * Reparte los círculos de una foto para que se lean todos: los que caen en el mismo sitio se ponen en fila y los que se pisan se
 * apartan lo justo, sin salirse de la foto. El trazo no se mueve. [numberSpacing] y [startSpacing] = de centro a centro entre
 * dos iguales. Lo usan las dos apps.
 */
fun placeBadges(lines: List<BadgeLine>, width: Float, height: Float, numberSpacing: Float, startSpacing: Float): List<BadgePlace> {
    val spots = mutableListOf<Spot>()
    val numbers = lines.map { l -> if (l.number && l.points.isNotEmpty()) l.points.first().spot(width, height, numberSpacing).also { spots += it } else null }
    // Con un solo punto aún no hay final: su salida taparía el número.
    val starts = lines.map { l -> if (l.start && l.points.size > 1) l.points.last().spot(width, height, startSpacing).also { spots += it } else null }
    lineUp(spots, width)
    pushApart(spots, width, height)
    return lines.indices.map { i -> BadgePlace(numbers[i]?.at, starts[i]?.at) }
}

private class Spot(var x: Float, var y: Float, val half: Float) { val at get() = x to y }

private fun Pair<Float, Float>.spot(width: Float, height: Float, spacing: Float) = Spot(first * width, second * height, spacing / 2)

/** Los que coinciden, en fila y centrados sobre su punto. */
private fun lineUp(spots: List<Spot>, width: Float) {
    val left = spots.toMutableList()
    while (left.isNotEmpty()) {
        val first = left.first()
        val same = left.filter { hypot(it.x - first.x, it.y - first.y) < SAME * first.half }
        left.removeAll(same)
        if (same.size < 2) continue
        val total = same.sumOf { it.half.toDouble() }.toFloat() * 2
        var x = (first.x - total / 2).coerceIn(0f, (width - total).coerceAtLeast(0f))
        same.forEach { it.x = x + it.half; it.y = first.y; x += it.half * 2 }
    }
}

/** Los que se pisan se empujan a medias, en la dirección que ya los separa, hasta que ninguno toca a otro. */
private fun pushApart(spots: List<Spot>, width: Float, height: Float) {
    repeat(ROUNDS) {
        var moved = false
        for (i in spots.indices) for (j in i + 1 until spots.size) {
            val a = spots[i]; val b = spots[j]
            val dx = b.x - a.x; val dy = b.y - a.y
            val apart = hypot(dx, dy)
            val missing = a.half + b.half - apart
            if (missing <= SLACK * (a.half + b.half)) continue
            val ux = if (apart > 0f) dx / apart else 1f
            val uy = if (apart > 0f) dy / apart else 0f
            a.x -= ux * missing / 2; a.y -= uy * missing / 2
            b.x += ux * missing / 2; b.y += uy * missing / 2
            a.keepInside(width, height); b.keepInside(width, height)
            moved = true
        }
        if (!moved) return
    }
}

private fun Spot.keepInside(width: Float, height: Float) {
    if (width > half * 2) x = x.coerceIn(half, width - half)
    if (height > half * 2) y = y.coerceIn(half, height - half)
}

private const val ROUNDS = 80
/** Tan cerca que a la vista es el mismo punto, en partes de medio círculo. */
private const val SAME = 0.15f
/** Lo que se perdona para no perseguir milésimas. */
private const val SLACK = 0.01f
