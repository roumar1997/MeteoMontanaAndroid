package com.meteomontana.android.domain.util

import com.meteomontana.android.domain.model.JournalSession
import com.meteomontana.android.domain.usecase.journal.JournalStatsCalculator
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.sqrt
import kotlin.math.tan

/** Una escuela del mapa del perfil: cuántos ascensos hay ahí y el grado más duro. */
data class ClimbedSchool(val id: String, val name: String, val lat: Double, val lon: Double, val ascents: Int, val maxGrade: String?)

/** Dónde va el nombre de un círculo para no pisar a los demás. [NONE] = no cabe en ningún lado y no se pinta. */
enum class BubbleLabelSide { BELOW, ABOVE, RIGHT, LEFT, NONE }

/** Un círculo del mapa del perfil: una escuela o varias que se pisarían a esa distancia. */
data class SchoolBubble(
    val schools: List<ClimbedSchool>,
    /** Diámetro en puntos de pantalla: más ascensos, más grande. */
    val size: Double,
    val side: BubbleLabelSide
) {
    val main: ClimbedSchool get() = schools.first()
    val ascents: Int get() = schools.sumOf { it.ascents }
    val maxGrade: String? get() = schools.mapNotNull { it.maxGrade }.maxByOrNull(JournalStatsCalculator::gradeRank)
}

/**
 * El mapa del perfil: qué escuelas salen, cómo se juntan las que se pisan y dónde cabe cada nombre. Cálculo puro, igual en
 * iOS y Android; cada plataforma solo pinta los círculos.
 */
object SchoolBubbles {
    private const val MIN_SIZE = 26.0
    private const val SIZE_PER_ROOT = 3.2

    /** Se juntan cuando se tapan casi del todo, no en cuanto se rozan. */
    private const val JOIN = 0.46
    private const val CHAR_WIDTH = 6.3
    private const val LABEL_HEIGHT = 15.0

    /** Ancho del mundo a zoom 0 en MapLibre, en puntos de pantalla. */
    private const val WORLD = 512.0

    /** Las escuelas del diario con sitio conocido, la que más ascensos tiene primero. Los proyectos no cuentan. */
    fun climbed(entries: List<JournalSession>, places: List<SchoolSpot>): List<ClimbedSchool> {
        val byId = places.associateBy { it.id }
        val byName = places.associateBy { it.name }
        return entries.filter { it.status != "PROJECT" }
            .mapNotNull { e -> (byId[e.schoolId] ?: byName[e.schoolName])?.let { it to e } }
            .groupBy({ it.first }, { it.second })
            .map { (s, list) ->
                ClimbedSchool(s.id, s.name, s.lat, s.lon, list.size, list.mapNotNull { it.grade }.maxByOrNull(JournalStatsCalculator::gradeRank))
            }
            .sortedWith(compareByDescending<ClimbedSchool> { it.ascents }.thenBy { it.name })
    }

    /**
     * Los círculos a [zoom]. [label] da el texto de cada uno («Zarzalejo y 3 más»): hace falta aquí para saber cuánto ocupa.
     */
    fun group(schools: List<ClimbedSchool>, zoom: Double, label: (List<ClimbedSchool>) -> String): List<SchoolBubble> =
        layout(schools, zoom, label).map { it.first }

    /**
     * Qué trozo de mapa llena una franja libre de [width] × [height] puntos con TODOS los círculos enteros, nombre incluido: lo
     * más cerca que se pueda. Encuadrar solo los puntos no basta: con muchos ascensos el círculo mide más que cualquier margen fijo
     * y lo cortaban las tarjetas (Álvaro, 2026-12-25). Hay que encuadrarlo sin más márgenes. null sin escuelas o sin sitio.
     */
    fun frameIn(schools: List<ClimbedSchool>, width: Double, height: Double, label: (List<ClimbedSchool>) -> String): GeoFrame? {
        if (schools.isEmpty() || width <= 0 || height <= 0) return null
        var zoom = MAX_FIT_ZOOM
        var box = drawn(schools, zoom, label)
        while (zoom > MIN_FIT_ZOOM && (box.right - box.left > width || box.bottom - box.top > height)) {
            zoom -= FIT_STEP
            box = drawn(schools, zoom, label)
        }
        val world = WORLD * pow2(zoom)
        val x = (box.left + box.right) / 2
        val y = (box.top + box.bottom) / 2
        return GeoFrame(
            south = latitude((y + height / 2) / world), west = (x - width / 2) / world * 360 - 180,
            north = latitude((y - height / 2) / world), east = (x + width / 2) / world * 360 - 180
        )
    }

    /** Lo que ocupan juntos todos los círculos con su nombre. */
    private fun drawn(schools: List<ClimbedSchool>, zoom: Double, label: (List<ClimbedSchool>) -> String): Box {
        val boxes = layout(schools, zoom, label).map { it.second }
        return Box(boxes.minOf { it.left }, boxes.minOf { it.top }, boxes.maxOf { it.right }, boxes.maxOf { it.bottom })
    }

    private fun latitude(y: Double) = (2 * atan(exp((1 - 2 * y) * PI)) - PI / 2) * 180 / PI

    /** Cada círculo y lo que ocupa con su nombre, en puntos del mundo a ese zoom. */
    private fun layout(schools: List<ClimbedSchool>, zoom: Double, label: (List<ClimbedSchool>) -> String): List<Pair<SchoolBubble, Box>> {
        class Spot(val x: Double, val y: Double, val size: Double, val members: MutableList<ClimbedSchool>)
        val world = WORLD * pow2(zoom)
        val spots = mutableListOf<Spot>()
        for (s in schools.sortedByDescending { it.ascents }) {
            val x = (s.lon + 180) / 360 * world
            val y = (1 - ln(tan(PI / 4 + s.lat * PI / 360)) / PI) / 2 * world
            val size = MIN_SIZE + sqrt(s.ascents.toDouble()) * SIZE_PER_ROOT
            val near = spots.firstOrNull { hypot(it.x - x, it.y - y) < (it.size + size) * JOIN }
            if (near != null) near.members += s else spots += Spot(x, y, size, mutableListOf(s))
        }
        val taken = spots.map { Box(it.x - it.size / 2, it.y - it.size / 2, it.x + it.size / 2, it.y + it.size / 2) }.toMutableList()
        return spots.mapIndexed { i, spot ->
            val r = spot.size / 2
            val w = label(spot.members).length * CHAR_WIDTH + 4
            val h = LABEL_HEIGHT
            val options = listOf(
                BubbleLabelSide.BELOW to Box(spot.x - w / 2, spot.y + r, spot.x + w / 2, spot.y + r + h),
                BubbleLabelSide.ABOVE to Box(spot.x - w / 2, spot.y - r - h, spot.x + w / 2, spot.y - r),
                BubbleLabelSide.RIGHT to Box(spot.x + r, spot.y - h / 2, spot.x + r + w, spot.y + h / 2),
                BubbleLabelSide.LEFT to Box(spot.x - r - w, spot.y - h / 2, spot.x - r, spot.y + h / 2)
            )
            val free = options.firstOrNull { (_, box) -> taken.withIndex().none { (j, other) -> j != i && box.hits(other) } }
            free?.let { taken += it.second }
            val circle = taken[i]
            SchoolBubble(spot.members, spot.size, free?.first ?: BubbleLabelSide.NONE) to (free?.second?.with(circle) ?: circle)
        }
    }

    /** Lo que encuadra todas; null sin escuelas. */
    fun frame(schools: List<ClimbedSchool>): GeoFrame? {
        if (schools.isEmpty()) return null
        return GeoFrame(schools.minOf { it.lat }, schools.minOf { it.lon }, schools.maxOf { it.lat }, schools.maxOf { it.lon }).atLeast(MIN_SPAN)
    }

    /** ¿Siguen juntas por mucho que se acerque el mapa? Entonces se enseña la lista en vez de acercar. */
    fun sameSpot(schools: List<ClimbedSchool>): Boolean {
        val f = frame(schools) ?: return true
        return f.north - f.south <= MIN_SPAN * 1.01 && f.east - f.west <= MIN_SPAN * 1.01
    }

    private const val MIN_SPAN = 0.02
    private const val MAX_FIT_ZOOM = 12.0

    /** Más lejos, el mundo no llena la pantalla y MapLibre recoloca el mapa él solo: el círculo acababa bajo las tarjetas. */
    private const val MIN_FIT_ZOOM = 1.3
    private const val FIT_STEP = 0.1

    private fun GeoFrame.atLeast(span: Double): GeoFrame {
        val lat = ((span - (north - south)) / 2).coerceAtLeast(0.0)
        val lon = ((span - (east - west)) / 2).coerceAtLeast(0.0)
        return GeoFrame(south - lat, west - lon, north + lat, east + lon)
    }

    private fun pow2(z: Double): Double = exp(z * ln(2.0))

    private class Box(val left: Double, val top: Double, val right: Double, val bottom: Double) {
        fun with(o: Box) = Box(minOf(left, o.left), minOf(top, o.top), maxOf(right, o.right), maxOf(bottom, o.bottom))
        fun hits(o: Box) = left < o.right && right > o.left && top < o.bottom && bottom > o.top
    }
}

/** Una escuela del catálogo y dónde está. */
data class SchoolSpot(val id: String, val name: String, val lat: Double, val lon: Double)
